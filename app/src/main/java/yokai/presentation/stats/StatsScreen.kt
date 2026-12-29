package yokai.presentation.stats

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.icerock.moko.resources.compose.stringResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.core.storage.preference.collectAsState
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.more.stats.StatsHelper
import eu.kanade.tachiyomi.ui.more.stats.StatsPresenter.Stats
import eu.kanade.tachiyomi.util.mapStatus
import eu.kanade.tachiyomi.util.system.roundToTwoDecimal
import uy.kohesive.injekt.injectLazy
import yokai.i18n.MR
import yokai.presentation.AppBarType
import yokai.presentation.component.preference.LegacyPreferenceStyle
import yokai.presentation.component.preference.LegacyText
import yokai.presentation.component.preference.LocalLegacyPreferenceStyle
import yokai.presentation.core.enterAlwaysCollapsedAppBarScrollBehavior
import yokai.presentation.settings.SettingsScaffold
import kotlin.math.roundToInt

/** Look of a TextView without a style. */
internal val StatsTextStyle = TextStyle(fontSize = 14.sp)

@Composable
fun StatsScreen(stats: Stats?, listState: LazyListState, onDetailsClick: () -> Unit) {
    val preferences: PreferencesHelper by injectLazy()
    val useLargeAppBar by remember { preferences.useLargeToolbar() }.collectAsState()

    CompositionLocalProvider(LocalLegacyPreferenceStyle provides true) {
        SettingsScaffold(
            title = stringResource(MR.strings.statistics),
            appBarType = if (useLargeAppBar) AppBarType.LARGE else AppBarType.SMALL,
            appBarScrollBehavior = if (useLargeAppBar) enterAlwaysCollapsedAppBarScrollBehavior(listState) else null,
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(
                    start = 12.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    end = 12.dp,
                    bottom = innerPadding.calculateBottomPadding() + 8.dp,
                ),
            ) {
                if (stats == null || stats.titles > 0) {
                    item {
                        DetailsButton(onClick = onDetailsClick)
                    }
                }
                item { GeneralStats(stats) }
                if (stats == null || stats.titles == 0) return@LazyColumn
                item { StatusDistribution(stats.statuses) }
                if (stats.scores.isNotEmpty()) {
                    item { ScoreDistribution(stats.scores) }
                }
            }
        }
    }
}

@Composable
private fun DetailsButton(onClick: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(vertical = 4.dp)
                .height(32.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier.padding(start = 12.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_brief),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.secondary,
                )
                LegacyText(
                    text = stringResource(MR.strings.view_detailed_statistics),
                    style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.sp),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
private fun GeneralStats(stats: Stats?) {
    Column {
        SectionTitle(stringResource(MR.strings.general))
        Row(modifier = Modifier.padding(bottom = 20.dp)) {
            GeneralStat(stats?.titles, stringResource(MR.strings.titles_in_library))
            GeneralStat(stats?.chapters, stringResource(MR.strings.total_chapters))
            GeneralStat(stats?.readChapters, stringResource(MR.strings.chapters_read))
            val hasScore = stats != null && stats.scores.isNotEmpty()
            GeneralStat(
                value = when {
                    stats == null -> null
                    hasScore -> stats.scores.average().roundToTwoDecimal()
                    else -> stringResource(MR.strings.none)
                },
                label = stringResource(MR.strings.mean_tracking_score),
                icon = if (hasScore) R.drawable.ic_star_12dp else null,
            )
        }
        Row(modifier = Modifier.padding(bottom = 20.dp)) {
            GeneralStat(stats?.trackedTitles, stringResource(MR.strings.tracked_titles))
            GeneralStat(stats?.globalUpdateTitles, stringResource(MR.strings.titles_in_global_update))
            GeneralStat(stats?.downloadedChapters, stringResource(MR.strings.downloaded_chapters))
            GeneralStat(
                value = stats?.readDuration,
                label = stringResource(MR.strings.read_duration),
                tooltip = stringResource(MR.strings.read_duration_info),
            )
        }
        Row(modifier = Modifier.padding(bottom = 28.dp)) {
            GeneralStat(stats?.localTitles, stringResource(MR.strings.local_titles))
            GeneralStat(stats?.tags, stringResource(MR.strings.tags))
            GeneralStat(stats?.sources, stringResource(MR.strings.sources))
            GeneralStat(stats?.trackers, stringResource(MR.strings.trackers))
        }
    }
}

@Composable
private fun RowScope.GeneralStat(value: Any?, label: String, icon: Int? = null, tooltip: String? = null) {
    val content = @Composable { modifier: Modifier ->
        Column(
            modifier = modifier.padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegacyText(
                    text = value?.toString().orEmpty(),
                    style = StatsTextStyle,
                    color = MaterialTheme.colorScheme.secondary,
                )
                if (icon != null) {
                    Icon(
                        painter = painterResource(icon),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            LegacyText(
                text = label,
                modifier = Modifier.padding(top = 4.dp),
                style = StatsTextStyle.copy(textAlign = TextAlign.Center),
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
    if (tooltip == null) {
        content(Modifier.weight(1f))
    } else {
        Box(modifier = Modifier.weight(1f)) {
            TooltipBox(
                positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                tooltip = { PlainTooltip { Text(text = tooltip) } },
                state = rememberTooltipState(),
            ) {
                content(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    LegacyText(
        text = text,
        modifier = Modifier.padding(bottom = 12.dp),
        style = MaterialTheme.typography.labelLarge,
        color = LegacyPreferenceStyle.secondaryTextColor,
    )
}

@Composable
private fun StatusDistribution(statuses: Map<Int, Int>) {
    val context = LocalContext.current
    val entries = remember(statuses) {
        StatsHelper.STATUS_COLOR_MAP.mapNotNull { (status, color) ->
            val count = statuses[status] ?: 0
            if (count == 0 && status in StatsHelper.HIDDEN_WHEN_EMPTY) return@mapNotNull null
            ChartEntry(count.toFloat(), color, context.mapStatus(status))
        }
    }
    Column(modifier = Modifier.padding(bottom = 28.dp)) {
        SectionTitle(stringResource(MR.strings.manga_status_distribution))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatsPieChart(
                entries = entries,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(max = 600.dp)
                    .aspectRatio(1f),
            )
            Column(modifier = Modifier.weight(1f)) {
                entries.forEach { LegendRow(it) }
            }
        }
    }
}

@Composable
private fun LegendRow(entry: ChartEntry) {
    Row(
        modifier = Modifier.padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .background(Color(entry.color), CircleShape),
        )
        LegacyText(
            text = entry.label.orEmpty(),
            modifier = Modifier
                .weight(1f, fill = false)
                .padding(start = 4.dp),
            style = StatsTextStyle,
            color = MaterialTheme.colorScheme.onBackground,
        )
        LegacyText(
            text = entry.value.toInt().toString(),
            modifier = Modifier.padding(start = 12.dp),
            style = StatsTextStyle,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun ScoreDistribution(scores: List<Double>) {
    val entries = remember(scores) {
        val counts = scores.groupingBy { it.roundToInt().coerceIn(1..10) }.eachCount()
        StatsHelper.SCORE_COLOR_LIST.mapIndexed { index, color ->
            ChartEntry(counts[index + 1]?.toFloat() ?: 0f, color)
        }
    }
    Column(modifier = Modifier.padding(bottom = 28.dp)) {
        SectionTitle(stringResource(MR.strings.manga_score_distribution))
        StatsBarChart(
            entries = entries,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
    }
}
