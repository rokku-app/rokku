package yokai.presentation.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.runBlocking
import uy.kohesive.injekt.injectLazy
import yokai.domain.category.interactor.GetCategories
import yokai.domain.download.DownloadPreferences
import yokai.i18n.MR
import yokai.presentation.component.preference.Preference
import yokai.presentation.component.preference.widget.TriStateListDialog
import yokai.presentation.settings.ComposableSettings

object SettingsDownloadScreen : ComposableSettings() {

    private fun readResolve() = SettingsDownloadScreen

    override val useLegacyStyle = true

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = MR.strings.downloads

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val preferences: PreferencesHelper by injectLazy()
        val downloadPreferences: DownloadPreferences by injectLazy()
        val getCategories: GetCategories by injectLazy()

        val initialCategories = remember { runBlocking { getCategories.await() } }
        val userCategories by remember { getCategories.subscribe() }.collectAsState(initial = initialCategories)
        val categories = remember(userCategories) { listOf(Category.createDefault(context)) + userCategories }

        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                pref = preferences.downloadOnlyOverWifi(),
                title = stringResource(MR.strings.only_download_over_wifi),
            ),
            Preference.PreferenceItem.SwitchPreference(
                pref = preferences.saveChaptersAsCBZ(),
                title = stringResource(MR.strings.save_chapters_as_cbz),
            ),
            Preference.PreferenceItem.SwitchPreference(
                pref = preferences.splitTallImages(),
                title = stringResource(MR.strings.split_tall_images),
                subtitle = stringResource(MR.strings.split_tall_images_summary),
            ),
            Preference.PreferenceItem.SwitchPreference(
                pref = downloadPreferences.downloadWithId(),
                title = stringResource(MR.strings.download_with_id),
                subtitle = stringResource(MR.strings.download_with_id_details),
            ),
            Preference.PreferenceItem.ListPreference(
                pref = downloadPreferences.parallelSourceLimit(),
                title = stringResource(MR.strings.pref_download_concurrent_sources),
                entries = (1..10).associateWith { it.toString() }.toImmutableMap(),
            ),
            Preference.PreferenceItem.ListPreference(
                pref = downloadPreferences.parallelPageLimit(),
                title = stringResource(MR.strings.pref_download_concurrent_pages),
                subtitle = stringResource(MR.strings.pref_download_concurrent_pages_summary),
                entries = (1..15).associateWith { it.toString() }.toImmutableMap(),
            ),
            Preference.PreferenceItem.ListPreference(
                pref = downloadPreferences.pauseBelowFreeSpaceMb(),
                title = stringResource(MR.strings.pause_downloads_low_space),
                entries = persistentMapOf(
                    0 to stringResource(MR.strings.disabled),
                    500 to "500 MB",
                    1024 to "1 GB",
                    2048 to "2 GB",
                    5120 to "5 GB",
                ),
            ),
            getRemoveAfterReadGroup(preferences, categories),
            getDownloadNewChaptersGroup(preferences, categories),
            getDownloadAheadGroup(preferences),
            getAutomaticRemovalGroup(preferences),
        )
    }

    @Composable
    private fun getRemoveAfterReadGroup(
        preferences: PreferencesHelper,
        categories: List<Category>,
    ): Preference.PreferenceGroup {
        val removeAfterReadSlotsPref = remember { preferences.removeAfterReadSlots() }
        val removeAfterReadSlots by removeAfterReadSlotsPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.remove_after_read),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.removeAfterMarkedAsRead(),
                    title = stringResource(MR.strings.remove_when_marked_as_read),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = removeAfterReadSlotsPref,
                    title = stringResource(MR.strings.remove_after_read),
                    entries = persistentMapOf(
                        -1 to stringResource(MR.strings.never),
                        0 to stringResource(MR.strings.last_read_chapter),
                        1 to stringResource(MR.strings.second_to_last),
                        2 to stringResource(MR.strings.third_to_last),
                        3 to stringResource(MR.strings.fourth_to_last),
                        4 to stringResource(MR.strings.fifth_to_last),
                    ),
                ),
                Preference.PreferenceItem.MultiSelectListPreference(
                    pref = preferences.removeExcludeCategories(),
                    title = stringResource(MR.strings.pref_remove_exclude_categories),
                    subtitleProvider = { selected, _ -> categoryNames(categories, selected, MR.strings.none) },
                    enabled = removeAfterReadSlots != -1,
                    entries = categories.associate { it.id.toString() to it.name }.toImmutableMap(),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.removeBookmarkedChapters(),
                    title = stringResource(MR.strings.allow_deleting_bookmarked_chapters),
                ),
            ),
        )
    }

    @Composable
    private fun getDownloadNewChaptersGroup(
        preferences: PreferencesHelper,
        categories: List<Category>,
    ): Preference.PreferenceGroup {
        val downloadNewPref = remember { preferences.downloadNewChapters() }
        val includedPref = remember { preferences.downloadNewChaptersInCategories() }
        val excludedPref = remember { preferences.excludeCategoriesInDownloadNew() }
        val downloadNew by downloadNewPref.collectAsState()
        val included by includedPref.collectAsState()
        val excluded by excludedPref.collectAsState()

        var showDialog by remember { mutableStateOf(false) }
        if (showDialog) {
            TriStateListDialog(
                title = stringResource(MR.strings.categories),
                items = categories,
                initialChecked = categories.filter { it.id.toString() in included },
                initialInversed = categories.filter { it.id.toString() in excluded },
                itemLabel = { it.name },
                allItemLabel = stringResource(MR.strings.all),
                onDismissRequest = { showDialog = false },
                onValueChanged = { newIncluded, newExcluded ->
                    includedPref.set(newIncluded.map { it.id.toString() }.toSet())
                    excludedPref.set(newExcluded.map { it.id.toString() }.toSet())
                    showDialog = false
                },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.download_new_chapters),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = downloadNewPref,
                    title = stringResource(MR.strings.download_new_chapters),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.categories),
                    subtitle = stringResource(
                        MR.strings.include_,
                        categoryNames(categories, included, MR.strings.all),
                    ) + "\n" + stringResource(
                        MR.strings.exclude_,
                        categoryNames(categories, excluded, MR.strings.none),
                    ),
                    enabled = downloadNew,
                    onClick = { showDialog = true },
                ),
            ),
        )
    }

    @Composable
    private fun getDownloadAheadGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.download_ahead),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.autoDownloadWhileReading(),
                    title = stringResource(MR.strings.auto_download_while_reading),
                    entries = listOf(0, 2, 3, 5, 10).associateWith {
                        if (it == 0) {
                            stringResource(MR.strings.never)
                        } else {
                            pluralStringResource(MR.plurals.next_unread_chapters, it, it)
                        }
                    }.toImmutableMap(),
                ),
                Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.download_ahead_info)),
            ),
        )
    }

    @Composable
    private fun getAutomaticRemovalGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.automatic_removal),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.deleteRemovedChapters(),
                    title = stringResource(MR.strings.delete_removed_chapters),
                    subtitle = stringResource(MR.strings.delete_downloaded_if_removed_online),
                    entries = persistentMapOf(
                        0 to stringResource(MR.strings.ask_on_chapters_page),
                        1 to stringResource(MR.strings.always_keep),
                        2 to stringResource(MR.strings.always_delete),
                    ),
                ),
            ),
        )
    }

    @Composable
    private fun categoryNames(
        categories: List<Category>,
        selectedIds: Set<String>,
        emptyRes: StringResource,
    ): String {
        return categories
            .filter { it.id.toString() in selectedIds }
            .joinToString { it.name }
            .ifEmpty { stringResource(emptyRes) }
    }
}
