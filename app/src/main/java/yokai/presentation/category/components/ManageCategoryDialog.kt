package yokai.presentation.category.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Category
import yokai.i18n.MR
import yokai.presentation.component.IncognitoTextInput
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import android.R as AR
import com.google.android.material.R as MaterialR
import dev.icerock.moko.resources.compose.stringResource as mokoStringResource

/**
 * @param category the category to edit, or null to create one
 * @param onEditCategories only shown when editing
 */
@Composable
fun ManageCategoryDialog(
    category: Category?,
    onDismissRequest: () -> Unit,
    onSaved: () -> Unit,
    onEditCategories: () -> Unit = {},
) {
    val context = LocalContext.current
    val editor = remember(category) { CategoryEditor(category) }
    val name = category?.name.orEmpty()
    var textFieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(name, selection = TextRange(name.length)))
    }
    var error by remember { mutableStateOf<StringResource?>(null) }
    var downloadNew by remember { mutableStateOf(editor.downloadNew) }
    var includeInUpdate by remember { mutableStateOf(editor.includeInUpdate) }
    val buttonColor = MaterialTheme.colorScheme.primary

    CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
        PreferenceAlertDialog(
            onDismissRequest = onDismissRequest,
            title = mokoStringResource(if (category == null) MR.strings.new_category else MR.strings.manage_category),
            legacyContentGap = 0.dp,
            confirmButton = {
                TextButton(
                    onClick = {
                        error = editor.save(textFieldValue.text, downloadNew, includeInUpdate)
                        if (error == null) {
                            onSaved()
                            onDismissRequest()
                        }
                    },
                ) {
                    Text(text = mokoStringResource(MR.strings.save))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissRequest) {
                    Text(text = stringResource(AR.string.cancel))
                }
            },
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp),
            ) {
                if (editor.canRename) {
                    NameField(
                        value = textFieldValue,
                        onValueChange = {
                            if (it.text != textFieldValue.text) error = null
                            textFieldValue = it
                        },
                        hint = category?.name ?: mokoStringResource(MR.strings.category),
                        error = error,
                        requestFocus = category == null,
                    )
                }
                // The legacy colors come from the context, and the one of the dialog ignores the theme of the app.
                CompositionLocalProvider(LocalContext provides context) {
                    downloadNew?.let {
                        CategoryCheckbox(
                            text = mokoStringResource(MR.strings.download_new_chapters),
                            state = it,
                            onClick = { downloadNew = it.next() },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                    includeInUpdate?.let {
                        CategoryCheckbox(
                            text = mokoStringResource(MR.strings.include_in_global_update),
                            state = it,
                            onClick = { includeInUpdate = it.next() },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
                if (category != null) {
                    TextButton(
                        onClick = {
                            onDismissRequest()
                            onEditCategories()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(contentColor = buttonColor),
                    ) {
                        Text(text = mokoStringResource(MR.strings.edit_categories))
                    }
                }
            }
        }
    }
}

@Composable
private fun NameField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    hint: String,
    error: StringResource?,
    requestFocus: Boolean,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(requestFocus) { if (requestFocus) focusRequester.requestFocus() }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    // The room for the error stays once it was shown, so that the dialog doesn't jump while typing.
    var hasShownError by remember { mutableStateOf(false) }
    LaunchedEffect(error) { if (error != null) hasShownError = true }

    IncognitoTextInput {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .focusRequester(focusRequester),
            placeholder = { Text(text = hint, color = colorResource(R.color.text_color_hint)) },
            trailingIcon = if (error == null && (value.text.isEmpty() || !isFocused)) {
                null
            } else {
                {
                    if (error != null) {
                        Icon(painter = painterResource(MaterialR.drawable.mtrl_ic_error), contentDescription = null)
                    } else {
                        IconButton(onClick = { onValueChange(TextFieldValue("")) }) {
                            Icon(
                                painter = painterResource(MaterialR.drawable.mtrl_ic_cancel),
                                contentDescription = mokoStringResource(MR.strings.clear),
                            )
                        }
                    }
                }
            },
            supportingText = if (error == null && !hasShownError) {
                null
            } else {
                { Text(text = error?.let { mokoStringResource(it) }.orEmpty()) }
            },
            isError = error != null,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                showKeyboardOnFocus = false,
            ),
            singleLine = true,
            interactionSource = interactionSource,
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = LegacyPreferenceStyle.onSurfaceColor,
                unfocusedTextColor = LegacyPreferenceStyle.onSurfaceColor,
                errorTextColor = LegacyPreferenceStyle.onSurfaceColor,
                focusedBorderColor = MaterialTheme.colorScheme.secondary,
                unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                cursorColor = MaterialTheme.colorScheme.secondary,
            ),
        )
    }
}
