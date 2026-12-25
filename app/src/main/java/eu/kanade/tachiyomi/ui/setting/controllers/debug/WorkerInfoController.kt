package eu.kanade.tachiyomi.ui.setting.controllers.debug

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.transitions.CrossfadeTransition
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import yokai.presentation.settings.screen.debug.WorkerInfoScreen

class WorkerInfoController : BaseComposeController() {

    @Composable
    override fun ScreenContent() {
        Navigator(
            screen = WorkerInfoScreen(),
            content = {
                CrossfadeTransition(navigator = it)
            },
        )
    }
}
