package yokai.presentation.settings.screen

import android.content.Context
import android.content.Intent
import android.content.res.XmlResourceParser
import android.os.Build
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.os.LocaleListCompat
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.asDateFormat
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.updater.AppDownloadInstallJob
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.systemLangContext
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import uy.kohesive.injekt.injectLazy
import yokai.domain.base.BasePreferences
import yokai.i18n.MR
import yokai.presentation.component.preference.Preference
import yokai.presentation.settings.ComposableSettings
import yokai.util.lang.getString
import java.util.Date

object SettingsGeneralScreen : ComposableSettings() {

    private fun readResolve() = SettingsGeneralScreen

    override val useLegacyStyle = true

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = MR.strings.general

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val preferences: PreferencesHelper by injectLazy()
        val basePreferences: BasePreferences by injectLazy()

        return buildList {
            add(getStartingScreenPreference(preferences))
            add(
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.backReturnsToStart(),
                    title = stringResource(MR.strings.back_to_start),
                    subtitle = stringResource(MR.strings.pressing_back_to_start),
                ),
            )
            add(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_manage_notifications),
                    onClick = {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    },
                ),
            )
            add(getAppShortcutsGroup(preferences))
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && BuildConfig.INCLUDE_UPDATER) {
                add(getAutoUpdatesGroup(preferences))
            }
            add(getLocaleGroup(preferences))
            add(getNavigationGroup(basePreferences))
        }
    }

    @Composable
    private fun getStartingScreenPreference(preferences: PreferencesHelper): Preference {
        val startingTabPref = remember { preferences.startingTab() }
        val startingTab by startingTabPref.collectAsState()

        // Positive values hold the last used tab, so they all mean "last used".
        val selected = startingTab.takeIf { it in -3..-1 } ?: 0

        return Preference.PreferenceItem.BasicListPreference(
            value = selected.toString(),
            title = stringResource(MR.strings.starting_screen),
            entries = persistentMapOf(
                "0" to stringResource(MR.strings.last_used_library_recents),
                "-1" to stringResource(MR.strings.library),
                "-2" to stringResource(MR.strings.recents),
                "-3" to stringResource(MR.strings.browse),
            ),
            onValueChanged = {
                startingTabPref.set(it.toInt())
                true
            },
        )
    }

    @Composable
    private fun getAppShortcutsGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.app_shortcuts),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.showSeriesInShortcuts(),
                    title = stringResource(MR.strings.show_recent_series),
                    subtitle = stringResource(MR.strings.includes_recently_read_updated_added),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.showSourcesInShortcuts(),
                    title = stringResource(MR.strings.show_recent_sources),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.openChapterInShortcuts(),
                    title = stringResource(MR.strings.series_opens_new_chapters),
                    subtitle = stringResource(MR.strings.no_new_chapters_open_details),
                ),
            ),
        )
    }

    @Composable
    private fun getAutoUpdatesGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.auto_updates),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.appShouldAutoUpdate(),
                    title = stringResource(MR.strings.auto_update_app),
                    entries = persistentMapOf(
                        AppDownloadInstallJob.ALWAYS to stringResource(MR.strings.over_any_network),
                        AppDownloadInstallJob.ONLY_ON_UNMETERED to stringResource(MR.strings.over_wifi_only),
                        AppDownloadInstallJob.NEVER to stringResource(MR.strings.dont_auto_update),
                    ),
                ),
            ),
        )
    }

    @Composable
    private fun getLocaleGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        val context = LocalContext.current
        val needsRestart = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU

        val now = remember { Date() }
        val systemDefault = stringResource(MR.strings.system_default)
        val languages = remember { getLanguages(context) }
        var language by remember {
            val tag = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
            mutableStateOf(tag.takeIf { it in languages }.orEmpty())
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.locale),
            preferenceItems = buildList {
                add(
                    Preference.PreferenceItem.ListPreference(
                        pref = preferences.dateFormatRaw(),
                        title = stringResource(MR.strings.date_format),
                        entries = DateFormats
                            .associateWith { "${it.ifEmpty { systemDefault }} (${it.asDateFormat().format(now)})" }
                            .toImmutableMap(),
                    ),
                )
                add(
                    Preference.PreferenceItem.BasicListPreference(
                        value = language,
                        title = stringResource(MR.strings.language),
                        entries = languages,
                        isBeta = needsRestart,
                        onValueChanged = {
                            language = it
                            setAppLanguage(preferences, it)
                            true
                        },
                    ),
                )
                if (needsRestart) {
                    add(
                        Preference.PreferenceItem.InfoPreference(
                            stringResource(MR.strings.language_requires_app_restart),
                        ),
                    )
                }
            }.toImmutableList(),
        )
    }

    @Composable
    private fun getNavigationGroup(basePreferences: BasePreferences): Preference.PreferenceGroup {
        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.navigation),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.ListPreference(
                    pref = basePreferences.longTapRecentsNavBehaviour(),
                    title = stringResource(MR.strings.recents_long_tap),
                    entries = BasePreferences.LongTapRecents.entries
                        .associateWith { stringResource(it.titleResId) }
                        .toImmutableMap(),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = basePreferences.longTapBrowseNavBehaviour(),
                    title = stringResource(MR.strings.browse_long_tap),
                    entries = BasePreferences.LongTapBrowse.entries
                        .associateWith { stringResource(it.titleResId) }
                        .toImmutableMap(),
                ),
            ),
        )
    }

    private fun setAppLanguage(preferences: PreferencesHelper, tag: String) {
        val locales = if (tag.isEmpty()) {
            preferences.appLanguage().delete()
            LocaleListCompat.getEmptyLocaleList()
        } else {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                preferences.appLanguage().set(tag)
            }
            LocaleListCompat.forLanguageTags(tag)
        }
        AppCompatDelegate.setApplicationLocales(locales)
    }

    private fun getLanguages(context: Context): ImmutableMap<String, String> {
        val languages = buildList {
            val parser = context.resources.getXml(R.xml.locales_config)
            while (parser.next() != XmlResourceParser.END_DOCUMENT) {
                if (parser.eventType != XmlResourceParser.START_TAG || parser.name != "locale") continue
                for (i in 0..<parser.attributeCount) {
                    if (parser.getAttributeName(i) != "name") continue
                    val tag = parser.getAttributeValue(i)
                    val name = LocaleHelper.getLocalizedDisplayName(tag)
                    if (name.isNotEmpty()) add(tag to name)
                }
            }
        }
        val systemDefault = "" to context.systemLangContext.getString(MR.strings.system_default)
        return (listOf(systemDefault) + languages.sortedBy { it.second }).toMap().toImmutableMap()
    }
}

private val DateFormats = listOf("", "MM/dd/yy", "dd/MM/yy", "yyyy-MM-dd", "dd MMM yyyy", "MMM dd, yyyy")
