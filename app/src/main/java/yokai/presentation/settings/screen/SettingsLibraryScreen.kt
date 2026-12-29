package yokai.presentation.settings.screen

import android.app.TimePickerDialog
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.data.preference.DEVICE_BATTERY_NOT_LOW
import eu.kanade.tachiyomi.data.preference.DEVICE_CHARGING
import eu.kanade.tachiyomi.data.preference.DEVICE_ONLY_ON_WIFI
import eu.kanade.tachiyomi.data.preference.DelayedLibrarySuggestionsJob
import eu.kanade.tachiyomi.data.preference.LIBRARY_UPDATE_INTERVAL_CUSTOM
import eu.kanade.tachiyomi.data.preference.MANGA_CANCELLED
import eu.kanade.tachiyomi.data.preference.MANGA_HAS_UNREAD
import eu.kanade.tachiyomi.data.preference.MANGA_NON_COMPLETED
import eu.kanade.tachiyomi.data.preference.MANGA_NON_READ
import eu.kanade.tachiyomi.data.preference.MANGA_OUTSIDE_RELEASE_PERIOD
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.category.CategoryController
import eu.kanade.tachiyomi.ui.library.LibraryPresenter
import eu.kanade.tachiyomi.ui.library.display.TabbedLibraryDisplaySheet
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.compose.LocalRouter
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.domain.category.interactor.GetCategories
import yokai.domain.library.LibraryPreferences
import yokai.domain.manga.interactor.GetLibraryManga
import yokai.domain.ui.UiPreferences
import yokai.i18n.MR
import yokai.presentation.component.preference.Preference
import yokai.presentation.component.preference.widget.TriStateListDialog
import yokai.presentation.settings.ComposableSettings
import java.util.Calendar

object SettingsLibraryScreen : ComposableSettings() {

    private fun readResolve() = SettingsLibraryScreen

    override val useLegacyStyle = true

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = MR.strings.library

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val preferences: PreferencesHelper by injectLazy()
        val libraryPreferences: LibraryPreferences by injectLazy()
        val uiPreferences: UiPreferences by injectLazy()
        val getCategories: GetCategories by injectLazy()

        val initialCategories = remember { runBlocking { getCategories.await() } }
        val userCategories by remember { getCategories.subscribe() }.collectAsState(initial = initialCategories)
        val categories = remember(userCategories) { listOf(Category.createDefault(context)) + userCategories }

        return listOf(
            getGeneralGroup(preferences),
            getCategoriesGroup(preferences, categories, userCategories.size),
            getGlobalUpdatesGroup(preferences, libraryPreferences, categories),
            getBehaviorGroup(uiPreferences, libraryPreferences),
        )
    }

    @Composable
    private fun getGeneralGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        val context = LocalContext.current
        val router = LocalRouter.currentOrThrow
        val getLibraryManga: GetLibraryManga by injectLazy()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.general),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.removeArticles(),
                    title = stringResource(MR.strings.sort_by_ignoring_articles),
                    subtitle = stringResource(MR.strings.when_sorting_ignore_articles),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.showLibrarySearchSuggestions(),
                    title = stringResource(MR.strings.search_suggestions),
                    subtitle = stringResource(MR.strings.search_tips_show_periodically),
                    onValueChanged = { enabled ->
                        if (enabled) {
                            launchIO {
                                LibraryPresenter.setSearchSuggestion(preferences, getLibraryManga, Injekt.get())
                            }
                        } else {
                            DelayedLibrarySuggestionsJob.setupTask(context, false)
                            preferences.librarySearchSuggestion().set("")
                        }
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.display_options),
                    subtitle = stringResource(MR.strings.can_be_found_in_library_filters),
                    onClick = {
                        router.backstack.lastOrNull()?.controller?.let { TabbedLibraryDisplaySheet(it).show() }
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getCategoriesGroup(
        preferences: PreferencesHelper,
        categories: List<Category>,
        userCategoryCount: Int,
    ): Preference.PreferenceGroup {
        val router = LocalRouter.currentOrThrow
        val lastUsed = stringResource(MR.strings.last_used)
        val defaultCategoryEntries = mapOf(-2 to lastUsed, -1 to stringResource(MR.strings.always_ask)) +
            categories.mapNotNull { category -> category.id?.let { it to category.name } }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.categories),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(
                        if (userCategoryCount > 0) MR.strings.edit_categories else MR.strings.add_categories,
                    ),
                    subtitle = if (userCategoryCount > 0) {
                        pluralStringResource(MR.plurals.category_plural, userCategoryCount, userCategoryCount)
                    } else {
                        null
                    },
                    onClick = { router.pushController(CategoryController().withFadeTransaction()) },
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.defaultCategory(),
                    title = stringResource(MR.strings.default_category),
                    subtitleProvider = { value, entries -> entries[value] ?: lastUsed },
                    entries = defaultCategoryEntries.toImmutableMap(),
                ),
            ),
        )
    }

    @Composable
    private fun getGlobalUpdatesGroup(
        preferences: PreferencesHelper,
        libraryPreferences: LibraryPreferences,
        categories: List<Category>,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()

        val intervalPref = remember { preferences.libraryUpdateInterval() }
        val customTimePref = remember { preferences.libraryUpdateCustomTimeOfDay() }
        val includedPref = remember { preferences.libraryUpdateCategories() }
        val excludedPref = remember { preferences.libraryUpdateCategoriesExclude() }
        val interval by intervalPref.collectAsState()
        val customTime by customTimePref.collectAsState()
        val included by includedPref.collectAsState()
        val excluded by excludedPref.collectAsState()

        val deviceRestrictions = persistentMapOf(
            DEVICE_ONLY_ON_WIFI to stringResource(MR.strings.wifi),
            DEVICE_CHARGING to stringResource(MR.strings.charging),
            DEVICE_BATTERY_NOT_LOW to stringResource(MR.strings.battery_not_low),
        )

        var showCategoriesDialog by remember { mutableStateOf(false) }
        if (showCategoriesDialog) {
            TriStateListDialog(
                title = stringResource(MR.strings.categories),
                items = categories,
                initialChecked = categories.filter { it.id.toString() in included },
                initialInversed = categories.filter { it.id.toString() in excluded },
                itemLabel = { it.name },
                allItemLabel = stringResource(MR.strings.all),
                onDismissRequest = { showCategoriesDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    includedPref.set(newIncluded.map { it.id.toString() }.toSet())
                    excludedPref.set(newExcluded.map { it.id.toString() }.toSet())
                    showCategoriesDialog = false
                },
            )
        }
        val categoryEntries = categories.associate { it.id.toString() to it.name }.toImmutableMap()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.global_updates),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    pref = intervalPref,
                    title = stringResource(MR.strings.library_update_frequency),
                    entries = persistentMapOf(
                        0 to stringResource(MR.strings.manual),
                        12 to stringResource(MR.strings.every_12_hours),
                        24 to stringResource(MR.strings.daily),
                        48 to stringResource(MR.strings.every_2_days),
                        72 to stringResource(MR.strings.every_3_days),
                        168 to stringResource(MR.strings.weekly),
                        LIBRARY_UPDATE_INTERVAL_CUSTOM to stringResource(MR.strings.custom),
                    ),
                    onValueChanged = { newInterval ->
                        // Always cancel the previous task, it seems that sometimes they are not updated.
                        LibraryUpdateJob.setupTask(context, 0)
                        if (newInterval != 0) {
                            (context as? MainActivity)?.showNotificationPermissionPrompt(true)
                            LibraryUpdateJob.setupTask(context, newInterval)
                        }
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.library_update_custom_time),
                    subtitle = formatTimeOfDay(context, customTime),
                    enabled = interval == LIBRARY_UPDATE_INTERVAL_CUSTOM,
                    onClick = {
                        TimePickerDialog(
                            context,
                            { _, hourOfDay, minute ->
                                customTimePref.set(hourOfDay * 60 + minute)
                                LibraryUpdateJob.setupTask(context)
                            },
                            customTime / 60,
                            customTime % 60,
                            DateFormat.is24HourFormat(context),
                        ).show()
                    },
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    pref = preferences.libraryUpdateDeviceRestriction(),
                    title = stringResource(MR.strings.library_update_restriction),
                    subtitleProvider = { selected, entries ->
                        stringResource(MR.strings.restrictions_, entries.selectedNames(selected))
                    },
                    enabled = interval != 0,
                    entries = deviceRestrictions,
                    onValueChanged = {
                        // The job reads the restrictions, so it has to run after the new value is stored.
                        scope.launch { LibraryUpdateJob.setupTask(context) }
                        true
                    },
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    pref = preferences.libraryUpdateMangaRestriction(),
                    title = stringResource(MR.strings.pref_library_update_manga_restriction),
                    subtitleProvider = { selected, entries -> entries.selectedNames(selected) },
                    entries = persistentMapOf(
                        MANGA_HAS_UNREAD to stringResource(MR.strings.pref_update_only_completely_read),
                        MANGA_NON_READ to stringResource(MR.strings.pref_update_only_started),
                        MANGA_NON_COMPLETED to stringResource(MR.strings.pref_update_only_non_completed),
                        MANGA_CANCELLED to stringResource(MR.strings.pref_update_only_cancelled),
                        MANGA_OUTSIDE_RELEASE_PERIOD to
                            stringResource(MR.strings.pref_update_only_in_release_period),
                    ),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.categories),
                    subtitle = stringResource(
                        MR.strings.include_,
                        categoryEntries.selectedNames(included, MR.strings.all),
                    ) + "\n" + stringResource(MR.strings.exclude_, categoryEntries.selectedNames(excluded)),
                    onClick = { showCategoriesDialog = true },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.refreshCoversToo(),
                    title = stringResource(MR.strings.auto_refresh_covers),
                    subtitle = stringResource(MR.strings.auto_refresh_covers_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = libraryPreferences.fetchMetadataOnAdd(),
                    title = stringResource(MR.strings.fetch_metadata_on_add),
                    subtitle = stringResource(MR.strings.fetch_metadata_on_add_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = libraryPreferences.fetchChaptersOnAdd(),
                    title = stringResource(MR.strings.fetch_chapters_on_add),
                    subtitle = stringResource(MR.strings.fetch_chapters_on_add_summary),
                ),
            ),
        )
    }

    @Composable
    private fun getBehaviorGroup(
        uiPreferences: UiPreferences,
        libraryPreferences: LibraryPreferences,
    ): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_behavior),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = uiPreferences.enableChapterSwipeAction(),
                    title = stringResource(MR.strings.enable_chapter_swipe_action),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = uiPreferences.hideChapterMissingCount(),
                    title = stringResource(MR.strings.hide_missing_chapter_indicators),
                    subtitle = stringResource(MR.strings.hide_missing_chapter_indicators_summary),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    pref = libraryPreferences.markDuplicateReadChapterAsRead(),
                    title = stringResource(MR.strings.pref_mark_as_read_duplicate_read_chapter),
                    subtitleProvider = { selected, entries -> entries.selectedNames(selected) },
                    entries = persistentMapOf(
                        LibraryPreferences.MARK_DUPLICATE_READ_CHAPTER_READ_EXISTING to
                            stringResource(MR.strings.pref_mark_as_read_duplicate_read_chapter_existing),
                        LibraryPreferences.MARK_DUPLICATE_READ_CHAPTER_READ_NEW to
                            stringResource(MR.strings.pref_mark_as_read_duplicate_read_chapter_new),
                    ),
                ),
            ),
        )
    }

    @Composable
    private fun ImmutableMap<String, String>.selectedNames(
        selected: Set<String>,
        emptyRes: StringResource = MR.strings.none,
    ): String {
        return filterKeys { it in selected }.values.joinToString().ifEmpty { stringResource(emptyRes) }
    }

    private fun formatTimeOfDay(context: Context, minutesOfDay: Int): String {
        val time = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minutesOfDay / 60)
            set(Calendar.MINUTE, minutesOfDay % 60)
        }
        return DateFormat.getTimeFormat(context).format(time.time)
    }
}
