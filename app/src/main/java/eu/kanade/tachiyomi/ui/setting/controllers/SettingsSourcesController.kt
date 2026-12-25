package eu.kanade.tachiyomi.ui.setting.controllers

import androidx.compose.runtime.Composable
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.transitions.CrossfadeTransition
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import yokai.presentation.settings.screen.SettingsSourcesScreen

class SettingsSourcesController : BaseComposeController() {

    @Composable
    override fun ScreenContent() {
        Navigator(
            screen = SettingsSourcesScreen(),
            content = {
                CrossfadeTransition(navigator = it)
            },
        )
    }
}
