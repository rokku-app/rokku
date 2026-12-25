package yokai.presentation.component.preference.widget

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import yokai.presentation.component.LegacyControlColor
import yokai.presentation.component.LegacyDialogRow
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import android.R as AR

@Composable
fun <T> ListPreferenceWidget(
    value: T,
    title: String,
    subtitle: String?,
    icon: ImageVector?,
    entries: Map<out T, String>,
    onValueChange: (T) -> Unit,
) {
    var isDialogShown by remember { mutableStateOf(false) }

    TextPreferenceWidget(
        title = title,
        subtitle = subtitle,
        icon = icon,
        onPreferenceClick = { isDialogShown = true },
    )

    if (isDialogShown) {
        SingleChoiceDialog(
            title = title,
            value = value,
            entries = entries,
            onValueChange = onValueChange,
            onDismissRequest = { isDialogShown = false },
        )
    }
}

@Composable
fun <T> SingleChoiceDialog(
    title: String,
    value: T,
    entries: Map<out T, String>,
    onValueChange: (T) -> Unit,
    onDismissRequest: () -> Unit,
) {
    PreferenceAlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        content = {
            Box {
                val legacyStyle = LocalLegacyPreferenceStyle.current
                val state = rememberLazyListState(
                    initialFirstVisibleItemIndex = if (legacyStyle) {
                        entries.keys.indexOf(value).coerceAtLeast(0)
                    } else {
                        0
                    },
                )
                LazyColumn(state = state) {
                    entries.forEach { current ->
                        val isSelected = value == current.key
                        item {
                            DialogRow(
                                label = current.value,
                                isSelected = isSelected,
                                onSelected = {
                                    onValueChange(current.key)
                                    onDismissRequest()
                                },
                            )
                        }
                    }
                }
                if (state.canScrollBackward) HorizontalDivider(modifier = Modifier.align(Alignment.TopCenter))
                if (state.canScrollForward) HorizontalDivider(modifier = Modifier.align(Alignment.BottomCenter))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(AR.string.cancel))
            }
        },
    )
}

@Composable
private fun DialogRow(
    label: String,
    isSelected: Boolean,
    onSelected: () -> Unit,
) {
    if (LocalLegacyPreferenceStyle.current) {
        LegacyDialogRow(
            label = label,
            modifier = Modifier.selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = onSelected,
            ),
        ) {
            RadioButton(
                selected = isSelected,
                onClick = null,
                colors = RadioButtonDefaults.colors(unselectedColor = LegacyControlColor),
            )
        }
        return
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .selectable(
                selected = isSelected,
                onClick = { if (!isSelected) onSelected() },
            )
            .fillMaxWidth()
            .minimumInteractiveComponentSize(),
    ) {
        RadioButton(
            selected = isSelected,
            onClick = null,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.merge(),
            modifier = Modifier.padding(start = 24.dp),
        )
    }
}
