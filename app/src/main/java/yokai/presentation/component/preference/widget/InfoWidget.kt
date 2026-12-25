package yokai.presentation.component.preference.widget

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.theme.Size
import yokai.util.secondaryItemAlpha

@Composable
internal fun InfoWidget(text: String) {
    if (LocalLegacyPreferenceStyle.current) {
        TextPreferenceWidget(
            subtitle = text,
            icon = Icons.Outlined.Info,
            iconTint = LegacyPreferenceStyle.secondaryTextColor,
        )
        return
    }

    Column(
        modifier = Modifier
            .padding(
                horizontal = PrefsHorizontalPadding,
                vertical = Size.medium,
            )
            .secondaryItemAlpha(),
        verticalArrangement = Arrangement.spacedBy(Size.medium),
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = null,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
