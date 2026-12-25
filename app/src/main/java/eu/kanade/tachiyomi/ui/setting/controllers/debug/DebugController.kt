package eu.kanade.tachiyomi.ui.setting.controllers.debug

import eu.kanade.tachiyomi.ui.setting.SettingsComposeController
import yokai.presentation.settings.ComposableSettings
import yokai.presentation.settings.screen.debug.DebugInfoScreen

class DebugController : SettingsComposeController() {
    override fun getComposableSettings(): ComposableSettings = DebugInfoScreen
}
