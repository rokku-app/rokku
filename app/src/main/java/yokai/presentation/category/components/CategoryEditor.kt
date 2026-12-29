package yokai.presentation.category.components

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.core.preference.CheckboxState
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.library.LibrarySort
import kotlinx.coroutines.runBlocking
import uy.kohesive.injekt.injectLazy
import yokai.domain.category.interactor.GetCategories
import yokai.domain.category.interactor.InsertCategories
import yokai.domain.category.interactor.UpdateCategories
import yokai.domain.category.models.CategoryUpdate
import yokai.i18n.MR

/** Creates or edits a [Category], with the preferences that have a list of categories. */
internal class CategoryEditor(private var category: Category?) {

    private val preferences by injectLazy<PreferencesHelper>()
    private val getCategories by injectLazy<GetCategories>()
    private val insertCategories by injectLazy<InsertCategories>()
    private val updateCategories by injectLazy<UpdateCategories>()

    val canRename = category?.let { (it.id ?: 0) > 0 } ?: true

    /** Null when the option doesn't apply. */
    val downloadNew: CheckboxState<Unit>?
        get() {
            val included = preferences.downloadNewChaptersInCategories()
            val excluded = preferences.excludeCategoriesInDownloadNew()
            if (!preferences.downloadNewChapters().get()) return CheckboxState.TriState.None(Unit)
            return getState(included, excluded).takeIf { included.get().isNotEmpty() }
        }

    val includeInUpdate: CheckboxState<Unit>?
        get() {
            val included = preferences.libraryUpdateCategories()
            val excluded = preferences.libraryUpdateCategoriesExclude()
            return getState(included, excluded).takeIf {
                preferences.libraryUpdateInterval().get() > 0 &&
                    (included.get().isNotEmpty() || excluded.get().isNotEmpty())
            }
        }

    /** Returns the error of the name, if any. */
    fun save(name: String, downloadNew: CheckboxState<Unit>?, includeInUpdate: CheckboxState<Unit>?): StringResource? {
        saveName(name)?.let { return it }

        updatePref(
            preferences.downloadNewChaptersInCategories(),
            preferences.excludeCategoriesInDownloadNew(),
            downloadNew,
        )?.let { preferences.downloadNewChapters().set(it) }
        if (preferences.libraryUpdateInterval().get() > 0 &&
            updatePref(
                preferences.libraryUpdateCategories(),
                preferences.libraryUpdateCategoriesExclude(),
                includeInUpdate,
            ) == false
        ) {
            preferences.libraryUpdateInterval().set(0)
            LibraryUpdateJob.setupTask(preferences.context, 0)
        }
        return null
    }

    private fun saveName(name: String): StringResource? {
        val currentCategory = category
        if (currentCategory?.id == 0) return null
        // FIXME: Don't do blocking
        val categories = runBlocking { getCategories.await() }
        if (categories.any { it.name.equals(name, true) && currentCategory?.id != it.id }) {
            return MR.strings.category_with_name_exists
        }
        if (name.isBlank()) return MR.strings.category_cannot_be_blank
        if (currentCategory == null) {
            val newCategory = Category.create(name)
            newCategory.order = (categories.maxOfOrNull { it.order } ?: 0) + 1
            newCategory.mangaSort = LibrarySort.Title.categoryValue
            newCategory.id = runBlocking { insertCategories.awaitOne(newCategory) }?.toInt()
            category = newCategory
        } else if (!name.equals(currentCategory.name, true)) {
            currentCategory.name = name
            runBlocking {
                updateCategories.awaitOne(CategoryUpdate(id = currentCategory.id!!.toLong(), name = name))
            }
        }
        return null
    }

    private fun getState(
        included: Preference<Set<String>>,
        excluded: Preference<Set<String>>,
    ): CheckboxState<Unit> {
        val categoryId = category?.id?.toString()
        return when (categoryId) {
            null -> CheckboxState.TriState.None(Unit)
            in included.get() -> CheckboxState.TriState.Include(Unit)
            in excluded.get() -> CheckboxState.TriState.Exclude(Unit)
            else -> CheckboxState.TriState.None(Unit)
        }
    }

    /** Update a pref based on checkbox, and return if the pref is not empty */
    private fun updatePref(
        included: Preference<Set<String>>,
        excluded: Preference<Set<String>>,
        state: CheckboxState<Unit>?,
    ): Boolean? {
        val categoryId = category?.id?.toString() ?: return null
        if (state == null) return null
        included.set(if (state.isIncluded) included.get() + categoryId else included.get() - categoryId)
        excluded.set(if (state.isExcluded) excluded.get() + categoryId else excluded.get() - categoryId)
        return included.get().isNotEmpty()
    }
}
