package eu.kanade.tachiyomi.ui.extension

import eu.kanade.tachiyomi.ui.setting.SettingsComposeController
import yokai.presentation.settings.ComposableSettings
import yokai.presentation.settings.screen.ExtensionFilterScreen

class ExtensionFilterController : SettingsComposeController() {
    override fun getComposableSettings(): ComposableSettings = ExtensionFilterScreen
}
