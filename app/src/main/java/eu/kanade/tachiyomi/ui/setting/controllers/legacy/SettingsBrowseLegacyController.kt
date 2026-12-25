package eu.kanade.tachiyomi.ui.setting.controllers.legacy

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.fragment.app.FragmentActivity
import androidx.preference.PreferenceScreen
import androidx.preference.SwitchPreferenceCompat
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.notification.Notifications
import eu.kanade.tachiyomi.data.preference.PreferenceKeys
import eu.kanade.tachiyomi.data.preference.changesIn
import eu.kanade.tachiyomi.data.updater.AppDownloadInstallJob
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.extension.ExtensionUpdateJob
import eu.kanade.tachiyomi.extension.model.ContentWarning
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.migration.MigrationController
import eu.kanade.tachiyomi.ui.setting.SettingsLegacyController
import eu.kanade.tachiyomi.ui.setting.bindTo
import eu.kanade.tachiyomi.ui.setting.defaultValue
import eu.kanade.tachiyomi.ui.setting.infoPreference
import eu.kanade.tachiyomi.ui.setting.intListPreference
import eu.kanade.tachiyomi.ui.setting.onChange
import eu.kanade.tachiyomi.ui.setting.onClick
import eu.kanade.tachiyomi.ui.setting.preference
import eu.kanade.tachiyomi.ui.setting.preferenceCategory
import eu.kanade.tachiyomi.ui.setting.switchPreference
import eu.kanade.tachiyomi.ui.source.searchhistory.clearSearchHistory
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.authenticate
import eu.kanade.tachiyomi.util.system.materialAlertDialog
import eu.kanade.tachiyomi.util.view.setAction
import eu.kanade.tachiyomi.util.view.snack
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import kotlinx.coroutines.launch
import uy.kohesive.injekt.injectLazy
import yokai.domain.base.BasePreferences.ExtensionInstaller
import yokai.domain.source.SourcePreferences
import yokai.domain.ui.UiPreferences
import yokai.i18n.MR
import yokai.presentation.extension.repo.ExtensionRepoController
import yokai.util.lang.getString
import android.R as AR
import eu.kanade.tachiyomi.ui.setting.summaryMRes as summaryRes
import eu.kanade.tachiyomi.ui.setting.titleMRes as titleRes

class SettingsBrowseLegacyController : SettingsLegacyController() {

    val sourceManager: SourceManager by injectLazy()
    var updatedExtNotifPref: SwitchPreferenceCompat? = null

    private val uiPreferences: UiPreferences by injectLazy()
    private val sourcePreferences: SourcePreferences by injectLazy()

    override fun setupPreferenceScreen(screen: PreferenceScreen) = screen.apply {
        titleRes = MR.strings.browse

        preferenceCategory {
            switchPreference {
                bindTo(preferences.hideInLibraryItems())
                titleRes = MR.strings.hide_in_library_items
            }
            switchPreference {
                bindTo(preferences.showDuplicateInLibraryItems())
                titleRes = MR.strings.show_duplicate_in_library_items
                summaryRes = MR.strings.show_duplicate_in_library_items_summary
            }
        }

        preferenceCategory {
            titleRes = MR.strings.extensions
            preference {
                title = context.getString(MR.strings.source_repos)
                onClick { router.pushController(ExtensionRepoController().withFadeTransaction()) }
            }
            switchPreference {
                key = PreferenceKeys.automaticExtUpdates
                titleRes = MR.strings.check_for_extension_updates
                defaultValue = true

                onChange {
                    it as Boolean
                    ExtensionUpdateJob.setupTask(context, it)
                    true
                }
            }
            if (ExtensionManager.canAutoInstallUpdates()) {
                val intPref = intListPreference(activity) {
                    key = PreferenceKeys.autoUpdateExtensions
                    titleRes = MR.strings.auto_update_extensions
                    entryRange = 0..2
                    entriesRes = arrayOf(
                        MR.strings.over_any_network,
                        MR.strings.over_wifi_only,
                        MR.strings.dont_auto_update,
                    )
                    defaultValue = AppDownloadInstallJob.ONLY_ON_UNMETERED
                }
                val infoPref = if (basePreferences.extensionInstaller().get() != ExtensionInstaller.SHIZUKU) {
                    infoPreference(MR.strings.some_extensions_may_not_update)
                } else {
                    null
                }
                val switchPref = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    switchPreference {
                        key = "notify_ext_updated"
                        isPersistent = false
                        titleRes = MR.strings.notify_extension_updated
                        isChecked = Notifications.isNotificationChannelEnabled(
                            context,
                            Notifications.CHANNEL_EXT_UPDATED,
                        )
                        updatedExtNotifPref = this
                        onChange {
                            false
                        }
                        onClick {
                            val intent =
                                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                    putExtra(Settings.EXTRA_APP_PACKAGE, BuildConfig.APPLICATION_ID)
                                    putExtra(
                                        Settings.EXTRA_CHANNEL_ID,
                                        Notifications.CHANNEL_EXT_UPDATED,
                                    )
                                }
                            startActivity(intent)
                        }
                    }
                } else {
                    null
                }
                preferences.automaticExtUpdates().changesIn(viewScope) { value ->
                    arrayOf(intPref, infoPref, switchPref).forEach { it?.isVisible = value }
                }
            }
        }

        preference {
            titleRes = MR.strings.pref_allowed_content_warnings

            val pref = preferences.enabledContentWarnings()
            fun ContentWarning.title() = context.getString(
                when (this) {
                    ContentWarning.SAFE -> MR.strings.ext_content_warning_safe
                    ContentWarning.MIXED -> MR.strings.ext_mixed_short
                    ContentWarning.NSFW -> MR.strings.nsfw_short
                },
            )

            pref.changesIn(viewScope) { enabled ->
                summary = ContentWarning.entries
                    .filter { it.name in enabled }
                    .joinToString { it.title() }
            }

            onClick {
                val entries = ContentWarning.entries.filter { it != ContentWarning.SAFE }
                val current = pref.get()
                val checked = BooleanArray(entries.size) { entries[it].name in current }

                context.materialAlertDialog()
                    .setTitle(context.getString(MR.strings.pref_allowed_content_warnings))
                    .setMultiChoiceItems(
                        entries.map { it.title() }.toTypedArray(),
                        checked,
                    ) { _, which, isChecked -> checked[which] = isChecked }
                    .setPositiveButton(AR.string.ok) { _, _ ->
                        val newValue =
                            entries.filterIndexed { i, _ -> checked[i] }.map { it.name }.toSet() + ContentWarning.SAFE.name
                        viewScope.launch {
                            if (newValue.all { it in current } ||
                                (activity as FragmentActivity).authenticate(context.getString(MR.strings.pref_allowed_content_warnings))
                            ) {
                                pref.set(newValue)
                            }
                        }
                    }
                    .setNegativeButton(AR.string.cancel, null)
                    .show()
            }
        }
        switchPreference {
            bindTo(preferences.applyContentWarningsToInstalled())
            titleRes = MR.strings.pref_apply_content_warnings_to_installed
            summaryRes = MR.strings.pref_apply_content_warnings_to_installed_summary

            onChange { newValue ->
                if (newValue as Boolean) return@onChange true
                viewScope.launch {
                    if ((activity as FragmentActivity).authenticate(context.getString(MR.strings.pref_apply_content_warnings_to_installed))) {
                        isChecked = false
                    }
                }
                false
            }
        }
        infoPreference(MR.strings.does_not_prevent_unofficial_nsfw)

        preferenceCategory {
            titleRes = MR.strings.pref_global_search
            switchPreference {
                key = PreferenceKeys.onlySearchPinned
                titleRes = MR.strings.only_search_pinned_when
            }
        }

        preferenceCategory {
            titleRes = MR.strings.search_history
            switchPreference {
                bindTo(preferences.showBrowseSearchHistory())
                titleRes = MR.strings.show_recent_searches
            }
            preference {
                key = "pref_clear_search_history"
                titleRes = MR.strings.clear_history

                preferences
                    .browseSearchHistory()
                    .changesIn(viewScope) { history ->
                        isVisible = history.isNotEmpty()
                    }

                onClick {
                    val oldHistory = preferences.browseSearchHistory().get()
                    preferences.clearSearchHistory()
                    (activity as? MainActivity)?.setUndoSnackBar(
                        view?.snack(MR.strings.search_history_cleared) {
                            setAction(MR.strings.undo) {
                                preferences.browseSearchHistory().set(oldHistory)
                            }
                        },
                    )
                }
            }
        }

        preferenceCategory {
            titleRes = MR.strings.migration
            // Only show this if someone has mass migrated manga once

            preference {
                titleRes = MR.strings.source_migration
                onClick { router.pushController(MigrationController().withFadeTransaction()) }
            }
            if (preferences.skipPreMigration().get() || preferences.migrationSources()
                    .isSet()
            ) {
                switchPreference {
                    key = PreferenceKeys.skipPreMigration
                    titleRes = MR.strings.skip_pre_migration
                    summaryRes = MR.strings.use_last_saved_migration_preferences
                    defaultValue = false
                }
            }
            preference {
                key = "match_pinned_sources"
                titleRes = MR.strings.match_pinned_sources
                summaryRes = MR.strings.only_enable_pinned_for_migration
                onClick {
                    val ogSources = preferences.migrationSources().get()
                    val pinnedSources =
                        preferences.pinnedCatalogues().get().joinToString("/")
                    preferences.migrationSources().set(pinnedSources)
                    (activity as? MainActivity)?.setUndoSnackBar(
                        view?.snack(
                            MR.strings.migration_sources_changed,
                        ) {
                            setAction(MR.strings.undo) {
                                preferences.migrationSources().set(ogSources)
                            }
                        },
                    )
                }
            }

            preference {
                key = "match_enabled_sources"
                titleRes = MR.strings.match_enabled_sources
                summaryRes = MR.strings.only_enable_enabled_for_migration
                onClick {
                    val ogSources = preferences.migrationSources().get()
                    val languages = preferences.enabledLanguages().get()
                    val hiddenCatalogues = preferences.hiddenSources().get()
                    val enabledSources =
                        sourceManager.getCatalogueSources().filter { it.lang in languages }
                            .filterNot { it.id.toString() in hiddenCatalogues }
                            .sortedBy { "(${it.lang}) ${it.name}" }
                            .joinToString("/") { it.id.toString() }
                    preferences.migrationSources().set(enabledSources)
                    (activity as? MainActivity)?.setUndoSnackBar(
                        view?.snack(
                            MR.strings.migration_sources_changed,
                        ) {
                            setAction(MR.strings.undo) {
                                preferences.migrationSources().set(ogSources)
                            }
                        },
                    )
                }
            }

            infoPreference(MR.strings.you_can_migrate_in_library)
        }

        preferenceCategory {
            titleRes = MR.strings.sources

            switchPreference {
                bindTo(uiPreferences.enableSourceSwipeAction())
                titleRes = MR.strings.enable_source_swipe_action
            }
            switchPreference {
                bindTo(sourcePreferences.relatedMangas())
                titleRes = MR.strings.pref_related_mangas
                summaryRes = MR.strings.pref_related_mangas_summary
            }
            switchPreference {
                bindTo(uiPreferences.expandRelatedMangas())
                titleRes = MR.strings.pref_expand_related_mangas
                summaryRes = MR.strings.pref_expand_related_mangas_summary

                visibleIf(sourcePreferences.relatedMangas()) { it }
            }
        }
    }

    override fun onActivityResumed(activity: Activity) {
        super.onActivityResumed(activity)
        updatedExtNotifPref?.isChecked =
            Notifications.isNotificationChannelEnabled(activity, Notifications.CHANNEL_EXT_UPDATED)
    }
}
