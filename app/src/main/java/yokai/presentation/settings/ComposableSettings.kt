package yokai.presentation.settings

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.component.preference.Preference
import yokai.util.Screen

abstract class ComposableSettings : Screen() {

    @Composable
    @ReadOnlyComposable
    abstract fun getTitleRes(): StringResource

    @Composable
    abstract fun getPreferences(): List<Preference>

    /** Keeps the look of the View based screen this one replaced. */
    protected open val useLegacyStyle: Boolean = false

    @Composable
    open fun RowScope.AppBarAction() {}

    @Composable
    override fun Content() {
        CompositionLocalProvider(LocalLegacyPreferenceStyle provides useLegacyStyle) {
            SettingsScaffold(
                title = stringResource(getTitleRes()),
                itemsProvider = { getPreferences() },
                appBarActions = { AppBarAction() },
            )
        }
    }

    companion object {
        // HACK: for the background blipping thingy.
        // The title of the target PreferenceItem
        // Set before showing the destination screen and reset after
        // See BasePreferenceWidget.highlightBackground
        var highlightKey: String? = null

        // The title of the group it is in, since two groups can have items with the same title
        var highlightGroup: String? = null
    }
}
