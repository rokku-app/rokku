package yokai.presentation.settings.screen

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.system.SideNavMode
import eu.kanade.tachiyomi.util.system.appDelegateNightMode
import eu.kanade.tachiyomi.util.system.coverThemeOptions
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.getPrefTheme
import eu.kanade.tachiyomi.util.system.isInNightMode
import eu.kanade.tachiyomi.util.system.labelRes
import eu.kanade.tachiyomi.util.system.matchingAppIcon
import eu.kanade.tachiyomi.util.system.setAppIcon
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableMap
import uy.kohesive.injekt.injectLazy
import yokai.domain.base.BasePreferences
import yokai.i18n.MR
import yokai.presentation.component.preference.Preference
import yokai.presentation.component.preference.widget.SwitchPreferenceWidget
import yokai.presentation.component.preference.widget.ThemePreferenceWidget
import yokai.presentation.settings.AppIconDialog
import yokai.presentation.settings.ComposableSettings
import kotlin.math.max

object SettingsAppearanceScreen : ComposableSettings() {

    private fun readResolve() = SettingsAppearanceScreen

    override val useLegacyStyle = true

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = MR.strings.appearance

    @Composable
    override fun getPreferences(): List<Preference> {
        val preferences: PreferencesHelper by injectLazy()
        val basePreferences: BasePreferences by injectLazy()

        return listOf(
            getAppThemeGroup(preferences, basePreferences),
            Preference.PreferenceGroup(
                title = "",
                preferenceItems = persistentListOf(
                    Preference.PreferenceItem.SwitchPreference(
                        pref = preferences.useLargeToolbar(),
                        title = stringResource(MR.strings.expanded_toolbar),
                        subtitle = stringResource(MR.strings.show_larger_toolbar),
                    ),
                ),
            ),
            getDetailsPageGroup(preferences),
            getNavigationGroup(preferences),
        )
    }

    @Composable
    private fun getAppThemeGroup(
        preferences: PreferencesHelper,
        basePreferences: BasePreferences,
    ): Preference.PreferenceGroup {
        val context = LocalContext.current
        val nightModePref = remember { preferences.nightMode() }
        val nightMode by nightModePref.collectAsState()
        val appIcon by remember { basePreferences.appIcon() }.collectAsState()

        var showAppIconDialog by remember { mutableStateOf(false) }
        if (showAppIconDialog) {
            AppIconDialog(
                selected = appIcon,
                followsTheme = basePreferences.appIconFollowsTheme().get(),
                themeIcon = context.getPrefTheme(preferences).matchingAppIcon(),
                onApply = { icon, follows ->
                    basePreferences.appIconFollowsTheme().set(follows)
                    if (icon != appIcon) context.setAppIcon(basePreferences, icon)
                    showAppIconDialog = false
                },
                onDismiss = { showAppIconDialog = false },
            )
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.app_theme),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.app_theme),
                ) {
                    ThemePreferenceWidget(
                        preferences = preferences,
                        onRecreate = context::recreateActivity,
                    )
                },
                Preference.PreferenceItem.CustomPreference(
                    title = stringResource(MR.strings.follow_system_theme),
                ) { item ->
                    SwitchPreferenceWidget(
                        title = item.title,
                        checked = nightMode == AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
                        onCheckedChanged = { followSystem ->
                            if (followSystem) {
                                nightModePref.set(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
                                context.recreateActivity()
                            } else {
                                nightModePref.set(context.appDelegateNightMode())
                            }
                        },
                    )
                },
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.themeDarkAmoled(),
                    title = stringResource(MR.strings.pure_black_dark_mode),
                    enabled = nightMode != AppCompatDelegate.MODE_NIGHT_NO,
                    onValueChanged = {
                        if (context.isInNightMode()) context.recreateActivity()
                        true
                    },
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.tintedControls(),
                    title = stringResource(MR.strings.tinted_controls),
                    onValueChanged = {
                        context.recreateActivity()
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.app_icon),
                    subtitle = stringResource(appIcon.nameRes),
                    isBeta = true,
                    onClick = { showAppIconDialog = true },
                ),
            ),
        )
    }

    @Composable
    private fun getDetailsPageGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        val themeMangaDetailsPref = remember { preferences.themeMangaDetails() }
        val themeMangaDetails by themeMangaDetailsPref.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.details_page),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = themeMangaDetailsPref,
                    title = stringResource(MR.strings.theme_buttons_based_on_cover),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.themeMangaDetailsBackground(),
                    title = stringResource(MR.strings.theme_background_based_on_cover),
                    enabled = themeMangaDetails,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.groupedChapterCards(),
                    title = stringResource(MR.strings.grouped_chapter_cards),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.coverThemeStyle(),
                    title = stringResource(MR.strings.cover_theme_style),
                    enabled = themeMangaDetails,
                    entries = coverThemeOptions.indices
                        .associateWith { stringResource(coverThemeOptions[it].labelRes()) }
                        .toImmutableMap(),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.renderDescriptionImages(),
                    title = stringResource(MR.strings.render_description_images),
                    subtitle = stringResource(MR.strings.render_description_images_summary),
                ),
            ),
        )
    }

    @Composable
    private fun getNavigationGroup(preferences: PreferencesHelper): Preference.PreferenceGroup {
        val context = LocalContext.current
        val displayMetrics = context.resources.displayMetrics
        val canUseSideNav = max(displayMetrics.widthPixels, displayMetrics.heightPixels) >= 720.dpToPx

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.navigation),
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.SwitchPreference(
                    pref = preferences.hideBottomNavOnScroll(),
                    title = stringResource(MR.strings.hide_bottom_nav),
                    subtitle = stringResource(MR.strings.hides_on_scroll),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.sideNavIconAlignment(),
                    title = stringResource(MR.strings.side_nav_icon_alignment),
                    enabled = canUseSideNav,
                    entries = persistentMapOf(
                        0 to stringResource(MR.strings.top),
                        1 to stringResource(MR.strings.center),
                        2 to stringResource(MR.strings.bottom),
                    ),
                ),
                Preference.PreferenceItem.ListPreference(
                    pref = preferences.sideNavMode(),
                    title = stringResource(MR.strings.use_side_navigation),
                    entries = SideNavMode.entries
                        .associate { it.prefValue to stringResource(it.stringRes) }
                        .toImmutableMap(),
                    onValueChanged = {
                        context.recreateActivity()
                        true
                    },
                ),
                Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.by_default_side_nav_info)),
            ),
        )
    }
}

private fun Context.recreateActivity() {
    (this as? MainActivity)?.recreateFully() ?: (this as? Activity)?.recreate()
}
