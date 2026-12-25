package yokai.presentation.browse.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.source.globalsearch.SourceFilter
import yokai.i18n.MR
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText

@Composable
fun GlobalSearchFilters(
    hideSourceFilter: Boolean,
    sourceFilter: SourceFilter,
    onChangeSearchFilter: (SourceFilter) -> Unit,
    onlyShowHasResults: Boolean,
    onToggleResults: () -> Unit,
) {
    Row(
        modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!hideSourceFilter) {
            val pinnedOnly = sourceFilter == SourceFilter.PinnedOnly
            FilterButton(
                text = stringResource(MR.strings.pinned_only),
                icon = painterResource(if (pinnedOnly) R.drawable.ic_pin_24dp else R.drawable.ic_pin_outline_24dp),
                selected = pinnedOnly,
                onClick = { onChangeSearchFilter(if (pinnedOnly) SourceFilter.All else SourceFilter.PinnedOnly) },
            )
        }
        FilterButton(
            text = stringResource(MR.strings.has_results),
            icon = painterResource(R.drawable.ic_search_check_24dp),
            selected = onlyShowHasResults,
            onClick = onToggleResults,
        )
    }
}

@Composable
private fun FilterButton(text: String, icon: Painter, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
            .padding(vertical = 4.dp)
            .height(32.dp)
            .clip(CircleShape)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .border(BorderStroke(1.dp, colors.outline), CircleShape)
            .defaultMinSize(minWidth = 48.dp)
            .padding(start = 12.dp, end = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painter = icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.secondary)
        LegacyText(text = text, style = LegacyPreferenceStyle.header, color = colors.onBackground, maxLines = 1)
    }
}
