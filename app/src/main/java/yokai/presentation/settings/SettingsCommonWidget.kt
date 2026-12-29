package yokai.presentation.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEachIndexed
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.util.compose.LocalBackPress
import eu.kanade.tachiyomi.util.compose.LocalDialogHostState
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import kotlinx.coroutines.delay
import uy.kohesive.injekt.injectLazy
import yokai.presentation.AppBarType
import yokai.presentation.YokaiScaffold
import yokai.presentation.component.Gap
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.component.preference.Preference
import yokai.presentation.component.preference.PreferenceItem
import yokai.presentation.component.preference.widget.PreferenceGroupHeader
import yokai.presentation.core.JayAppBarScrollBehavior
import yokai.presentation.core.drawVerticalScrollbar
import yokai.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior
import kotlin.time.Duration.Companion.seconds

@Composable
fun SettingsScaffold(
    title: String,
    appBarType: AppBarType,
    appBarActions: @Composable RowScope.() -> Unit = {},
    appBarScrollBehavior: JayAppBarScrollBehavior? = null,
    snackbarHost: @Composable () -> Unit = {},
    textFieldState: TextFieldState? = null,
    searchResult: @Composable (ColumnScope.() -> Unit)? = null,
    titleContent: @Composable (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    val onBackPress = LocalBackPress.currentOrThrow
    val alertDialog = LocalDialogHostState.currentOrThrow

    YokaiScaffold(
        onNavigationIconClicked = onBackPress,
        title = title,
        appBarType = appBarType,
        actions = appBarActions,
        scrollBehavior = appBarScrollBehavior,
        snackbarHost = snackbarHost,
        textFieldState = textFieldState,
        searchResult = searchResult,
        titleContent = titleContent,
    ) { innerPadding ->
        content(innerPadding)

        alertDialog.value?.invoke()
    }
}

@Composable
fun SettingsScaffold(
    title: String,
    appBarType: AppBarType? = null,
    appBarActions: @Composable RowScope.() -> Unit = {},
    itemsProvider: @Composable () -> List<Preference>,
    textFieldState: TextFieldState? = null,
    searchResult: @Composable (ColumnScope.() -> Unit)? = null,
) {
    val preferences: PreferencesHelper by injectLazy()
    val useLargeAppBar by preferences.useLargeToolbar().collectAsState()
    val listState = rememberRecreationProofListState(title)

    SettingsScaffold(
        title = title,
        appBarType = appBarType ?: if (useLargeAppBar) AppBarType.LARGE else AppBarType.SMALL,
        appBarActions = appBarActions,
        appBarScrollBehavior = if (useLargeAppBar) enterAlwaysCollapsedAppBarScrollBehavior(listState) else null,
        textFieldState = textFieldState,
        searchResult = searchResult,
    ) { innerPadding ->
        PreferenceScreen(
            items = itemsProvider(),
            listState = listState,
            contentPadding = innerPadding,
        )
    }
}

private var positionBeforeRecreation: Triple<String, Int, Int>? = null

// The activity recreates itself to apply some settings, and the view is gone before its state gets saved
@Composable
private fun rememberRecreationProofListState(key: String): LazyListState {
    val position = positionBeforeRecreation?.takeIf { it.first == key }
    val listState = rememberLazyListState(position?.second ?: 0, position?.third ?: 0)
    val activity = LocalContext.current as? MainActivity

    DisposableEffect(key) {
        positionBeforeRecreation = null
        onDispose {
            if (activity?.recreatingForSettingsChange == true) {
                positionBeforeRecreation =
                    Triple(key, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
            }
        }
    }

    return listState
}

@Composable
fun PreferenceScreen(
    items: List<Preference>,
    listState: LazyListState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val highlightKey = ComposableSettings.highlightKey
    val highlightGroup = ComposableSettings.highlightGroup
    if (highlightKey != null) {
        LaunchedEffect(Unit) {
            val i = items.findHighlightedIndex(highlightKey, highlightGroup)
            if (i >= 0) {
                delay(0.5.seconds)
                listState.animateScrollToItem(i)
            }
            ComposableSettings.highlightKey = null
            ComposableSettings.highlightGroup = null
        }
    }

    val legacyStyle = LocalLegacyPreferenceStyle.current
    val firstVisibleIndex = items.indexOfFirst { it.enabled }
    LazyColumn(
        modifier = modifier.drawVerticalScrollbar(listState),
        contentPadding = contentPadding,
        state = listState,
    ) {
        items.fastForEachIndexed { i, preference ->
            when (preference) {
                is Preference.PreferenceGroup -> {
                    if (!preference.enabled) return@fastForEachIndexed

                    item {
                        Column {
                            PreferenceGroupHeader(
                                title = preference.title,
                                showLegacyDivider = i > firstVisibleIndex,
                            )
                        }
                    }
                    items(preference.preferenceItems) { item ->
                        PreferenceItem(
                            item = item,
                            highlightKey = highlightKey.takeIf { preference.isHighlighted(highlightGroup) },
                        )
                    }
                    item {
                        if (i < items.lastIndex && !legacyStyle) {
                            Gap(padding = 12.dp)
                        }
                    }
                }

                is Preference.PreferenceItem<*> -> item {
                    PreferenceItem(item = preference, highlightKey = highlightKey)
                }
            }
        }
    }
}

private fun List<Preference>.findHighlightedIndex(highlightKey: String, highlightGroup: String?): Int {
    return flatMap {
        if (it is Preference.PreferenceGroup) {
            buildList<String?> {
                add(null) // Header
                addAll(it.preferenceItems.map { item -> item.title.takeIf { _ -> it.isHighlighted(highlightGroup) } })
                add(null) // Spacer
            }
        } else {
            listOf(it.title)
        }
    }.indexOfFirst { it == highlightKey }
}

private fun Preference.PreferenceGroup.isHighlighted(highlightGroup: String?): Boolean =
    highlightGroup == null || title == highlightGroup
