package yokai.domain.base

import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.preference.Preference
import eu.kanade.tachiyomi.core.preference.PreferenceStore
import eu.kanade.tachiyomi.core.preference.getEnum
import eu.kanade.tachiyomi.util.system.GLUtil
import yokai.i18n.MR

class BasePreferences(private val preferenceStore: PreferenceStore) {
    fun extensionInstaller() = preferenceStore.getEnum("extension_installer", ExtensionInstaller.PACKAGEINSTALLER)

    enum class ExtensionInstaller(val titleResId: StringResource, val requiresSystemPermission: Boolean) {
        PACKAGEINSTALLER(MR.strings.ext_installer_packageinstaller, true),
        SHIZUKU(MR.strings.ext_installer_shizuku, false),
        PRIVATE(MR.strings.ext_installer_private, false),
        LEGACY(MR.strings.ext_installer_legacy, true), // Technically useless, but just in case it being missing crashes the app
        ;

        companion object {
            fun migrate(oldValue: Int) =
                when (oldValue) {
                    1 -> BasePreferences.ExtensionInstaller.SHIZUKU
                    2 -> BasePreferences.ExtensionInstaller.PRIVATE
                    else -> BasePreferences.ExtensionInstaller.PACKAGEINSTALLER
                }
        }
    }

    fun hasShownOnboarding() = preferenceStore.getBoolean(Preference.appStateKey("onboarding_complete"), false)

    fun crashReport() = preferenceStore.getBoolean("pref_crash_report", true)

    fun longTapBrowseNavBehaviour() = preferenceStore.getEnum("pref_browser_long_tap", LongTapBrowse.DEFAULT)

    enum class LongTapBrowse(val titleResId: StringResource) {
        DEFAULT(MR.strings.browse_long_tap_default),
        SEARCH(MR.strings.browse_long_tap_search),
    }

    fun longTapRecentsNavBehaviour() = preferenceStore.getEnum("pref_recents_long_tap", LongTapRecents.DEFAULT)

    enum class LongTapRecents(val titleResId: StringResource) {
        DEFAULT(MR.strings.recents_long_tap_default),
        LAST_READ(MR.strings.recents_long_tap_last_read),
    }

    fun hardwareBitmapThreshold() = preferenceStore.getInt("pref_hardware_bitmap_threshold", GLUtil.SAFE_TEXTURE_LIMIT)

    fun alwaysDecodeLongStripWithSSIV() = preferenceStore.getBoolean("pref_always_decode_long_strip_with_ssiv", false)

    fun highQualityRenderer() = preferenceStore.getBoolean("pref_high_quality_renderer_key", false)

    fun composeLibrary() = preferenceStore.getBoolean("pref_use_compose_library", false)

    fun appIcon() = preferenceStore.getEnum("pref_app_icon", AppIcons.DEFAULT)

    fun appIconFollowsTheme() = preferenceStore.getBoolean("pref_app_icon_follows_theme", false)

    enum class AppIcons(val nameRes: StringResource, val id: String, val icon: Int) {
        DEFAULT(MR.strings.app_icon_default, "${BuildConfig.APPLICATION_ID}.MainActivityDefault", R.mipmap.ic_launcher_round),
        PINK(MR.strings.app_icon_pink, "${BuildConfig.APPLICATION_ID}.MainActivityPink", R.mipmap.ic_launcher_round_pink),
        RED(MR.strings.app_icon_red, "${BuildConfig.APPLICATION_ID}.MainActivityRed", R.mipmap.ic_launcher_round_red),
        ORANGE(MR.strings.app_icon_orange, "${BuildConfig.APPLICATION_ID}.MainActivityOrange", R.mipmap.ic_launcher_round_orange),
        GOLD(MR.strings.app_icon_gold, "${BuildConfig.APPLICATION_ID}.MainActivityGold", R.mipmap.ic_launcher_round_gold),
        TEAL(MR.strings.app_icon_teal, "${BuildConfig.APPLICATION_ID}.MainActivityTeal", R.mipmap.ic_launcher_round_teal),
        PURPLE(MR.strings.app_icon_purple, "${BuildConfig.APPLICATION_ID}.MainActivityPurple", R.mipmap.ic_launcher_round_purple),
        LILAC(MR.strings.app_icon_lilac, "${BuildConfig.APPLICATION_ID}.MainActivityLilac", R.mipmap.ic_launcher_round_lilac),
        WHITE(MR.strings.app_icon_white, "${BuildConfig.APPLICATION_ID}.MainActivityWhite", R.mipmap.ic_launcher_round_white),
        CLASSIC(MR.strings.app_icon_classic, "${BuildConfig.APPLICATION_ID}.MainActivityClassic", R.mipmap.ic_launcher_round_classic),
    }
}
