package yokai.presentation.browse.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import yokai.i18n.MR
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText

/** @param onClick opens the source, null when it can't be opened from here */
@Composable
fun GlobalSearchResultItem(
    title: String,
    subtitle: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp),
            ) {
                LegacyText(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = LegacyPreferenceStyle.onSurfaceColor,
                )
                if (subtitle != null) {
                    LegacyText(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = LegacyPreferenceStyle.secondaryTextColor,
                        maxLines = 1,
                    )
                }
            }
            if (onClick != null) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward_24dp),
                    contentDescription = stringResource(MR.strings.more),
                    modifier = Modifier.padding(16.dp),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        content()
    }
}

@Composable
fun GlobalSearchLoadingResultItem() {
    Box(
        modifier = Modifier
            .padding(top = 6.dp, bottom = 8.dp)
            .fillMaxWidth()
            .height(198.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = MaterialTheme.colorScheme.secondary,
            strokeWidth = 3.dp,
        )
    }
}

@Composable
fun GlobalSearchEmptyResultItem() {
    LegacyText(
        text = stringResource(MR.strings.no_results_found),
        modifier = Modifier.padding(start = 16.dp, bottom = 16.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** Shown below the results while some sources are still loading and hidden for having none yet. */
@Composable
fun GlobalSearchLoadingFooter() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LoadingIndicator(modifier = Modifier.size(20.dp))
        LegacyText(
            text = stringResource(MR.strings.loading),
            style = LegacyPreferenceStyle.summary,
            color = LegacyPreferenceStyle.secondaryTextColor,
        )
    }
}
