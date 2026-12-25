package yokai.presentation.settings.screen

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.updater.AppDownloadInstallJob
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.ExtensionUpdateJob
import eu.kanade.tachiyomi.extension.model.ContentWarning
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.migration.MigrationController
import eu.kanade.tachiyomi.ui.source.searchhistory.clearSearchHistory
import eu.kanade.tachiyomi.util.compose.LocalRouter
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import eu.kanade.tachiyomi.util.view.setAction
import eu.kanade.tachiyomi.util.view.snack
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import uy.kohesive.injekt.injectLazy
import yokai.domain.base.BasePreferences
import yokai.domain.base.BasePreferences.ExtensionInstaller
import yokai.domain.source.SourcePreferences
import yokai.domain.ui.UiPreferences
import yokai.i18n.MR
import yokai.presentation.component.preference.Preference
import yokai.presentation.component.preference.widget.SwitchPreferenceWidget
import yokai.presentation.extension.repo.ExtensionRepoController
import yokai.presentation.settings.ComposableSettings

object SettingsBrowseScreen : ComposableSettings() {

    private fun readResolve() = SettingsBrowseScreen

    override val useLegacyStyle = true

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = MR.strings.browse

    @Composable
    override fun getPreferences(): List<Preference> {
        val preferences: PreferencesHelper by injectLazy()
        val basePreferences: BasePreferences by injectLazy()
        val uiPreferences: UiPreferences by injectLazy()
        val sourcePreferences: SourcePreferences by injectLazy()

        return listOf(
            Preference.PreferenceItem.SwitchPreference(
                pref = preferences.hideInLibraryItems(),
                title = stringResource(MR.strings.hide_in_library_items),
            ),
            Preference.PreferenceItem.SwitchPreference(
                pref = preferences.showDuplicateInLibraryItems(),
                title = stringResource(MR.strings.show_duplicate_in_library_items),
                subtitle = stringResource(MR.strings.show_duplicate_in_library_items_summary),
            ),
            getExtensionsGroup(preferences, basePreferences),
            getContentWarningsPreference(preferences),
            getApplyContentWarningsPreference(preferences),
            Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.does_not_prevent_unofficial_nsfw)),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.pref_global_search),
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = preferences.onlySearchPinned(),
                        title = stringResource(MR.strings.only_search_pinned_when),
                    ),
                ),
            ),
            getSearchHistoryGroup(preferences),
            getMigrationGroup(preferences),
            getSourcesGroup(uiPreferences, sourcePreferences),
        )
    }

    @Composable
    private fun getExtensionsGroup(
        preferences: PreferencesHelper,
        basePreferences: BasePreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val router = LocalRouter.currentOrThrow
        val checkForUpdatesPref = remember { preferences.automaticExtUpdates() }
        val checkForUpdates by checkForUpdatesPref.collectAsState()
        val canAutoInstall = remember { ExtensionManager.canAutoInstallUpdates() }
        val installer by remember { basePreferences.extensionInstaller() }.collectAsState()

        var notifyUpdated by remember { mutableStateOf(context.isExtUpdatedChannelEnabled()) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            notifyUpdated = context.isExtUpdatedChannelEnabled()
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.extensions),
            preferenceItems = buildList {
                add(
                    Preference.PreferenceItem.TextPreference(
                        title = stringResource(MR.strings.source_repos),
                        onClick = { router.pushController(ExtensionRepoController().withFadeTransaction()) },
                    ),
                )
                add(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = checkForUpdatesPref,
                        title = stringResource(MR.strings.check_for_extension_updates),
                        onValueChanged = {
                            ExtensionUpdateJob.setupTask(context, it)
                            true
                        },
                    ),
                )
                if (canAutoInstall && checkForUpdates) {
                    add(
                        Preference.PreferenceItem.ListPreference(
                            pref = preferences.autoUpdateExtensions(),
                            title = stringResource(MR.strings.auto_update_extensions),
                            entries = persistentMapOf(
                                AppDownloadInstallJob.ALWAYS to stringResource(MR.strings.over_any_network),
                                AppDownloadInstallJob.ONLY_ON_UNMETERED to stringResource(MR.strings.over_wifi_only),
                                AppDownloadInstallJob.NEVER to stringResource(MR.strings.dont_auto_update),
                            ),
                        ),
                    )
                    if (installer != ExtensionInstaller.SHIZUKU) {
                        add(
                            Preference.PreferenceItem.InfoPreference(
                                stringResource(MR.strings.some_extensions_may_not_update),
                            ),
                        )
                    }
                    add(
                        Preference.PreferenceItem.CustomPreference(
                            title = stringResource(MR.strings.notify_extension_updated),
                        ) { item ->
                            SwitchPreferenceWidget(
                                title = item.title,
                                checked = notifyUpdated,
                                onCheckedChanged = { context.openExtUpdatedChannelSettings() },
                            )
                        },
                    )
                }
            }.toImmutableList(),
        )
    }

    @Composable
    private fun getContentWarningsPreference(
        preferences: PreferencesHelper,
    ): Preference.PreferenceItem.MultiSelectListPreference {
        val context = LocalContext.current
        val pref = remember { preferences.enabledContentWarnings() }
        val title = stringResource(MR.strings.pref_allowed_content_warnings)
        val labels = ContentWarning.entries.associate { it.name to stringResource(it.labelRes()) }

        return Preference.PreferenceItem.MultiSelectListPreference(
            pref = pref,
            title = title,
            subtitleProvider = { enabled, _ -> labels.filterKeys { it in enabled }.values.joinToString() },
            entries = labels.filterKeys { it != ContentWarning.SAFE.name }.toImmutableMap(),
            onValueChanged = { selected ->
                val newValue = selected + ContentWarning.SAFE.name
                if (
                    pref.get().containsAll(newValue) ||
                    (context as FragmentActivity).authenticate(title)
                ) {
                    pref.set(newValue)
                }
                false
            },
        )
    }

    @Composable
    private fun getApplyContentWarningsPreference(
        preferences: PreferencesHelper,
    ): Preference.PreferenceItem.SwitchPreference {
        val context = LocalContext.current
        val title = stringResource(MR.strings.pref_apply_content_warnings_to_installed)

        return Preference.PreferenceItem.SwitchPreference(
            pref = preferences.applyContentWarningsToInstalled(),
            title = title,
            subtitle = stringResource(MR.strings.pref_apply_content_warnings_to_installed_summary),
            onValueChanged = { enabled -> enabled || (context as FragmentActivity).authenticate(title) },
        )
    }

    @Composable
    private fun getSearchHistoryGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        val view = LocalView.current
        val historyPref = remember { preferences.browseSearchHistory() }
        val history by historyPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.search_history),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.showBrowseSearchHistory(),
                    title = stringResource(MR.strings.show_recent_searches),
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.clear_history),
                    enabled = history.isNotEmpty(),
                    onClick = {
                        val oldHistory = historyPref.get()
                        preferences.clearSearchHistory()
                        view.showUndoSnackBar(MR.strings.search_history_cleared) { historyPref.set(oldHistory) }
                    },
                ),
            ),
        )
    }

    @Composable
    private fun getMigrationGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        val view = LocalView.current
        val router = LocalRouter.currentOrThrow
        val sourceManager: SourceManager by injectLazy()
        val showSkipPreMigration = remember {
            preferences.skipPreMigration().get() || preferences.migrationSources().isSet()
        }

        fun setMigrationSources(sources: String) {
            val oldSources = preferences.migrationSources().get()
            preferences.migrationSources().set(sources)
            view.showUndoSnackBar(MR.strings.migration_sources_changed) {
                preferences.migrationSources().set(oldSources)
            }
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.migration),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.source_migration),
                    onClick = { router.pushController(MigrationController().withFadeTransaction()) },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.skipPreMigration(),
                    title = stringResource(MR.strings.skip_pre_migration),
                    subtitle = stringResource(MR.strings.use_last_saved_migration_preferences),
                    enabled = showSkipPreMigration,
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.match_pinned_sources),
                    subtitle = stringResource(MR.strings.only_enable_pinned_for_migration),
                    onClick = { setMigrationSources(preferences.pinnedCatalogues().get().joinToString("/")) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.match_enabled_sources),
                    subtitle = stringResource(MR.strings.only_enable_enabled_for_migration),
                    onClick = {
                        val languages = preferences.enabledLanguages().get()
                        val hiddenSources = preferences.hiddenSources().get()
                        setMigrationSources(
                            sourceManager.getCatalogueSources()
                                .filter { it.lang in languages && it.id.toString() !in hiddenSources }
                                .sortedBy { "(${it.lang}) ${it.name}" }
                                .joinToString("/") { it.id.toString() },
                        )
                    },
                ),
                Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.you_can_migrate_in_library)),
            ),
        )
    }

    @Composable
    private fun getSourcesGroup(
        uiPreferences: UiPreferences,
        sourcePreferences: SourcePreferences,
    ): Preference.PreferenceGroup {
        val relatedMangasPref = remember { sourcePreferences.relatedMangas() }
        val relatedMangas by relatedMangasPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.sources),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = uiPreferences.enableSourceSwipeAction(),
                    title = stringResource(MR.strings.enable_source_swipe_action),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = relatedMangasPref,
                    title = stringResource(MR.strings.pref_related_mangas),
                    subtitle = stringResource(MR.strings.pref_related_mangas_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = uiPreferences.expandRelatedMangas(),
                    title = stringResource(MR.strings.pref_expand_related_mangas),
                    subtitle = stringResource(MR.strings.pref_expand_related_mangas_summary),
                    enabled = relatedMangas,
                ),
            ),
        )
    }

    private fun ContentWarning.labelRes(): StringResource = when (this) {
        ContentWarning.SAFE -> MR.strings.ext_content_warning_safe
        ContentWarning.MIXED -> MR.strings.ext_mixed_short
        ContentWarning.NSFW -> MR.strings.nsfw_short
    }

    private fun Context.isExtUpdatedChannelEnabled(): Boolean =
        Notifications.isNotificationChannelEnabled(this, Notifications.CHANNEL_EXT_UPDATED)

    private fun Context.openExtUpdatedChannelSettings() {
        startActivity(
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, BuildConfig.APPLICATION_ID)
                .putExtra(Settings.EXTRA_CHANNEL_ID, Notifications.CHANNEL_EXT_UPDATED),
        )
    }

    private fun View.showUndoSnackBar(message: StringResource, onUndo: () -> Unit) {
        val snackBar = snack(message) { setAction(MR.strings.undo) { onUndo() } }
        (context as? MainActivity)?.setUndoSnackBar(snackBar)
    }
}
