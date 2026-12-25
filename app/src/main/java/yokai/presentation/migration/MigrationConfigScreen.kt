package yokai.presentation.migration

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.migration.manga.design.MigrationSource
import eu.kanade.tachiyomi.ui.migration.manga.design.PreMigrationPresenter.SelectionConfig
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.browse.components.SourceIcon
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.dragHandle
import yokai.presentation.component.legacyToolbarIconColor
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.component.rememberReorderState
import yokai.presentation.core.pinnedAppBarScrollBehavior
import yokai.presentation.settings.SettingsScaffold

private val RowHeight = 56.dp
private const val DISABLED_ALPHA = 0.3f
private const val DRAG_HANDLE_ALPHA = 0.38f

@Composable
fun MigrationConfigScreen(
    sources: List<MigrationSource>,
    onToggleSource: (Long) -> Unit,
    onSelect: (SelectionConfig) -> Unit,
    onOrderSource: (id: Long, step: Int) -> Unit,
    onStartMigration: (extraSearchParams: String?) -> Unit,
) {
    val listState = rememberLazyListState()
    val reorderState = rememberReorderState(
        listState = listState,
        ids = sources.map { it.id },
        onMove = onOrderSource,
        onDrop = {},
    )
    var showSheet by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
        SettingsScaffold(
            title = stringResource(MR.strings.select_sources),
            appBarType = AppBarType.SMALL,
            appBarActions = {
                SelectionAction(MR.strings.select_none, R.drawable.ic_select_none_24dp) { onSelect(SelectionConfig.None) }
                SelectionAction(MR.strings.select_all, R.drawable.ic_select_all_24dp) { onSelect(SelectionConfig.All) }
                SelectionAction(MR.strings.match_enabled_sources, R.drawable.ic_browse_24dp) {
                    onSelect(SelectionConfig.Enabled)
                }
                SelectionAction(MR.strings.match_pinned_sources, R.drawable.ic_pin_24dp) {
                    onSelect(SelectionConfig.Pinned)
                }
            },
            appBarScrollBehavior = pinnedAppBarScrollBehavior(listState),
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = innerPadding.calculateTopPadding()),
                    state = listState,
                    contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 72.dp),
                ) {
                    items(sources, key = { it.id }) { item ->
                        SourceItem(
                            item = item,
                            onClick = { onToggleSource(item.id) },
                            modifier = if (reorderState.draggedId == item.id) {
                                Modifier
                                    .zIndex(1f)
                                    .graphicsLayer { translationY = reorderState.offset }
                            } else {
                                Modifier.animateItem()
                            },
                            dragHandleModifier = Modifier.dragHandle(reorderState, item.id, RowHeight),
                        )
                    }
                }
                FloatingActionButton(
                    onClick = { showSheet = true },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 16.dp, bottom = innerPadding.calculateBottomPadding() + 16.dp),
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_forward_24dp),
                        contentDescription = stringResource(MR.strings.migrate),
                    )
                }
            }
            if (showSheet) {
                MigrationConfigScreenSheet(
                    onDismissRequest = { showSheet = false },
                    onStartMigration = onStartMigration,
                )
            }
        }
    }
}

@Composable
private fun SelectionAction(title: StringResource, icon: Int, onClick: () -> Unit) {
    ToolTipButton(
        toolTipLabel = stringResource(title),
        painter = painterResource(icon),
        enabledTint = legacyToolbarIconColor(),
        buttonClicked = onClick,
    )
}

@Composable
private fun SourceItem(
    item: MigrationSource,
    onClick: () -> Unit,
    modifier: Modifier,
    dragHandleModifier: Modifier,
) {
    val alpha = if (item.isSelected) 1f else DISABLED_ALPHA
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(RowHeight)
            .clickable(onClick = onClick)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceIcon(source = item.source, modifier = Modifier.alpha(alpha))
        LegacyText(
            text = item.name,
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp)
                .alpha(alpha),
            style = MaterialTheme.typography.bodyLarge.copy(
                textDecoration = if (item.isSelected) null else TextDecoration.LineThrough,
            ),
            color = LegacyPreferenceStyle.onSurfaceColor,
            maxLines = 1,
        )
        Box(modifier = dragHandleModifier.size(RowHeight), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(R.drawable.ic_drag_handle_24dp),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = DRAG_HANDLE_ALPHA),
            )
        }
    }
}
