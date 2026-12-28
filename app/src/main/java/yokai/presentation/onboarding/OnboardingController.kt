package yokai.presentation.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.setting.controllers.SettingsDataController
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import uy.kohesive.injekt.injectLazy
import yokai.domain.base.BasePreferences
import yokai.i18n.MR
import yokai.presentation.settings.ComposableSettings

class OnboardingController :
    BaseComposeController() {

    val basePreferences by injectLazy<BasePreferences>()

    @Composable
    override fun ScreenContent() {
        val hasShownOnboarding by basePreferences.hasShownOnboarding().collectAsState()

        val finishOnboarding: () -> Unit = {
            basePreferences.hasShownOnboarding().set(true)
            router.popCurrentController()
        }

        val restoreSettingKey = stringResource(MR.strings.backup_and_restore)

        BackHandler(
            enabled = !hasShownOnboarding,
            onBack = {
                // Prevent exiting if onboarding hasn't been completed
            },
        )

        OnboardingScreen(
            onComplete = finishOnboarding,
            onRestoreBackup = {
                basePreferences.hasShownOnboarding().set(true)
                ComposableSettings.highlightKey = restoreSettingKey
                router.replaceTopController(SettingsDataController().withFadeTransaction())
            },
        )
    }
}
