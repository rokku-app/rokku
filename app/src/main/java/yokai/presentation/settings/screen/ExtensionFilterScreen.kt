package yokai.presentation.settings.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.util.system.LocaleHelper
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.component.preference.Preference
import yokai.presentation.component.preference.widget.BasePreferenceWidget
import yokai.presentation.component.preference.widget.PreferenceSwitch
import yokai.presentation.settings.ComposableSettings

object ExtensionFilterScreen : ComposableSettings() {

    private fun readResolve() = ExtensionFilterScreen

    override val useLegacyStyle = true

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes(): StringResource = MR.strings.extensions

    @Composable
    override fun getPreferences(): List<Preference> {
        val preferences: PreferencesHelper by injectLazy()
        val extensionManager: ExtensionManager by injectLazy()
        val context = LocalContext.current
        val enabledLanguagesPref = remember { preferences.enabledLanguages() }
        val enabledLanguages by enabledLanguagesPref.collectAsState()

        // Languages keep their place while being toggled, the enabled ones only go first on the next visit.
        val languages = remember {
            val initiallyEnabled = enabledLanguagesPref.get()
            extensionManager.availableExtensionsFlow.value
                .map { it.lang }
                .distinct()
                .map { it to LocaleHelper.getSourceDisplayName(it, context) }
                .sortedWith(compareBy({ it.first !in initiallyEnabled }, { it.second }))
        }

        return languages.map { (language, name) ->
            Preference.PreferenceItem.CustomPreference(title = name) {
                val enabled = language in enabledLanguages
                BasePreferenceWidget(
                    modifier = Modifier.semantics {
                        role = Role.Switch
                        toggleableState = ToggleableState(enabled)
                    },
                    title = name,
                    icon = {},
                    onClick = {
                        val current = enabledLanguagesPref.get()
                        enabledLanguagesPref.set(if (enabled) current - language else current + language)
                    },
                    widget = { PreferenceSwitch(checked = enabled) },
                )
            }
        }
    }
}
