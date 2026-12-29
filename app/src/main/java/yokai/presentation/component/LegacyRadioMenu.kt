package yokai.presentation.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText

/** Single choice menu of the View toolbar, opened over the button that anchors it. */
@Composable
fun <T> LegacyRadioMenu(
    expanded: Boolean,
    entries: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismissRequest: () -> Unit,
    offsetX: Dp = 0.dp,
) {
    LegacyDropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, offsetX = offsetX) {
        entries.forEach { (value, title) ->
            RadioMenuItem(
                title = title,
                selected = value == selected,
                onClick = {
                    onSelect(value)
                    onDismissRequest()
                },
            )
        }
    }
}

/** Overflow menu of the View toolbar, opened over the button that anchors it. */
@Composable
fun LegacyActionMenu(
    expanded: Boolean,
    actions: List<Pair<String, () -> Unit>>,
    onDismissRequest: () -> Unit,
) {
    LegacyDropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, offsetX = (-4).dp) {
        actions.forEach { (title, onClick) ->
            Box(
                modifier = Modifier
                    .widthIn(min = 196.dp)
                    .heightIn(min = 48.dp)
                    .clickable(role = Role.Button) {
                        onDismissRequest()
                        onClick()
                    }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                LegacyText(
                    text = title,
                    color = MaterialTheme.colorScheme.onBackground,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@Composable
private fun LegacyDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    offsetX: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        offset = DpOffset(x = offsetX, y = (-48).dp),
        shape = RoundedCornerShape(4.dp),
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        shadowElevation = 3.dp,
        content = content,
    )
}

@Composable
private fun RadioMenuItem(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(start = 16.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegacyText(
            text = title,
            modifier = Modifier
                .weight(1f)
                .padding(end = 1.dp),
            color = MaterialTheme.colorScheme.onBackground,
            style = MaterialTheme.typography.bodyLarge,
        )
        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            RadioButton(
                selected = selected,
                onClick = null,
                colors = RadioButtonDefaults.colors(
                    selectedColor = MaterialTheme.colorScheme.secondary,
                    unselectedColor = LegacyPreferenceStyle.secondaryTextColor,
                ),
            )
        }
    }
}
