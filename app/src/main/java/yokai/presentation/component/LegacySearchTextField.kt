package yokai.presentation.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.sp
import androidx.core.view.inputmethod.EditorInfoCompat
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.source.isIncognitoModeForSource
import eu.kanade.tachiyomi.ui.base.controller.currentIncognitoSourceId
import eu.kanade.tachiyomi.util.system.getResourceColor
import uy.kohesive.injekt.injectLazy
import android.R as AR

internal const val LEGACY_SEARCH_TEXT_ALPHA = 200 / 255f

@Composable
@ReadOnlyComposable
internal fun legacyToolbarIconColor(): Color = Color(LocalContext.current.getResourceColor(R.attr.actionBarTintColor))

@Composable
internal fun legacySearchTextStyle() = TextStyle(
    color = MaterialTheme.colorScheme.onBackground.copy(alpha = LEGACY_SEARCH_TEXT_ALPHA),
    fontSize = 16.sp,
)

/**
 * Search field of the View toolbar, focused as soon as it shows up unless it already has a query.
 *
 * @param onSearch called with the search key of the keyboard, which only closes when this returns true
 */
@Composable
fun LegacySearchTextField(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onSearch: () -> Boolean = { true },
) {
    var fieldValue by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    if (fieldValue.text != query) fieldValue = TextFieldValue(query, TextRange(query.length))
    LaunchedEffect(Unit) { if (query.isEmpty()) focusRequester.requestFocus() }
    val focusManager = LocalFocusManager.current
    val style = legacySearchTextStyle()
    IncognitoTextInput {
        BasicTextField(
            value = fieldValue,
            onValueChange = {
                fieldValue = it
                if (it.text != query) onQueryChange(it.text)
            },
            modifier = modifier.focusRequester(focusRequester),
            textStyle = style,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (onSearch()) focusManager.clearFocus() }),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.secondary),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text(text = hint, style = style, maxLines = 1)
                    innerTextField()
                }
            },
        )
    }
}

/** Has the keyboard not learn from what is typed in [content] in incognito mode, selections use the platform color. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun IncognitoTextInput(content: @Composable () -> Unit) {
    val preferences: PreferencesHelper by injectLazy()
    val context = LocalContext.current
    InterceptPlatformTextInput(
        interceptor = { request, nextHandler ->
            nextHandler.startInputMethod(
                PlatformTextInputMethodRequest { outAttributes ->
                    request.createInputConnection(outAttributes).also {
                        if (isIncognitoModeForSource(context.currentIncognitoSourceId(), preferences)) {
                            outAttributes.imeOptions =
                                outAttributes.imeOptions or EditorInfoCompat.IME_FLAG_NO_PERSONALIZED_LEARNING
                        }
                    }
                },
            )
        },
        content = {
            CompositionLocalProvider(
                LocalTextSelectionColors provides TextSelectionColors(
                    handleColor = MaterialTheme.colorScheme.secondary,
                    backgroundColor = Color(context.getResourceColor(AR.attr.textColorHighlight)),
                ),
                content = content,
            )
        },
    )
}
