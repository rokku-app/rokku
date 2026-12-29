package yokai.presentation.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.compose.stringResource
import yokai.i18n.MR
import yokai.util.clickableNoIndication

/** Content of the search card of [LegacySearchAppBar], a hint until [isSearching]. */
@Composable
fun RowScope.LegacySearchCard(
    query: String,
    onQueryChange: (String) -> Unit,
    isSearching: Boolean,
    onSearch: () -> Unit,
    onClose: () -> Unit,
    onBackPress: (() -> Unit)?,
    hint: String = stringResource(MR.strings.search),
    onSubmit: () -> Boolean = { true },
    actions: @Composable () -> Unit = {},
) {
    if (isSearching) {
        val focusRequester = remember { FocusRequester() }
        LegacyBackButton(onClick = onClose, alpha = LEGACY_SEARCH_TEXT_ALPHA, modifier = Modifier.padding(start = 4.dp))
        LegacySearchTextField(
            query = query,
            onQueryChange = onQueryChange,
            hint = hint,
            modifier = Modifier
                .weight(1f)
                .padding(start = 20.dp),
            focusRequester = focusRequester,
            onSearch = onSubmit,
        )
        if (query.isNotEmpty()) {
            LegacyClearButton(
                onClick = {
                    onQueryChange("")
                    focusRequester.requestFocus()
                },
                modifier = Modifier.padding(end = 4.dp),
            )
        }
    } else {
        if (onBackPress != null) {
            LegacyBackButton(onClick = onBackPress, modifier = Modifier.padding(start = 4.dp))
        } else {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                modifier = Modifier.padding(start = 16.dp, end = 12.dp),
                tint = legacyToolbarIconColor(),
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickableNoIndication(remember { MutableInteractionSource() }, onClick = onSearch)
                .padding(start = 4.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text = hint, style = legacySearchTextStyle(), maxLines = 1)
        }
        actions()
    }
}

@Composable
internal fun LegacyBackButton(onClick: () -> Unit, modifier: Modifier = Modifier, alpha: Float = 1f) {
    ToolTipButton(
        toolTipLabel = stringResource(MR.strings.back),
        modifier = modifier,
        icon = Icons.AutoMirrored.Outlined.ArrowBack,
        enabledTint = legacyToolbarIconColor().copy(alpha = alpha),
        buttonClicked = onClick,
    )
}

@Composable
internal fun LegacyClearButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    ToolTipButton(
        toolTipLabel = stringResource(MR.strings.clear),
        modifier = modifier,
        icon = Icons.Outlined.Close,
        enabledTint = legacyToolbarIconColor(),
        buttonClicked = onClick,
    )
}
