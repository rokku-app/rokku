package yokai.presentation.component.preference.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.unit.dp
import eu.kanade.tachiyomi.R
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle

@Composable
private fun LegacyDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colorResource(R.color.divider)),
    )
}

@Composable
fun PreferenceGroupHeader(title: String, showLegacyDivider: Boolean = false) {
    if (LocalLegacyPreferenceStyle.current) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (title.isEmpty()) {
                        Modifier
                            .height(0.dp)
                            .wrapContentHeight(align = Alignment.Top, unbounded = true)
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (showLegacyDivider) LegacyDivider()
            if (title.isEmpty()) return@Box
            LegacyText(
                text = title,
                style = LegacyPreferenceStyle.header,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 8.dp),
            )
        }
        return
    }

    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp, top = 14.dp),
    ) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.padding(horizontal = PrefsHorizontalPadding),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
