package eu.kanade.tachiyomi.ui.setting.controllers.debug

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.transitions.CrossfadeTransition
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import yokai.presentation.settings.screen.debug.BackupSchemaScreen

class BackupSchemaController : BaseComposeController() {

    @Composable
    override fun ScreenContent() {
        Navigator(
            screen = BackupSchemaScreen(),
            content = {
                CrossfadeTransition(navigator = it)
            },
        )
    }
}
