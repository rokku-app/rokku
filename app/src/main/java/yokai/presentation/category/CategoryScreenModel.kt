package yokai.presentation.category

import androidx.compose.runtime.Immutable
import cafe.adriel.voyager.core.model.StateScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.ui.library.LibrarySort
import eu.kanade.tachiyomi.util.system.launchIO
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uy.kohesive.injekt.injectLazy
import yokai.domain.category.interactor.DeleteCategories
import yokai.domain.category.interactor.GetCategories
import yokai.domain.category.interactor.InsertCategories
import yokai.domain.category.interactor.UpdateCategories
import yokai.domain.category.models.CategoryUpdate
import yokai.i18n.MR

class CategoryScreenModel : StateScreenModel<CategoryScreenModel.State>(State()) {

    private val deleteCategories: DeleteCategories by injectLazy()
    private val getCategories: GetCategories by injectLazy()
    private val insertCategories: InsertCategories by injectLazy()
    private val updateCategories: UpdateCategories by injectLazy()

    private val writeLock = Mutex()
    private val _errors = Channel<StringResource>(Channel.UNLIMITED)
    val errors = _errors.receiveAsFlow()

    init {
        screenModelScope.launchIO { writeLock.withLock { loadCategories() } }
    }

    fun edit(id: Int?) = mutableState.update { it.copy(editingId = id) }

    fun submit(id: Int, name: String) {
        val nameExists = state.value.items.any { it.id != id && it.name.equals(name, ignoreCase = true) }
        when {
            name.isBlank() -> _errors.trySend(MR.strings.category_cannot_be_blank)

            nameExists -> _errors.trySend(MR.strings.category_with_name_exists)

            else -> {
                edit(null)
                if (id == CREATE_ID) createCategory(name) else renameCategory(id, name)
            }
        }
    }

    private fun createCategory(name: String) = write {
        val category = Category.create(name).apply {
            order = getCategories.await().maxOfOrNull { it.order }.let { (it ?: 0) + 1 }
            mangaSort = LibrarySort.Title.categoryValue
        }
        insertCategories.awaitOne(category)
        val categories = getCategories.await()
        val created = categories.find { it.name == name } ?: return@write
        saveOrder(listOfNotNull(created.id) + categories.mapNotNull { it.id }.filter { it != created.id })
        loadCategories()
    }

    private fun renameCategory(id: Int, name: String) {
        mutableState.update { state ->
            state.copy(items = state.items.map { if (it.id == id) it.copy(name = name) else it }.toImmutableList())
        }
        write { updateCategories.awaitOne(CategoryUpdate(id = id.toLong(), name = name)) }
    }

    fun move(id: Int, step: Int) = mutableState.update { state ->
        val from = state.visibleItems.indexOfFirst { it.id == id }
        val neighbor = state.visibleItems.getOrNull(from + step) ?: return@update state
        val items = state.items.toMutableList()
        val item = items.removeAt(items.indexOfFirst { it.id == id })
        val target = items.indexOfFirst { it.id == neighbor.id }
        items.add(if (step > 0) target + 1 else target, item)
        state.copy(items = items.toImmutableList())
    }

    fun saveOrder() {
        val ids = state.value.items.map { it.id }
        write { saveOrder(ids) }
    }

    /** Hides the category until the deletion is confirmed or undone. */
    fun deleteCategory(id: Int) {
        confirmDelete()
        mutableState.update { it.copy(pendingDeleteId = id, editingId = null) }
    }

    fun undoDelete() = mutableState.update { it.copy(pendingDeleteId = null) }

    fun confirmDelete() {
        val id = state.value.pendingDeleteId ?: return
        mutableState.update { state ->
            state.copy(items = state.items.filter { it.id != id }.toImmutableList(), pendingDeleteId = null)
        }
        write { deleteCategories.awaitOne(id.toLong()) }
    }

    override fun onDispose() {
        confirmDelete()
        super.onDispose()
    }

    /** Runs outside of the screen's scope, leaving right after a change must not lose it. */
    private fun write(block: suspend () -> Unit) {
        launchIO { writeLock.withLock { block() } }
    }

    private suspend fun saveOrder(ids: List<Int>) {
        updateCategories.await(
            ids.mapIndexed { index, id -> CategoryUpdate(id = id.toLong(), order = index.toLong()) },
        )
    }

    private suspend fun loadCategories() {
        val items = getCategories.await().mapNotNull { category -> category.id?.let { Item(it, category.name) } }
        mutableState.update { it.copy(items = items.toImmutableList(), isLoading = false) }
    }

    @Immutable
    data class Item(val id: Int, val name: String)

    @Immutable
    data class State(
        val items: ImmutableList<Item> = persistentListOf(),
        val isLoading: Boolean = true,
        val editingId: Int? = null,
        val pendingDeleteId: Int? = null,
    ) {
        val visibleItems: List<Item> = items.filter { it.id != pendingDeleteId }
    }

    companion object {
        const val CREATE_ID = Int.MIN_VALUE
    }
}
