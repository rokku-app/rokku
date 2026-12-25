package yokai.presentation.stats

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HeartBroken
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import dev.icerock.moko.resources.PluralsResource
import dev.icerock.moko.resources.compose.pluralStringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.source.nameBasedOnEnabledLanguages
import eu.kanade.tachiyomi.ui.more.stats.StatsHelper
import eu.kanade.tachiyomi.ui.more.stats.StatsHelper.getReadDuration
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsPresenter
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsPresenter.Companion.STATS_WITHOUT_SORT
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsPresenter.Filters
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsPresenter.State
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsPresenter.Stats
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsPresenter.StatsData
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsPresenter.StatsSort
import eu.kanade.tachiyomi.util.compose.LocalBackPress
import eu.kanade.tachiyomi.util.compose.currentOrThrow
import eu.kanade.tachiyomi.util.isTablet
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.isLandscape
import eu.kanade.tachiyomi.util.system.roundToTwoDecimal
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.component.EmptyScreen
import yokai.presentation.component.LegacySearchTextField
import yokai.presentation.component.ToolTipButton
import yokai.presentation.component.legacyToolbarIconColor
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.component.preference.widget.MultiChoiceDialog
import yokai.presentation.component.preference.widget.SingleChoiceDialog
import yokai.presentation.core.pinnedAppBarScrollBehavior
import yokai.presentation.settings.SettingsScaffold
import java.util.Locale

private val PIE_STATS = setOf(Stats.SERIES_TYPE, Stats.STATUS, Stats.LANGUAGE, Stats.TRACKER, Stats.CATEGORY)
private val RankColor = Color(0xFFE5C07B)

/** @param query null while the search is closed. */
@Composable
fun StatsDetailsScreen(
    state: State,
    presenter: StatsDetailsPresenter,
    listState: LazyListState,
    query: String?,
    onQueryChange: (String?) -> Unit,
    onItemClick: (StatsData) -> Unit,
    onPeriodClick: () -> Unit,
) {
    val onBackPress = LocalBackPress.currentOrThrow
    val closeSearch = { onQueryChange(null) }
    BackHandler(enabled = query != null, onBack = closeSearch)

    CompositionLocalProvider(
        LocalLegacyPreferenceStyle provides true,
        LocalBackPress provides if (query != null) closeSearch else onBackPress,
    ) {
        SettingsScaffold(
            title = stringResource(MR.strings.statistics_details),
            appBarType = AppBarType.SMALL,
            appBarScrollBehavior = pinnedAppBarScrollBehavior(listState),
            appBarActions = {
                if (query == null) {
                    ToolTipButton(
                        toolTipLabel = stringResource(MR.strings.search),
                        painter = painterResource(R.drawable.ic_search_24dp),
                        enabledTint = legacyToolbarIconColor(),
                        buttonClicked = { onQueryChange("") },
                    )
                } else if (query.isNotEmpty()) {
                    ToolTipButton(
                        toolTipLabel = stringResource(MR.strings.clear),
                        painter = painterResource(R.drawable.ic_close_24dp),
                        enabledTint = legacyToolbarIconColor(),
                        buttonClicked = { onQueryChange("") },
                    )
                }
            },
            titleContent = query?.let {
                {
                    LegacySearchTextField(
                        query = it,
                        onQueryChange = onQueryChange,
                        hint = stringResource(
                            MR.strings.search_,
                            stringResource(MR.strings.statistics).lowercase(Locale.ROOT),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp),
                    )
                }
            },
        ) { innerPadding ->
            Content(
                state = state,
                presenter = presenter,
                listState = listState,
                query = query.orEmpty(),
                onCloseSearch = closeSearch,
                onItemClick = onItemClick,
                onPeriodClick = onPeriodClick,
                contentPadding = innerPadding,
            )
        }
    }
}

@Composable
private fun Content(
    state: State,
    presenter: StatsDetailsPresenter,
    listState: LazyListState,
    query: String,
    onCloseSearch: () -> Unit,
    onItemClick: (StatsData) -> Unit,
    onPeriodClick: () -> Unit,
    contentPadding: PaddingValues,
) {
    val isLandscape = LocalContext.current.isLandscape()
    val bottomPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding())
    val stats = state.day?.stats ?: state.result?.stats.orEmpty()
    val hasNoData = state.result?.stats?.all { it.count == 0 } == true
    val items = remember(stats, state.stat, query) {
        stats.filter {
            (it.count > 0 || state.stat !in setOf(Stats.SCORE, Stats.LENGTH)) &&
                (query.isEmpty() || it.label?.contains(query, ignoreCase = true) == true)
        }
    }
    val chart = chartOf(state, onSelectDay = presenter::selectDay).takeUnless { hasNoData }
    var showSortDialog by rememberSaveable { mutableStateOf(false) }

    val sort: @Composable (Modifier) -> Unit = { modifier ->
        if (state.stat !in STATS_WITHOUT_SORT) {
            SortText(sort = state.sort, onClick = { showSortDialog = true }, modifier = modifier)
        }
    }
    val readDuration = @Composable {
        if (state.stat == Stats.READ_DURATION) {
            ReadDurationHeader(
                date = state.day?.date ?: state.result?.period.orEmpty(),
                total = items.sumOf { it.readDuration }.getReadDuration(),
                onDateClick = onPeriodClick,
                onMove = presenter::moveReadDuration,
            )
        }
    }

    Box(modifier = Modifier.padding(top = contentPadding.calculateTopPadding())) {
        if (hasNoData) {
            EmptyScreen(
                image = Icons.Filled.HeartBroken,
                message = stringResource(MR.strings.no_data_for_filters),
                isTablet = isTablet(),
            )
        }
        Column {
            val barColor by animateColorAsState(
                if (listState.canScrollBackward) {
                    MaterialTheme.colorScheme.surfaceVariant
                } else {
                    MaterialTheme.colorScheme.surface
                },
            )
            Row(
                modifier = Modifier.background(barColor),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChips(
                    state = state,
                    presenter = presenter,
                    onStatChange = {
                        onCloseSearch()
                        presenter.selectStat(it)
                        listState.requestScrollToItem(0)
                    },
                    onFiltersChange = {
                        presenter.setFilters(it)
                        listState.requestScrollToItem(0)
                    },
                    onClear = {
                        onCloseSearch()
                        presenter.setFilters(Filters())
                        listState.requestScrollToItem(0)
                    },
                    modifier = Modifier.weight(1f),
                )
                if (isLandscape) sort(Modifier.padding(start = 8.dp, end = 12.dp))
            }
            if (state.result == null) return@Column

            Row {
                if (isLandscape && (chart != null || state.stat == Stats.READ_DURATION)) {
                    Column(
                        modifier = Modifier
                            .weight(if (state.stat in PIE_STATS) 0.33f else 0.5f)
                            .heightIn(max = 700.dp)
                            .padding(bottomPadding),
                    ) {
                        readDuration()
                        if (chart != null) ChartBox(chart)
                    }
                }
                LazyColumn(
                    modifier = Modifier
                        .weight(if (state.stat in PIE_STATS) 0.67f else 0.5f)
                        // Leaves the message for the lack of data reachable by screen readers.
                        .then(if (hasNoData) Modifier else Modifier.fillMaxHeight()),
                    state = listState,
                    contentPadding = bottomPadding,
                ) {
                    if (!isLandscape) {
                        item(contentType = "header") {
                            Column {
                                sort(
                                    Modifier
                                        .align(Alignment.End)
                                        .padding(end = 12.dp),
                                )
                                readDuration()
                                ChartBox(chart)
                            }
                        }
                    }
                    itemsIndexed(if (hasNoData) emptyList() else items, contentType = { _, _ -> "stat" }) { index, item ->
                        StatCard(
                            item = item,
                            stat = state.stat,
                            position = index,
                            totalCount = items.sumOf { it.count },
                            totalRead = items.sumOf { it.chaptersRead },
                            onClick = { onItemClick(item) },
                        )
                    }
                }
            }
        }
        if (state.isLoading) CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
    }

    if (showSortDialog) {
        SingleChoiceDialog(
            title = stringResource(MR.strings.sort_by),
            value = state.sort,
            entries = StatsSort.entries.associateWith { stringResource(it.resourceId) },
            onValueChange = presenter::sortBy,
            onDismissRequest = { showSortDialog = false },
        )
    }
}

@Composable
private fun chartOf(state: State, onSelectDay: (Int?) -> Unit): (@Composable (Modifier) -> Unit)? {
    val result = state.result ?: return null
    val stats = result.stats
    return when (state.stat) {
        in PIE_STATS -> {
            if (state.sort == StatsSort.MEAN_SCORE_DESC) return null
            val byCount = state.sort == StatsSort.COUNT_DESC
            val entries = remember(stats) {
                stats.map { ChartEntry((if (byCount) it.count else it.chaptersRead).toFloat(), it.color ?: 0) }
            }
            if (entries.all { it.value == 0f }) return null
            chart { StatsPieChart(entries, it) }
        }

        Stats.SCORE -> {
            val entries = remember(stats) {
                StatsHelper.SCORE_COLOR_LIST.mapIndexed { index, color ->
                    val count = stats.find { it.id == index + 1L }?.count ?: 0
                    ChartEntry(count.toFloat(), color)
                }
            }
            if (entries.all { it.value == 0f }) return null
            chart { StatsBarChart(entries, it) }
        }

        Stats.LENGTH -> {
            val entries = remember(stats) { stats.map { ChartEntry(it.count.toFloat(), it.color ?: 0, it.label) } }
            chart { StatsBarChart(entries, it) }
        }

        Stats.START_YEAR -> {
            val points = remember(stats) {
                stats.mapNotNull { stat -> stat.id?.let { it.toFloat() to stat.count.toFloat() } }.sortedBy { it.first }
            }
            if (points.isEmpty()) return null
            chart { StatsLineChart(points, it) }
        }

        Stats.READ_DURATION -> {
            val entries = remember(result) {
                result.days.map { day ->
                    val duration = day.stats.sumOf { it.readDuration }.toFloat()
                    ChartEntry(duration, StatsHelper.PIE_CHART_COLOR_LIST[1], day.label)
                }
            }
            if (entries.all { it.value == 0f }) return null
            chart { StatsDurationChart(entries, state.selectedDay, onSelectDay, it) }
        }

        else -> null
    }
}

private fun chart(content: @Composable (Modifier) -> Unit) = content

/** Keeps its margins without a [chart], as the View screen did. */
@Composable
private fun ChartBox(chart: (@Composable (Modifier) -> Unit)?) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 12.dp, end = 12.dp),
    ) {
        chart?.invoke(
            Modifier
                .fillMaxWidth()
                .height(minOf(maxWidth, maxHeight)),
        )
    }
}

@Composable
private fun SortText(sort: StatsSort, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .alpha(0.8f)
            .clip(RoundedCornerShape(4.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LegacyText(
            text = stringResource(sort.resourceId),
            style = LegacyPreferenceStyle.summary.copy(textAlign = TextAlign.End),
            color = LegacyPreferenceStyle.onSurfaceColor,
            maxLines = 2,
        )
        Icon(
            painter = painterResource(R.drawable.ic_sort_24dp),
            contentDescription = null,
            tint = LegacyPreferenceStyle.onSurfaceColor,
        )
    }
}

@Composable
private fun ReadDurationHeader(date: String, total: String, onDateClick: () -> Unit, onMove: (Int) -> Unit) {
    val onBackground = MaterialTheme.colorScheme.onBackground
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ArrowButton(R.drawable.ic_arrow_start_24dp, stringResource(MR.strings.previous)) { onMove(-1) }
            LegacyText(
                text = date,
                modifier = Modifier
                    .weight(1f)
                    .clickable(interactionSource = null, indication = null, onClick = onDateClick)
                    .padding(vertical = 12.dp),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp, textAlign = TextAlign.Center),
                color = LegacyPreferenceStyle.onSurfaceColor,
                includeFontPadding = false,
            )
            ArrowButton(R.drawable.ic_arrow_end_24dp, stringResource(MR.strings.next)) { onMove(1) }
        }
        LegacyText(
            text = total,
            modifier = Modifier.padding(top = 10.dp),
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 18.sp),
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}

@Composable
private fun ArrowButton(icon: Int, label: String, onClick: () -> Unit) {
    Icon(
        painter = painterResource(icon),
        contentDescription = label,
        modifier = Modifier
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClick = onClick)
            .padding(12.dp),
        tint = MaterialTheme.colorScheme.onBackground,
    )
}

private enum class FilterDialog { STAT, SERIES_TYPE, SOURCE, STATUS, LANGUAGE, CATEGORY }

@Composable
private fun FilterChips(
    state: State,
    presenter: StatsDetailsPresenter,
    onStatChange: (Stats) -> Unit,
    onFiltersChange: (Filters) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val stat = state.stat
    val filters = state.filters
    var dialog by rememberSaveable { mutableStateOf<FilterDialog?>(null) }
    fun open(which: FilterDialog) {
        focusManager.clearFocus()
        dialog = which
    }

    val scrollState = rememberScrollState()
    Row(
        modifier = modifier
            .fadingEdges(scrollState.value, scrollState.maxValue)
            .horizontalScroll(scrollState)
            .padding(end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (filters.isActive) ClearFiltersButton(onClick = onClear)
        Row(
            modifier = Modifier.padding(start = if (filters.isActive) 6.dp else 12.dp, top = 5.dp, bottom = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            StatChip(
                text = stringResource(stat.resourceId),
                icon = R.drawable.ic_query_stats_24dp,
                onClick = { open(FilterDialog.STAT) },
            )
            if (stat !in setOf(Stats.CATEGORY, Stats.READ_DURATION) && presenter.categoriesStats.size > 1) {
                FilterChip(
                    selected = filters.categories,
                    label = stringResource(MR.strings.category),
                    pluralRes = MR.plurals.category_plural,
                    icon = R.drawable.ic_label_outline_24dp,
                    name = { it.name },
                    onClick = { open(FilterDialog.CATEGORY) },
                    onClear = { onFiltersChange(filters.copy(categories = emptySet())) },
                )
            }
            if (stat !in setOf(Stats.LANGUAGE, Stats.SOURCE, Stats.READ_DURATION) && filters.languages.isEmpty()) {
                FilterChip(
                    selected = filters.sources,
                    label = stringResource(MR.strings.source),
                    pluralRes = MR.plurals._sources,
                    icon = null,
                    name = { it.nameBasedOnEnabledLanguages(presenter.enabledLanguages, presenter.extensionManager) },
                    onClick = { open(FilterDialog.SOURCE) },
                    onClear = { onFiltersChange(filters.copy(sources = emptySet())) },
                )
            }
            if (stat !in setOf(Stats.STATUS, Stats.READ_DURATION)) {
                FilterChip(
                    selected = filters.statuses,
                    label = stringResource(MR.strings.status),
                    pluralRes = MR.plurals._statuses,
                    icon = R.drawable.ic_progress_clock_24dp,
                    name = { it },
                    onClick = { open(FilterDialog.STATUS) },
                    onClear = { onFiltersChange(filters.copy(statuses = emptySet())) },
                )
            }
            if (stat !in setOf(Stats.SERIES_TYPE, Stats.READ_DURATION)) {
                FilterChip(
                    selected = filters.seriesTypes,
                    label = stringResource(MR.strings.series_type),
                    pluralRes = MR.plurals._series_types,
                    icon = R.drawable.ic_style_24dp,
                    name = { it },
                    onClick = { open(FilterDialog.SERIES_TYPE) },
                    onClear = { onFiltersChange(filters.copy(seriesTypes = emptySet())) },
                )
            }
            if (stat !in setOf(Stats.LANGUAGE, Stats.READ_DURATION) &&
                (stat == Stats.SOURCE || filters.sources.isEmpty())
            ) {
                FilterChip(
                    selected = filters.languages,
                    label = stringResource(MR.strings.language),
                    pluralRes = MR.plurals._languages,
                    icon = R.drawable.ic_translate_24dp,
                    name = { it },
                    onClick = { open(FilterDialog.LANGUAGE) },
                    onClear = { onFiltersChange(filters.copy(languages = emptySet())) },
                )
            }
        }
    }

    val dismiss = { dialog = null }
    when (dialog) {
        FilterDialog.STAT -> SingleChoiceDialog(
            title = stringResource(MR.strings.stat),
            value = stat,
            entries = Stats.entries.associateWith { stringResource(it.resourceId) },
            onValueChange = { if (it != stat) onStatChange(it) },
            onDismissRequest = dismiss,
        )

        FilterDialog.SERIES_TYPE -> MultiChoiceDialog(
            title = stringResource(MR.strings.series_type),
            values = filters.seriesTypes,
            entries = presenter.seriesTypeStats.associateWith { it },
            onValuesChange = { onFiltersChange(filters.copy(seriesTypes = it)) },
            onDismissRequest = dismiss,
        )

        FilterDialog.SOURCE -> MultiChoiceDialog(
            title = stringResource(MR.strings.source),
            values = filters.sources,
            entries = presenter.sources.associateWith {
                it.nameBasedOnEnabledLanguages(presenter.enabledLanguages, presenter.extensionManager)
            },
            onValuesChange = { onFiltersChange(filters.copy(sources = it)) },
            onDismissRequest = dismiss,
        )

        FilterDialog.STATUS -> MultiChoiceDialog(
            title = stringResource(MR.strings.status),
            values = filters.statuses,
            entries = presenter.statusStats.associateWith { it },
            onValuesChange = { onFiltersChange(filters.copy(statuses = it)) },
            onDismissRequest = dismiss,
        )

        FilterDialog.LANGUAGE -> MultiChoiceDialog(
            title = stringResource(MR.strings.language),
            values = filters.languages,
            entries = presenter.languagesStats.values.associateWith { it },
            onValuesChange = { onFiltersChange(filters.copy(languages = it)) },
            onDismissRequest = dismiss,
        )

        FilterDialog.CATEGORY -> MultiChoiceDialog(
            title = stringResource(MR.strings.category),
            values = filters.categories,
            entries = presenter.categoriesStats.associateWith { it.name },
            onValuesChange = { onFiltersChange(filters.copy(categories = it)) },
            onDismissRequest = dismiss,
        )

        null -> {}
    }
}

/** Counterpart of the horizontal fading edge of the View framework. */
private fun Modifier.fadingEdges(scroll: Int, maxScroll: Int): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val length = 20.dp.toPx()
        val start = length * (scroll / length).coerceAtMost(1f)
        val end = length * ((maxScroll - scroll) / length).coerceAtMost(1f)
        if (start > 0f) {
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), endX = start),
                size = Size(start, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
        if (end > 0f) {
            val x = size.width - end
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = x, endX = size.width),
                topLeft = Offset(x, 0f),
                size = Size(end, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }

@Composable
private fun ClearFiltersButton(onClick: () -> Unit) {
    val color = colorResource(R.color.gray_button)
    ToolTipButton(
        toolTipLabel = stringResource(MR.strings.clear_filters),
        modifier = Modifier
            .size(56.dp)
            .drawBehind { drawCircle(color, radius = 15.5.dp.toPx(), style = Stroke(1.dp.toPx())) },
        painter = painterResource(R.drawable.ic_close_24dp),
        enabledTint = color,
        buttonClicked = onClick,
    )
}

@Composable
private fun <T> FilterChip(
    selected: Set<T>,
    label: String,
    pluralRes: PluralsResource,
    icon: Int?,
    name: (T) -> String,
    onClick: () -> Unit,
    onClear: () -> Unit,
) {
    StatChip(
        text = when (selected.size) {
            0 -> label
            1 -> name(selected.first())
            else -> pluralStringResource(pluralRes, selected.size, selected.size)
        },
        icon = icon.takeIf { selected.size == 1 },
        onClick = onClick,
        onClear = onClear.takeIf { selected.isNotEmpty() },
    )
}

/** Filled with a clear button when there is something to clear, otherwise outlined with a dropdown arrow. */
@Composable
private fun StatChip(text: String, icon: Int?, onClick: () -> Unit, onClear: (() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (onClear == null) colors.onBackground else colors.surface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (onClear == null) colors.surface else colors.secondary,
        border = BorderStroke(1.dp, colors.secondary),
    ) {
        Row(
            modifier = Modifier
                .height(32.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = contentColor,
                )
            }
            LegacyText(
                text = text,
                modifier = Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.sp),
                color = contentColor,
                maxLines = 1,
                includeFontPadding = false,
            )
            Icon(
                painter = painterResource(
                    if (onClear == null) R.drawable.ic_arrow_drop_down_24dp else R.drawable.ic_close_24dp,
                ),
                contentDescription = onClear?.let {
                    LocalContext.current.getString(R.string.mtrl_chip_close_icon_content_description, text)
                },
                modifier = Modifier
                    .size(18.dp)
                    .clickable(interactionSource = null, indication = null, onClick = onClear ?: onClick),
                tint = contentColor,
            )
        }
    }
}

@Composable
private fun StatCard(
    item: StatsData,
    stat: Stats,
    position: Int,
    totalCount: Int,
    totalRead: Int,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 4.dp, end = 12.dp, bottom = 8.dp),
        shape = RoundedCornerShape(8.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, Color(LocalContext.current.getResourceColor(R.attr.colorOutlineVariant))),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (stat in setOf(Stats.TAG, Stats.SOURCE, Stats.READ_DURATION)) Rank(position + 1)
                StatLogo(item)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                ) {
                    LegacyText(
                        text = item.displayLabel(stat),
                        style = MaterialTheme.typography.labelLarge,
                        color = item.color?.let { Color(it) } ?: colors.onBackground,
                    )
                    if (stat == Stats.READ_DURATION && !item.subLabel.isNullOrBlank()) {
                        LegacyText(
                            text = item.subLabel,
                            modifier = Modifier.padding(top = 5.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = LegacyPreferenceStyle.secondaryTextColor,
                        )
                    }
                }
                StatValue(item, stat)
            }
            if (stat != Stats.READ_DURATION) StatNumbers(item, totalCount, totalRead)
        }
    }
}

@Composable
private fun StatsData.displayLabel(stat: Stats): String {
    val label = label.orEmpty()
    return when {
        stat == Stats.LENGTH -> pluralStringResource(MR.plurals.chapters_plural, id?.toInt() ?: 0, label)
        stat == Stats.SCORE && label.toIntOrNull() != null -> "$label★"
        else -> label
    }.uppercase()
}

@Composable
private fun Rank(rank: Int) {
    Box(
        modifier = Modifier
            .padding(end = 12.dp)
            .background(RankColor, RoundedCornerShape(20.dp))
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val size = maxOf(placeable.width, placeable.height)
                layout(size, size) {
                    placeable.place((size - placeable.width) / 2, (size - placeable.height) / 2)
                }
            }
            .padding(8.dp),
    ) {
        LegacyText(text = String.format(Locale.getDefault(), "%02d.", rank), style = StatsTextStyle, color = Color.Black)
    }
}

@Composable
private fun StatLogo(item: StatsData) {
    val size = with(LocalDensity.current) { 24.sp.toDp() }
    val modifier = Modifier
        .padding(end = 6.dp)
        .size(size)
        .clip(RoundedCornerShape(4.dp))
    if (item.iconRes != null) {
        val background = Color(item.iconBGColor ?: 0)
        Image(
            painter = painterResource(item.iconRes),
            contentDescription = null,
            modifier = modifier
                .background(background)
                .padding(if (background.alpha == 0f) 0.dp else 2.dp),
        )
    } else if (item.icon != null) {
        val bitmap = remember(item.icon) { item.icon.toBitmap().asImageBitmap() }
        Image(bitmap = bitmap, contentDescription = null, modifier = modifier)
    }
}

@Composable
private fun StatValue(item: StatsData, stat: Stats) {
    val text = when (stat) {
        Stats.SCORE -> null
        Stats.READ_DURATION -> item.readDuration.getReadDuration(stringResource(MR.strings.none))
        else -> item.meanScore?.roundToTwoDecimal()?.toString()
    } ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        LegacyText(
            text = text,
            style = TextStyle(fontSize = 16.sp),
            color = MaterialTheme.colorScheme.onBackground,
            includeFontPadding = false,
        )
        if (stat != Stats.READ_DURATION) {
            Icon(
                painter = painterResource(R.drawable.ic_star_12dp),
                contentDescription = stringResource(MR.strings.mean_tracking_score),
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(14.dp),
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun StatNumbers(item: StatsData, totalCount: Int, totalRead: Int) {
    fun percentage(value: Int, total: Int) = "(${(value.toDouble() / total.coerceAtLeast(1) * 100).roundToTwoDecimal()}%)"
    Row(
        modifier = Modifier.padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NumberColumn(
            label = stringResource(MR.strings.count),
            value = buildAnnotatedString { appendBold(item.count) },
            percentage = percentage(item.count, totalCount),
            modifier = Modifier.weight(1f),
        )
        NumberColumn(
            label = stringResource(MR.strings.chapters_read),
            value = buildAnnotatedString {
                appendBold(item.chaptersRead)
                if (item.totalChapters != 0) append(" / ${item.totalChapters}")
            },
            percentage = if (item.chaptersRead == 0) "(0%)" else percentage(item.chaptersRead, totalRead),
            modifier = Modifier.weight(2f),
        )
        NumberColumn(
            label = stringResource(MR.strings.read_duration),
            value = AnnotatedString(item.readDuration.getReadDuration(stringResource(MR.strings.none))),
            modifier = Modifier.weight(1f),
        )
    }
}

private fun AnnotatedString.Builder.appendBold(number: Int) =
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(number.toString()) }

@Composable
private fun NumberColumn(
    label: String,
    value: AnnotatedString,
    modifier: Modifier = Modifier,
    percentage: String? = null,
) {
    val color = MaterialTheme.colorScheme.onBackground
    Column(modifier = modifier) {
        LegacyText(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = LegacyPreferenceStyle.secondaryTextColor,
        )
        LegacyText(text = value, modifier = Modifier.padding(top = 4.dp), style = StatsTextStyle, color = color)
        if (percentage != null) {
            LegacyText(text = percentage, modifier = Modifier.padding(top = 4.dp), style = StatsTextStyle, color = color)
        }
    }
}
