package yokai.presentation.migration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.migration.manga.process.MigratingManga
import eu.kanade.tachiyomi.ui.migration.manga.process.MigratingManga.SearchResult
import eu.kanade.tachiyomi.ui.migration.manga.process.MigrationListPresenter
import uy.kohesive.injekt.injectLazy
import yokai.domain.manga.models.cover
import yokai.domain.ui.UiPreferences
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.browse.components.TotalChaptersBadge
import yokai.presentation.component.LegacyActionMenu
import yokai.presentation.component.PreferenceAlertDialog
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.legacyToolbarIconColor
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.core.pinnedAppBarScrollBehavior
import yokai.presentation.manga.components.MangaCover
import yokai.presentation.manga.components.MangaCoverRatio
import yokai.presentation.settings.SettingsScaffold
import java.text.DecimalFormat
import android.R as AR
import androidx.compose.ui.res.stringResource as androidStringResource

@Composable
fun MigrationListScreen(
    state: MigrationListPresenter.State,
    listState: LazyListState,
    getChapterInfo: suspend (Manga) -> MigrationListPresenter.ChapterInfo,
    onItemClick: (Manga) -> Unit,
    onSearchManually: (MigratingManga) -> Unit,
    onSkip: (MigratingManga) -> Unit,
    onMigrate: (MigratingManga) -> Unit,
    onCopy: (MigratingManga) -> Unit,
    openMigrationDialog: (copy: Boolean) -> Unit,
    onDismissDialog: () -> Unit,
    onMigrateAll: () -> Unit,
    onCopyAll: () -> Unit,
) {
    CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
        SettingsScaffold(
            title = "${stringResource(MR.strings.migration)} (${state.finishedCount}/${state.totalCount})",
            appBarType = AppBarType.SMALL,
            appBarActions = {
                ToolTipButton(
                    toolTipLabel = androidStringResource(AR.string.copy),
                    painter = painterResource(R.drawable.ic_content_copy_24dp),
                    isEnabled = state.migrationComplete,
                    enabledTint = legacyToolbarIconColor(),
                    buttonClicked = { openMigrationDialog(true) },
                )
                ToolTipButton(
                    toolTipLabel = stringResource(MR.strings.migrate),
                    painter = painterResource(
                        if (state.totalCount == 1) R.drawable.ic_done_24dp else R.drawable.ic_done_all_24dp,
                    ),
                    isEnabled = state.migrationComplete,
                    enabledTint = legacyToolbarIconColor(),
                    buttonClicked = { openMigrationDialog(false) },
                )
            },
            appBarScrollBehavior = pinnedAppBarScrollBehavior(listState),
        ) { contentPadding ->
            LazyColumn(modifier = Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
                items(state.items, key = { it.id }) { item ->
                    MigrationListRow(
                        item = item,
                        getChapterInfo = getChapterInfo,
                        onItemClick = onItemClick,
                        onSearchManually = { onSearchManually(item) },
                        onSkip = { onSkip(item) },
                        onMigrate = { onMigrate(item) },
                        onCopy = { onCopy(item) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
        when (val dialog = state.dialog) {
            is MigrationListPresenter.Dialog.Migrate -> MigrationMangaDialog(
                dialog = dialog,
                onDismissRequest = onDismissDialog,
                onConfirm = if (dialog.copy) onCopyAll else onMigrateAll,
            )

            is MigrationListPresenter.Dialog.Progress -> PreferenceAlertDialog(
                onDismissRequest = {},
                title = stringResource(MR.strings.migrating_progress),
                message = "${dialog.current} / ${dialog.total}",
                legacyContentGap = 0.dp,
                confirmButton = {},
            ) {}

            null -> {}
        }
    }
}

@Composable
private fun MigrationListRow(
    item: MigratingManga,
    getChapterInfo: suspend (Manga) -> MigrationListPresenter.ChapterInfo,
    onItemClick: (Manga) -> Unit,
    onSearchManually: () -> Unit,
    onSkip: () -> Unit,
    onMigrate: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MigrationListItem(
            manga = item.manga,
            source = item.source,
            getChapterInfo = getChapterInfo,
            onClick = { onItemClick(item.manga) },
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron_right_24dp),
            contentDescription = stringResource(MR.strings.migrating_to),
            modifier = Modifier.padding(bottom = 45.dp),
            tint = Color.Unspecified,
        )
        MigrationListItemResult(
            result = item.searchResult,
            getChapterInfo = getChapterInfo,
            onItemClick = onItemClick,
        )
        MigrationListItemAction(
            result = item.searchResult,
            onSearchManually = onSearchManually,
            onSkip = onSkip,
            onMigrate = onMigrate,
            onCopy = onCopy,
            modifier = Modifier.padding(bottom = 45.dp),
        )
    }
}

@Composable
private fun MigrationListItem(
    manga: Manga,
    source: Source,
    getChapterInfo: suspend (Manga) -> MigrationListPresenter.ChapterInfo,
    onClick: () -> Unit,
) {
    val chapterInfo by produceState<MigrationListPresenter.ChapterInfo?>(null, manga) {
        value = getChapterInfo(manga)
    }
    val unknown = stringResource(MR.strings.unknown)
    MigrationListCard(
        cover = manga,
        title = manga.title.ifBlank { unknown },
        text = source.toString(),
        subtitle = chapterInfo?.let { info ->
            val latest = info.latestChapter?.let { DecimalFormat("#.#").format(it) } ?: unknown
            stringResource(MR.strings.latest_, latest)
        }.orEmpty(),
        chapterCount = chapterInfo?.chapterCount,
        onClick = onClick,
    )
}

@Composable
private fun MigrationListItemResult(
    result: SearchResult,
    getChapterInfo: suspend (Manga) -> MigrationListPresenter.ChapterInfo,
    onItemClick: (Manga) -> Unit,
) {
    when (result) {
        SearchResult.Searching -> MigrationListCard(isLoading = true)

        SearchResult.NotFound -> MigrationListCard(text = stringResource(MR.strings.no_alternatives_found))

        is SearchResult.Success -> MigrationListItem(
            manga = result.manga,
            source = result.source,
            getChapterInfo = getChapterInfo,
            onClick = { onItemClick(result.manga) },
        )
    }
}

@Composable
private fun MigrationListCard(
    cover: Manga? = null,
    title: String = "",
    text: String = "",
    subtitle: String = "",
    chapterCount: Int? = null,
    isLoading: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val uiPreferences: UiPreferences by injectLazy()
    val showOutline by remember { uiPreferences.outlineOnCovers() }.collectAsState()
    val interactionSource = remember { MutableInteractionSource() }
    val density = LocalDensity.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .width(150.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = onClick != null,
                onClick = { onClick?.invoke() },
            ),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(start = 4.dp, top = 4.dp, end = 4.dp)
                .clip(RoundedCornerShape(10.dp))
                .indication(interactionSource, ripple()),
        )
        Column(modifier = Modifier.padding(start = 6.dp, top = 6.dp, end = 6.dp, bottom = 4.dp)) {
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.background,
                border = if (showOutline) BorderStroke(0.75.dp, MaterialTheme.colorScheme.outline) else null,
            ) {
                MangaCover(
                    data = cover?.cover()?.takeIf { it.url.isNotBlank() },
                    modifier = Modifier.fillMaxWidth(),
                    ratio = MangaCoverRatio.BOOK,
                    shape = shape,
                )
                Box(modifier = Modifier.aspectRatio(MangaCoverRatio.BOOK)) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(with(density) { 125.sp.toDp() })
                            .alpha(0.75f)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color.Black))),
                    )
                    LegacyText(
                        text = title,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                        color = Color.White,
                        maxLines = 2,
                    )
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(16.dp),
                            strokeWidth = 3.dp,
                        )
                    }
                }
            }
            Column(modifier = Modifier.height(with(density) { 31.sp.toDp() })) {
                LegacyText(
                    text = text,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 15.sp),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                )
                LegacyText(
                    text = subtitle,
                    modifier = Modifier.offset(y = 0.5.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = LegacyPreferenceStyle.secondaryTextColor,
                    maxLines = 1,
                )
            }
        }
        if (chapterCount != null) {
            TotalChaptersBadge(chapterCount, showOutline, Modifier.padding(start = 3.dp, top = 3.dp))
        }
    }
}

@Composable
private fun MigrationListItemAction(
    result: SearchResult,
    onSearchManually: () -> Unit,
    onSkip: () -> Unit,
    onMigrate: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (result == SearchResult.Searching) {
        ToolTipButton(
            toolTipLabel = stringResource(MR.strings.dont_migrate),
            modifier = modifier,
            painter = painterResource(R.drawable.ic_close_24dp),
            enabledTint = MaterialTheme.colorScheme.onBackground,
            buttonClicked = onSkip,
        )
        return
    }

    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        ToolTipButton(
            toolTipLabel = stringResource(MR.strings.more),
            painter = painterResource(R.drawable.ic_more_vert_24dp),
            enabledTint = MaterialTheme.colorScheme.onBackground,
            buttonClicked = { expanded = true },
        )
        // The View menu opened under an icon with a taller touch area.
        Box(modifier = Modifier.matchParentSize().offset(x = 11.dp, y = 66.dp)) {
            LegacyActionMenu(
                expanded = expanded,
                actions = buildList {
                    add(stringResource(MR.strings.search_manually) to onSearchManually)
                    add(stringResource(MR.strings.dont_migrate) to onSkip)
                    if (result is SearchResult.Success) {
                        add(stringResource(MR.strings.migrate_now) to onMigrate)
                        add(stringResource(MR.strings.copy_now) to onCopy)
                    }
                },
                onDismissRequest = { expanded = false },
            )
        }
    }
}

@Composable
private fun MigrationMangaDialog(
    dialog: MigrationListPresenter.Dialog.Migrate,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    val skipping = if (dialog.skippedCount > 0) {
        " " + stringResource(MR.strings.skipping_, dialog.skippedCount)
    } else {
        ""
    }
    PreferenceAlertDialog(
        onDismissRequest = onDismissRequest,
        title = null,
        message = pluralStringResource(
            if (dialog.copy) MR.plurals.copy_manga else MR.plurals.migrate_manga,
            dialog.totalCount,
            dialog.totalCount,
            skipping,
        ),
        confirmButton = {
            DialogButton(
                text = stringResource(if (dialog.copy) MR.strings.copy_value else MR.strings.migrate),
                onClick = onConfirm,
            )
        },
        dismissButton = { DialogButton(androidStringResource(AR.string.cancel), onDismissRequest) },
        legacyContentGap = 11.dp,
    ) {}
}

@Composable
private fun DialogButton(text: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(text = text) }
}
