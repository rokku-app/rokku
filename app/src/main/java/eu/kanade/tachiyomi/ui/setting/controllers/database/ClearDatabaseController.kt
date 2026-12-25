package eu.kanade.tachiyomi.ui.setting.controllers.database

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.transitions.CrossfadeTransition
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import yokai.presentation.settings.screen.advanced.ClearDatabaseScreen

class ClearDatabaseController : BaseComposeController() {

    @Composable
    override fun ScreenContent() {
        Navigator(
            screen = ClearDatabaseScreen(),
            content = {
                CrossfadeTransition(navigator = it)
            },
        )
    }
}
