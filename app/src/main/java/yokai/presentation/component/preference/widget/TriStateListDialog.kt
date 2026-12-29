package yokai.presentation.component.preference.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.DisabledByDefault
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.util.system.getResourceColor
import yokai.i18n.MR
import yokai.presentation.component.LEGACY_DISABLED_ALPHA
import yokai.presentation.component.LegacyControlColor
import yokai.presentation.component.LegacyDialogRow
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.util.lang.getString
import android.R as AR

private enum class State {
    CHECKED,
    INVERSED,
    UNCHECKED,
}

@Composable
fun <T> TriStateListDialog(
    title: String,
    message: String? = null,
    items: List<T>,
    initialChecked: List<T>,
    initialInversed: List<T>,
    itemLabel: @Composable (T) -> String,
    allItemLabel: String? = null,
    onDismissRequest: () -> Unit,
    onValueChanged: (newIncluded: List<T>, newExcluded: List<T>) -> Unit,
) {
    val selected = remember {
        items
            .map {
                when (it) {
                    in initialChecked -> State.CHECKED
                    in initialInversed -> State.INVERSED
                    else -> State.UNCHECKED
                }
            }
            .toMutableStateList()
    }
    PreferenceAlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        legacyContentGap = 8.dp,
        content = {
            Column {
                if (message != null) {
                    Text(
                        text = message,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                Box {
                    val listState = rememberLazyListState()
                    LazyColumn(state = listState) {
                        if (allItemLabel != null) {
                            item {
                                TriStateRow(
                                    label = allItemLabel,
                                    state = if (State.CHECKED in selected) State.UNCHECKED else State.CHECKED,
                                    onClick = null,
                                )
                            }
                        }
                        itemsIndexed(items = items) { index, item ->
                            val state = selected[index]
                            TriStateRow(
                                label = itemLabel(item),
                                state = state,
                                onClick = {
                                    selected[index] = when (state) {
                                        State.UNCHECKED -> State.CHECKED
                                        State.CHECKED -> State.INVERSED
                                        State.INVERSED -> State.UNCHECKED
                                    }
                                },
                            )
                        }
                    }

                    if (listState.canScrollBackward) HorizontalDivider(modifier = Modifier.align(Alignment.TopCenter))
                    if (listState.canScrollForward) HorizontalDivider(modifier = Modifier.align(Alignment.BottomCenter))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = stringResource(AR.string.cancel))
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val included = items.mapIndexedNotNull { index, category ->
                        if (selected[index] == State.CHECKED) category else null
                    }
                    val excluded = items.mapIndexedNotNull { index, category ->
                        if (selected[index] == State.INVERSED) category else null
                    }
                    onValueChanged(included, excluded)
                },
            ) {
                Text(text = stringResource(AR.string.ok))
            }
        },
    )
}

@Composable
private fun TriStateRow(
    label: String,
    state: State,
    onClick: (() -> Unit)?,
) {
    val legacyStyle = LocalLegacyPreferenceStyle.current
    val icon = @Composable { modifier: Modifier ->
        Icon(
            modifier = modifier,
            imageVector = when (state) {
                State.UNCHECKED -> Icons.Rounded.CheckBoxOutlineBlank
                State.CHECKED -> Icons.Rounded.CheckBox
                State.INVERSED -> Icons.Rounded.DisabledByDefault
            },
            tint = when {
                legacyStyle && onClick == null ->
                    MaterialTheme.colorScheme.onBackground.copy(alpha = LEGACY_DISABLED_ALPHA)

                legacyStyle && state == State.UNCHECKED -> LegacyControlColor

                legacyStyle && state == State.INVERSED ->
                    Color(LocalContext.current.getResourceColor(R.attr.colorSecondaryVariant))

                state == State.UNCHECKED -> LocalContentColor.current

                else -> MaterialTheme.colorScheme.primary
            },
            contentDescription = stringResource(
                when (state) {
                    State.UNCHECKED -> MR.strings.not_selected
                    State.CHECKED -> MR.strings.selected
                    State.INVERSED -> MR.strings.disabled
                },
            ),
        )
    }
    if (legacyStyle) {
        LegacyDialogRow(
            label = label,
            modifier = Modifier.clickable(enabled = onClick != null, onClick = { onClick?.invoke() }),
            enabled = onClick != null,
        ) {
            icon(Modifier)
        }
        return
    }

    Row(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = onClick != null, onClick = { onClick?.invoke() })
            .defaultMinSize(minHeight = 48.dp)
            .fillMaxWidth()
            .alpha(if (onClick != null) 1f else DISABLED_ALPHA),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon(Modifier.padding(end = 20.dp))
        Text(text = label)
    }
}

private const val DISABLED_ALPHA = 0.38f
