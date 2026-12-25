package yokai.presentation.browse

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.ui.source.globalsearch.GlobalSearchPresenter
import eu.kanade.tachiyomi.ui.source.globalsearch.SearchItemResult
import eu.kanade.tachiyomi.ui.source.globalsearch.SourceFilter
import eu.kanade.tachiyomi.ui.source.searchhistory.SearchHistoryView
import eu.kanade.tachiyomi.util.isTablet
import eu.kanade.tachiyomi.util.system.LocaleHelper
import yokai.i18n.MR
import yokai.presentation.browse.components.GlobalSearchCardRow
import yokai.presentation.browse.components.GlobalSearchEmptyResultItem
import yokai.presentation.browse.components.GlobalSearchFilters
import yokai.presentation.browse.components.GlobalSearchLoadingFooter
import yokai.presentation.browse.components.GlobalSearchLoadingResultItem
import yokai.presentation.browse.components.GlobalSearchResultItem
import yokai.presentation.browse.components.SearchHistoryOverlay
import yokai.presentation.component.EmptyScreen
import yokai.presentation.component.LegacyBackButton
import yokai.presentation.component.LegacySearchAppBar
import yokai.presentation.component.LegacySearchCard
import yokai.presentation.component.legacyToolbarIconColor
import yokai.presentation.component.rememberLegacySearchAppBarState

/**
 * @param fromSourceId the source a manga is being migrated from
 * @param onSearch called with the query to search for and whether to keep it in the history
 * @param onClickSource null when the sources can't be opened from here
 */
@Composable
fun GlobalSearchScreen(
    state: GlobalSearchPresenter.State,
    listState: LazyListState,
    getRowState: (CatalogueSource) -> LazyListState,
    navigateUp: () -> Unit,
    onSearch: (query: String, saveToHistory: Boolean) -> Unit,
    hideFilters: Boolean,
    hideSourceFilter: Boolean,
    onChangeSearchFilter: (SourceFilter) -> Unit,
    onToggleResults: () -> Unit,
    getManga: @Composable (Manga) -> State<Manga>,
    onClickSource: ((CatalogueSource) -> Unit)?,
    onClickItem: (Manga) -> Unit,
    onLongClickItem: (Manga) -> Unit,
    supportsSearchHistory: Boolean = true,
    fromSourceId: Long? = null,
) {
    val appBarState = rememberLegacySearchAppBarState(listState, expanded = false)
    val focusManager = LocalFocusManager.current
    var searchQuery by remember(state.searchQuery) { mutableStateOf(state.searchQuery) }
    var showHistory by remember { mutableStateOf(false) }
    LaunchedEffect(searchQuery.isBlank()) {
        showHistory = supportsSearchHistory && searchQuery.isBlank() && SearchHistoryView.hasHistory()
    }

    Scaffold { innerPadding ->
        val contentPadding = PaddingValues(
            top = with(LocalDensity.current) { appBarState.height.toDp() },
            bottom = innerPadding.calculateBottomPadding(),
        )
        Box {
            GlobalSearchContent(
                state = state,
                listState = listState,
                getRowState = getRowState,
                contentPadding = contentPadding,
                hideFilters = hideFilters,
                hideSourceFilter = hideSourceFilter,
                onChangeSearchFilter = onChangeSearchFilter,
                onToggleResults = onToggleResults,
                getManga = getManga,
                onClickSource = onClickSource,
                onClickItem = onClickItem,
                onLongClickItem = onLongClickItem,
                fromSourceId = fromSourceId,
                modifier = Modifier.nestedScroll(appBarState.nestedScrollConnection),
            )
            if (state.isResolvingUrl) {
                LoadingIndicator(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(100.dp),
                )
            }
            SearchHistoryOverlay(
                visible = showHistory,
                contentPadding = contentPadding,
                onQueryClicked = { entry ->
                    searchQuery = entry.query
                    focusManager.clearFocus()
                    onSearch(entry.query, entry.name == null)
                },
                onQueryFilled = { searchQuery = it },
                onHistoryEmptied = { showHistory = false },
            )
            if (state.isLoadingExtension) {
                Box(
                    modifier = Modifier
                        .statusBarsPadding()
                        .height(56.dp)
                        .padding(start = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LegacyBackButton(onClick = navigateUp)
                }
            } else {
                LegacySearchAppBar(
                    title = "",
                    state = appBarState,
                    contentColor = legacyToolbarIconColor(),
                ) {
                    LegacySearchCard(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        isSearching = true,
                        onSearch = {},
                        onClose = navigateUp,
                        onBackPress = null,
                        hint = stringResource(MR.strings.global_search),
                        onSubmit = {
                            searchQuery.isNotBlank().also { if (it) onSearch(searchQuery, true) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun GlobalSearchContent(
    state: GlobalSearchPresenter.State,
    listState: LazyListState,
    getRowState: (CatalogueSource) -> LazyListState,
    contentPadding: PaddingValues,
    hideFilters: Boolean,
    hideSourceFilter: Boolean,
    onChangeSearchFilter: (SourceFilter) -> Unit,
    onToggleResults: () -> Unit,
    getManga: @Composable (Manga) -> State<Manga>,
    onClickSource: ((CatalogueSource) -> Unit)?,
    onClickItem: (Manga) -> Unit,
    onLongClickItem: (Manga) -> Unit,
    fromSourceId: Long?,
    modifier: Modifier,
) {
    if (state.onlyShowHasResults && state.items.isNotEmpty() && state.filteredItems.isEmpty() && !state.isLoading) {
        EmptyScreen(
            image = Icons.Outlined.SearchOff,
            message = stringResource(MR.strings.no_results_found),
            isTablet = isTablet(),
        )
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = contentPadding,
    ) {
        if (!hideFilters) {
            item(key = "filters") {
                GlobalSearchFilters(
                    hideSourceFilter = hideSourceFilter,
                    sourceFilter = state.sourceFilter,
                    onChangeSearchFilter = onChangeSearchFilter,
                    onlyShowHasResults = state.onlyShowHasResults,
                    onToggleResults = onToggleResults,
                )
            }
        }
        state.filteredItems.forEach { (source, result) ->
            item(key = source.id) {
                GlobalSearchResultItem(
                    title = if (source.id == fromSourceId) "▶${source.name}" else source.name,
                    subtitle = LocaleHelper.getLocalizedDisplayName(source.lang).takeIf { source !is LocalSource },
                    onClick = onClickSource?.let { { it(source) } },
                ) {
                    when (result) {
                        SearchItemResult.Loading -> GlobalSearchLoadingResultItem()

                        is SearchItemResult.Success -> if (result.isEmpty) {
                            GlobalSearchEmptyResultItem()
                        } else {
                            GlobalSearchCardRow(
                                titles = result.result,
                                duplicateIds = result.duplicateIds,
                                listState = getRowState(source),
                                getManga = getManga,
                                onClick = onClickItem,
                                onLongClick = onLongClickItem,
                            )
                        }
                    }
                }
            }
        }
        if (state.onlyShowHasResults && state.isLoading) {
            item(key = "loading") { GlobalSearchLoadingFooter() }
        }
    }
}
