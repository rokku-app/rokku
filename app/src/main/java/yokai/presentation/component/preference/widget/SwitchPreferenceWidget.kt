package yokai.presentation.component.preference.widget

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.getResourceColor
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle

@Composable
fun SwitchPreferenceWidget(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    checked: Boolean = false,
    onCheckedChanged: (Boolean) -> Unit,
) {
    TextPreferenceWidget(
        modifier = modifier,
        title = title,
        subtitle = subtitle,
        icon = icon,
        widget = {
            PreferenceSwitch(checked = checked)
        },
        onPreferenceClick = { onCheckedChanged(!checked) },
    )
}

@Composable
internal fun PreferenceSwitch(checked: Boolean) {
    Switch(
        checked = checked,
        onCheckedChange = null,
        colors = if (LocalLegacyPreferenceStyle.current) {
            val context = LocalContext.current
            SwitchDefaults.colors(
                uncheckedTrackColor = Color(context.getResourceColor(R.attr.colorSurfaceContainerHighest)),
            )
        } else {
            SwitchDefaults.colors()
        },
        modifier = Modifier.padding(start = TrailingWidgetBuffer),
    )
}
