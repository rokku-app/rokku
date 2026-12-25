package yokai.presentation.settings.screen.advanced

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import cafe.adriel.voyager.core.model.rememberScreenModel
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.icon
import eu.kanade.tachiyomi.util.isTablet
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.view.snack
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.component.EmptyScreen
import yokai.presentation.component.LegacyDialogRow
import yokai.presentation.component.LegacyRadioMenu
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.core.components.VerticalFastScroller
import yokai.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior
import yokai.presentation.settings.SettingsScaffold
import yokai.util.Screen
import android.R as AR

class ClearDatabaseScreen : Screen() {

    @Composable
    override fun Content() {
        val preferences: PreferencesHelper by injectLazy()
        val useLargeAppBar by remember { preferences.useLargeToolbar() }.collectAsState()
        val screenModel = rememberScreenModel { ClearDatabaseScreenModel() }
        val state by screenModel.state.collectAsState()
        val listState = rememberLazyListState()
        val view = LocalView.current
        var showDialog by rememberSaveable { mutableStateOf(false) }

        CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
            SettingsScaffold(
                title = stringResource(MR.strings.clear_database),
                appBarType = if (useLargeAppBar) AppBarType.LARGE else AppBarType.SMALL,
                appBarActions = { if (!state.items.isNullOrEmpty()) AppBarActions(state, screenModel) },
                appBarScrollBehavior = if (useLargeAppBar) {
                    enterAlwaysCollapsedAppBarScrollBehavior(listState)
                } else {
                    null
                },
            ) { innerPadding ->
                val items = state.items ?: return@SettingsScaffold
                if (items.isEmpty()) {
                    EmptyScreen(
                        modifier = Modifier.padding(innerPadding),
                        image = Icons.Filled.Book,
                        message = stringResource(MR.strings.database_clean),
                        isTablet = isTablet(),
                    )
                    return@SettingsScaffold
                }

                val top = innerPadding.calculateTopPadding()
                val bottom = innerPadding.calculateBottomPadding()
                Box(modifier = Modifier.fillMaxSize()) {
                    VerticalFastScroller(
                        listState = listState,
                        thumbColor = MaterialTheme.colorScheme.secondary,
                        topContentPadding = top,
                    ) {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                top = top,
                                bottom = bottom + if (state.selection.isEmpty()) 0.dp else FabHeight + FabMargin,
                            ),
                        ) {
                            items(items) { item ->
                                ClearDatabaseItem(
                                    item = item,
                                    selected = item.source.id in state.selection,
                                    onToggle = { screenModel.toggleSelection(item.source.id) },
                                )
                            }
                        }
                    }
                    DeleteButton(
                        visible = state.selection.isNotEmpty(),
                        onClick = { showDialog = true },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = FabMargin, bottom = bottom + FabMargin),
                    )
                }

                if (showDialog) {
                    ConfirmDialog(
                        onDismissRequest = { showDialog = false },
                        onConfirm = { keepReadManga ->
                            screenModel.removeMangaBySourceId(keepReadManga)
                            view.snack(MR.strings.clear_database_completed)
                        },
                    )
                }
            }
        }
    }
}

private val FabHeight = 56.dp
private val FabMargin = 16.dp

@Composable
private fun AppBarActions(state: ClearDatabaseScreenModel.State, screenModel: ClearDatabaseScreenModel) {
    ToolTipButton(
        toolTipLabel = stringResource(MR.strings.select_all),
        painter = painterResource(R.drawable.ic_select_all_24dp),
        buttonClicked = screenModel::selectAll,
    )
    ToolTipButton(
        toolTipLabel = stringResource(MR.strings.select_inverse),
        painter = painterResource(R.drawable.ic_flip_to_back_24dp),
        buttonClicked = screenModel::invertSelection,
    )
    var expanded by remember { mutableStateOf(false) }
    Box {
        ToolTipButton(
            toolTipLabel = stringResource(MR.strings.sort_by),
            painter = painterResource(R.drawable.ic_sort_24dp),
            buttonClicked = { expanded = true },
        )
        LegacyRadioMenu(
            expanded = expanded,
            entries = ClearDatabaseScreenModel.Sort.entries.map { it to stringResource(it.titleRes) },
            selected = state.sort,
            onSelect = screenModel::sortBy,
            onDismissRequest = { expanded = false },
            // The View menu always opens at the end of the screen.
            offsetX = if (state.hasStubSources) 48.dp else 0.dp,
        )
    }
    if (state.hasStubSources) {
        ToolTipButton(
            toolTipLabel = stringResource(MR.strings.select_uninstalled_sources),
            painter = painterResource(R.drawable.ic_select_none_24dp),
            buttonClicked = screenModel::selectUninstalled,
        )
    }
}

@Composable
private fun ClearDatabaseItem(item: ClearDatabaseScreenModel.SourceItem, selected: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .background(
                if (selected) Color(context.getResourceColor(R.attr.colorControlHighlight)) else Color.Transparent,
            )
            .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(start = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) { SourceIcon(item) }
        Column(modifier = Modifier.weight(1f)) {
            LegacyText(
                text = item.source.toString(),
                modifier = Modifier.padding(end = 8.dp),
                style = LegacyPreferenceStyle.summary,
                color = LegacyPreferenceStyle.onSurfaceColor,
                maxLines = 1,
            )
            LegacyText(
                text = stringResource(MR.strings.clear_database_source_item_count, item.mangaCount),
                style = LegacyPreferenceStyle.summary,
                color = LegacyPreferenceStyle.onSurfaceColor,
                maxLines = 1,
            )
        }
        Checkbox(
            checked = selected,
            onCheckedChange = null,
            // The View checkbox draws an 18dp box, Compose draws 20dp.
            modifier = Modifier
                .padding(start = 16.dp, end = 18.dp)
                .scale(0.9f),
            colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.secondary),
        )
    }
}

@Composable
private fun SourceIcon(item: ClearDatabaseScreenModel.SourceItem) {
    if (item.isStub) return
    val context = LocalContext.current
    val bitmap = remember(item.source.id) {
        val icon = if (item.source.id == LocalSource.ID) {
            ContextCompat.getDrawable(context, R.mipmap.ic_local_source)
        } else {
            item.source.icon()
        }
        icon?.toBitmap()?.asImageBitmap()
    } ?: return
    Image(bitmap = bitmap, contentDescription = null, modifier = Modifier.size(40.dp))
}

@Composable
private fun DeleteButton(visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn() + scaleIn(),
        exit = fadeOut() + scaleOut(),
    ) {
        FloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
        ) {
            Row(
                modifier = Modifier.padding(start = 16.dp, end = 23.5.dp),
                horizontalArrangement = Arrangement.spacedBy(15.5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painter = painterResource(R.drawable.ic_delete_24dp), contentDescription = null)
                LegacyText(
                    text = stringResource(MR.strings.delete),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.sp),
                    color = MaterialTheme.colorScheme.onSecondary,
                )
            }
        }
    }
}

@Composable
private fun ConfirmDialog(onDismissRequest: () -> Unit, onConfirm: (keepReadManga: Boolean) -> Unit) {
    val context = LocalContext.current
    var keepReadManga by rememberSaveable { mutableStateOf(true) }
    PreferenceAlertDialog(
        onDismissRequest = onDismissRequest,
        title = null,
        message = stringResource(MR.strings.clear_database_confirmation),
        confirmButton = {
            TextButton(
                onClick = {
                    onDismissRequest()
                    onConfirm(keepReadManga)
                },
            ) {
                Text(text = context.getString(AR.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(text = context.getString(AR.string.cancel))
            }
        },
    ) {
        LegacyDialogRow(
            label = stringResource(MR.strings.clear_db_exclude_read),
            modifier = Modifier.toggleable(value = keepReadManga, role = Role.Checkbox, onValueChange = { keepReadManga = it }),
        ) {
            Checkbox(
                checked = keepReadManga,
                onCheckedChange = null,
                modifier = Modifier.scale(0.9f),
                colors = CheckboxDefaults.colors(uncheckedColor = LegacyPreferenceStyle.secondaryTextColor),
            )
        }
    }
}
