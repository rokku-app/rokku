package yokai.presentation.component.preference.widget

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import yokai.presentation.component.LEGACY_DISABLED_ALPHA
import yokai.presentation.component.LabeledCheckbox
import yokai.presentation.component.LegacyControlColor
import yokai.presentation.component.LegacyDialogRow
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.component.preference.Preference
import android.R as AR

@Composable
fun MultiSelectListPreferenceWidget(
    preference: Preference.PreferenceItem.MultiSelectListPreference,
    values: Set<String>,
    onValuesChange: (Set<String>) -> Unit,
) {
    var isDialogShown by remember { mutableStateOf(false) }

    TextPreferenceWidget(
        title = preference.title,
        subtitle = preference.subtitleProvider(values, preference.entries),
        icon = preference.icon,
        onPreferenceClick = { isDialogShown = true },
    )

    if (isDialogShown) {
        MultiChoiceDialog(
            title = preference.title,
            values = values,
            entries = preference.entries,
            alwaysSelectedEntry = preference.alwaysSelectedEntry,
            onValuesChange = onValuesChange,
            onDismissRequest = { isDialogShown = false },
        )
    }
}

@Composable
fun <T> MultiChoiceDialog(
    title: String,
    values: Set<T>,
    entries: Map<T, String>,
    onValuesChange: (Set<T>) -> Unit,
    onDismissRequest: () -> Unit,
    alwaysSelectedEntry: String? = null,
    lockedEntries: Set<T> = emptySet(),
) {
    val selected = remember {
        entries.keys
            .filter { it in values }
            .toMutableStateList()
    }
    PreferenceAlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        content = {
            LazyColumn {
                entries.forEach { current ->
                    item {
                        val isSelected = selected.contains(current.key)
                        DialogCheckbox(
                            label = current.value,
                            checked = isSelected,
                            onCheckedChange = {
                                if (it) {
                                    selected.add(current.key)
                                } else {
                                    selected.remove(current.key)
                                }
                            },
                            enabled = current.key !in lockedEntries,
                            locked = current.key in lockedEntries,
                        )
                    }
                }
                if (alwaysSelectedEntry != null) {
                    item {
                        DialogCheckbox(
                            label = alwaysSelectedEntry,
                            checked = true,
                            onCheckedChange = {},
                            enabled = false,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onValuesChange(selected.toSet())
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(AR.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(AR.string.cancel))
            }
        },
    )
}

@Composable
private fun DialogCheckbox(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    locked: Boolean = false,
) {
    if (!LocalLegacyPreferenceStyle.current) {
        LabeledCheckbox(label = label, checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
        return
    }

    LegacyDialogRow(
        label = label,
        modifier = Modifier.toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Checkbox,
            onValueChange = onCheckedChange,
        ),
        enabled = enabled || locked,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            // The View checkbox draws an 18dp box, Compose draws 20dp.
            modifier = Modifier.scale(0.9f),
            enabled = enabled,
            colors = CheckboxDefaults.colors(
                uncheckedColor = LegacyControlColor,
                disabledCheckedColor = LegacyControlColor.copy(
                    alpha = LEGACY_DISABLED_ALPHA * if (locked) LegacyControlColor.alpha else 1f,
                ),
            ),
        )
    }
}
