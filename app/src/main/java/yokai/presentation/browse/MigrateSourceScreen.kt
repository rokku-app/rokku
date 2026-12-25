package yokai.presentation.browse

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferenceValues.MigrationSourceOrder
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.migration.MangaItem
import eu.kanade.tachiyomi.ui.migration.SourceItem
import eu.kanade.tachiyomi.ui.source.BrowseController
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.openInBrowser
import uy.kohesive.injekt.injectLazy
import yokai.domain.manga.models.cover
import yokai.domain.ui.UiPreferences
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.browse.components.SourceIcon
import yokai.presentation.component.LegacyRadioMenu
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.legacyToolbarIconColor
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior
import yokai.presentation.manga.components.MangaCover
import yokai.presentation.settings.SettingsScaffold
import java.util.Locale

@Composable
fun MigrateSourceScreen(
    sources: List<SourceItem>?,
    listState: LazyListState,
    sorting: MigrationSourceOrder,
    onChangeSorting: (MigrationSourceOrder) -> Unit,
    onClickItem: (Source) -> Unit,
    onClickAll: (Source) -> Unit,
) {
    MigrateScaffold(
        title = if (sources != null) stringResource(MR.strings.source_migration) else "",
        listState = listState,
        sorting = sorting,
        onChangeSorting = onChangeSorting,
    ) { contentPadding ->
        if (sources.isNullOrEmpty()) return@MigrateScaffold
        LazyColumn(modifier = Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
            item(key = "header") {
                LegacyText(
                    text = stringResource(MR.strings.select_a_source_then_item_to_migrate),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = LegacyPreferenceStyle.secondaryTextColor,
                )
            }
            items(sources, key = { it.source.id }) { item ->
                MigrateSourceItem(
                    item = item,
                    onClickItem = { onClickItem(item.source) },
                    onClickAll = { onClickAll(item.source) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
fun MigrateMangaScreen(
    title: String,
    mangas: List<MangaItem>,
    listState: LazyListState,
    sorting: MigrationSourceOrder,
    onChangeSorting: (MigrationSourceOrder) -> Unit,
    onClickItem: (MangaItem) -> Unit,
) {
    MigrateScaffold(
        title = title,
        listState = listState,
        sorting = sorting,
        onChangeSorting = onChangeSorting,
    ) { contentPadding ->
        LazyColumn(modifier = Modifier.fillMaxSize(), state = listState, contentPadding = contentPadding) {
            items(mangas, key = { it.manga.id!! }) { item ->
                MigrateMangaItem(
                    manga = item.manga,
                    onClickItem = { onClickItem(item) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun MigrateScaffold(
    title: String,
    listState: LazyListState,
    sorting: MigrationSourceOrder,
    onChangeSorting: (MigrationSourceOrder) -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    val preferences: PreferencesHelper by injectLazy()
    val useLargeAppBar by remember { preferences.useLargeToolbar() }.collectAsState()
    CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
        SettingsScaffold(
            title = title,
            appBarType = if (useLargeAppBar) AppBarType.LARGE else AppBarType.SMALL,
            appBarActions = { MigrateActions(sorting, onChangeSorting) },
            appBarScrollBehavior = if (useLargeAppBar) enterAlwaysCollapsedAppBarScrollBehavior(listState) else null,
            content = content,
        )
    }
}

@Composable
private fun RowScope.MigrateActions(sorting: MigrationSourceOrder, onChangeSorting: (MigrationSourceOrder) -> Unit) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    Box {
        ToolTipButton(
            toolTipLabel = stringResource(MR.strings.sort_by),
            painter = painterResource(R.drawable.ic_sort_24dp),
            enabledTint = legacyToolbarIconColor(),
            buttonClicked = { expanded = true },
        )
        LegacyRadioMenu(
            expanded = expanded,
            entries = listOf(
                MigrationSourceOrder.Alphabetically to stringResource(MR.strings.alphabetically),
                MigrationSourceOrder.MostEntries to stringResource(MR.strings.most_entries),
                MigrationSourceOrder.Obsolete to stringResource(MR.strings.obsolete),
            ),
            selected = sorting,
            onSelect = onChangeSorting,
            onDismissRequest = { expanded = false },
            offsetX = 48.dp,
        )
    }
    ToolTipButton(
        toolTipLabel = stringResource(MR.strings.source_migration_guide),
        painter = painterResource(R.drawable.ic_help_24dp),
        enabledTint = legacyToolbarIconColor(),
        buttonClicked = { context.openInBrowser(BrowseController.HELP_URL) },
    )
}

@Composable
private fun MigrateSourceItem(
    item: SourceItem,
    onClickItem: () -> Unit,
    onClickAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val source = item.source
    val language = LocaleHelper.getSourceDisplayName(source.lang, LocalContext.current)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClickItem),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SourceIcon(source = source, modifier = Modifier.padding(start = 16.dp, end = 8.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.Center) {
            LegacyText(
                text = "${source.name.replaceFirstChar { it.titlecase(Locale.getDefault()) }} (${item.numberOfItems})",
                style = MaterialTheme.typography.bodyMedium,
                color = LegacyPreferenceStyle.onSurfaceColor,
                maxLines = 1,
            )
            val error = SpanStyle(color = MaterialTheme.colorScheme.error)
            val notInstalled = stringResource(MR.strings.source_not_installed)
            val obsolete = stringResource(MR.strings.obsolete).uppercase()
            LegacyText(
                text = buildAnnotatedString {
                    if (item.isUninstalled) {
                        withStyle(error) { append(notInstalled) }
                    } else {
                        append(language)
                        if (item.isObsolete) {
                            append("  ")
                            withStyle(error) { append(obsolete) }
                        }
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = LegacyPreferenceStyle.secondaryTextColor,
                maxLines = 1,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(end = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            TextButton(onClick = onClickAll, modifier = Modifier.widthIn(min = 88.dp)) {
                Text(
                    text = stringResource(MR.strings.all),
                    color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun MigrateMangaItem(manga: Manga, onClickItem: () -> Unit, modifier: Modifier = Modifier) {
    val uiPreferences: UiPreferences by injectLazy()
    val showOutline by remember { uiPreferences.outlineOnCovers() }.collectAsState()
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .clickable(onClick = onClickItem)
            .padding(start = 8.dp, top = 6.dp, end = 6.dp),
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = shape,
            color = MaterialTheme.colorScheme.background,
            border = if (showOutline) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            MangaCover(data = manga.cover(), shape = shape)
        }
        LegacyText(
            text = manga.title,
            modifier = Modifier.padding(start = 12.dp),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
        )
    }
}
