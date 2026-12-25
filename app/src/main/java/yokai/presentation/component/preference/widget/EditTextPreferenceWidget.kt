package yokai.presentation.component.preference.widget

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import yokai.i18n.MR
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import android.R as AR
import dev.icerock.moko.resources.compose.stringResource as mokoStringResource

@Composable
fun EditTextPreferenceWidget(
    title: String,
    subtitle: String?,
    icon: ImageVector?,
    value: String,
    onConfirm: suspend (String) -> Boolean,
    onReset: suspend () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var isDialogShown by remember { mutableStateOf(false) }

    TextPreferenceWidget(
        title = title,
        subtitle = subtitle?.format(value),
        icon = icon,
        onPreferenceClick = { isDialogShown = true },
    )

    if (isDialogShown && LocalLegacyPreferenceStyle.current) {
        LegacyEditTextDialog(
            title = title,
            value = value,
            onDismissRequest = { isDialogShown = false },
            onConfirm = { scope.launch { onConfirm(it) } },
            onReset = { scope.launch { onReset() } },
        )
    } else if (isDialogShown) {
        val onDismissRequest = { isDialogShown = false }
        var textFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue(value))
        }
        AlertDialog(
            onDismissRequest = onDismissRequest,
            title = { Text(text = title) },
            text = {
                OutlinedTextField(
                    value = textFieldValue,
                    onValueChange = { textFieldValue = it },
                    trailingIcon = {
                        if (textFieldValue.text.isBlank()) {
                            Icon(imageVector = Icons.Filled.Error, contentDescription = null)
                        } else {
                            IconButton(onClick = { textFieldValue = TextFieldValue("") }) {
                                Icon(imageVector = Icons.Filled.Cancel, contentDescription = null)
                            }
                        }
                    },
                    isError = textFieldValue.text.isBlank(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = true,
            ),
            confirmButton = {
                TextButton(
                    enabled = textFieldValue.text != value && textFieldValue.text.isNotBlank(),
                    onClick = {
                        scope.launch {
                            if (onConfirm(textFieldValue.text)) {
                                onDismissRequest()
                            }
                        }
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
}

@Composable
private fun LegacyEditTextDialog(
    title: String,
    value: String,
    onDismissRequest: () -> Unit,
    onConfirm: (String) -> Unit,
    onReset: () -> Unit,
) {
    var textFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(value, selection = TextRange(value.length)))
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequester) { focusRequester.requestFocus() }

    PreferenceAlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        legacyContentGap = 48.dp,
        content = {
            val accentColor = MaterialTheme.colorScheme.secondary
            BasicTextField(
                value = textFieldValue,
                onValueChange = { textFieldValue = it },
                modifier = Modifier
                    .padding(start = 24.dp, end = 24.dp, bottom = 48.dp)
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                textStyle = TextStyle(fontSize = 18.sp, color = LegacyPreferenceStyle.onSurfaceColor),
                cursorBrush = SolidColor(accentColor),
                decorationBox = { innerTextField ->
                    Column {
                        Box(modifier = Modifier.padding(top = 10.dp, bottom = 5.dp)) { innerTextField() }
                        HorizontalDivider(thickness = 2.dp, color = accentColor)
                    }
                },
            )
        },
        neutralButton = {
            TextButton(
                onClick = {
                    onReset()
                    onDismissRequest()
                },
            ) {
                Text(text = mokoStringResource(MR.strings.reset))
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
                    onConfirm(textFieldValue.text)
                    onDismissRequest()
                },
            ) {
                Text(text = stringResource(AR.string.ok))
            }
        },
    )
}
