package yokai.presentation.settings.screen.debug

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.webkit.WebViewCompat
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.setting.controllers.debug.BackupSchemaController
import eu.kanade.tachiyomi.ui.setting.controllers.debug.WorkerInfoController
import eu.kanade.tachiyomi.util.compose.LocalRouter
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import eu.kanade.tachiyomi.util.system.DeviceUtil
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.component.preference.Preference
import yokai.presentation.settings.ComposableSettings
import yokai.presentation.settings.screen.about.getFormattedBuildTime

object DebugInfoScreen : ComposableSettings() {

    private fun readResolve() = DebugInfoScreen

    override val useLegacyStyle = true

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = MR.strings.pref_debug_info

    @Composable
    override fun getPreferences(): List<Preference> {
        val router = LocalRouter.currentOrThrow
        return listOf(
            Preference.PreferenceItem.TextPreference(
                title = WorkerInfoScreen.TITLE,
                onClick = { router.pushController(WorkerInfoController().withFadeTransaction()) },
            ),
            Preference.PreferenceItem.TextPreference(
                title = BackupSchemaScreen.TITLE,
                onClick = { router.pushController(BackupSchemaController().withFadeTransaction()) },
            ),
            getAppInfoGroup(),
            getDeviceInfoGroup(),
        )
    }

    @Composable
    private fun getAppInfoGroup(): Preference.PreferenceGroup {
        val preferences: PreferencesHelper by injectLazy()
        val context = LocalContext.current
        return Preference.PreferenceGroup(
            title = "App Info",
            preferenceItems = persistentListOf(
                Preference.PreferenceItem.TextPreference(
                    title = "Version",
                    subtitle = if (BuildConfig.DEBUG || BuildConfig.BETA) {
                        "r" + BuildConfig.COMMIT_COUNT
                    } else {
                        BuildConfig.VERSION_NAME
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = "Build Time",
                    subtitle = remember { getFormattedBuildTime(preferences.dateFormat()) },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = "WebView version",
                    subtitle = remember { getWebViewVersion(context) },
                ),
            ),
        )
    }

    private fun getDeviceInfoGroup() = Preference.PreferenceGroup(
        title = "Device info",
        preferenceItems = buildList {
            add(
                Preference.PreferenceItem.TextPreference(
                    title = "Model",
                    subtitle = "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
                ),
            )
            if (DeviceUtil.oneUiVersion != null) {
                add(
                    Preference.PreferenceItem.TextPreference(
                        title = "OneUI version",
                        subtitle = "${DeviceUtil.oneUiVersion}",
                    ),
                )
            } else if (DeviceUtil.miuiMajorVersion != null) {
                add(
                    Preference.PreferenceItem.TextPreference(
                        title = "MIUI version",
                        subtitle = "${DeviceUtil.miuiMajorVersion}",
                    ),
                )
            }
            val androidVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Build.VERSION.RELEASE_OR_PREVIEW_DISPLAY
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Build.VERSION.RELEASE_OR_CODENAME
            } else {
                Build.VERSION.RELEASE
            }
            add(
                Preference.PreferenceItem.TextPreference(
                    title = "Android version",
                    subtitle = "$androidVersion (${Build.DISPLAY})",
                ),
            )
        }.toImmutableList(),
    )

    private fun getWebViewVersion(context: Context): String {
        val webView = WebViewCompat.getCurrentWebViewPackage(context) ?: return "how did you get here?"
        val label = webView.applicationInfo!!.loadLabel(context.packageManager)
        return "$label ${webView.versionName}"
    }
}
