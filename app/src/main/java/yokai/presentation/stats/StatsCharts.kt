package yokai.presentation.stats

import android.content.Context
import android.view.View
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.github.mikephil.charting.charts.BarChart
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.MarkerView
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.ValueFormatter
import com.github.mikephil.charting.highlight.Highlight
import com.github.mikephil.charting.listener.OnChartValueSelectedListener
import com.github.mikephil.charting.utils.MPPointF
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.ui.more.stats.StatsHelper.getReadDuration
import eu.kanade.tachiyomi.util.system.getResourceColor
import java.util.concurrent.TimeUnit
import kotlin.math.ceil

/** @param label only shown on the horizontal axis of [StatsBarChart], which counts the bars when it is null. */
data class ChartEntry(val value: Float, val color: Int, val label: String? = null)

@Composable
fun StatsPieChart(entries: List<ChartEntry>, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            PieChart(context).apply {
                setHoleColor(ContextCompat.getColor(context, android.R.color.transparent))
                setDrawEntryLabels(false)
                setTouchEnabled(false)
                description.isEnabled = false
                legend.isEnabled = false
            }
        },
        modifier = modifier,
        update = { chart ->
            val dataSet = PieDataSet(entries.map { PieEntry(it.value) }, null)
            dataSet.colors = entries.map { it.color }
            chart.data = PieData(dataSet).apply { setDrawValues(false) }
            chart.invalidate()
        },
    )
}

@Composable
fun StatsBarChart(entries: List<ChartEntry>, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            BarChart(context).apply {
                setUp()
                setTouchEnabled(false)
                axisLeft.isEnabled = false
            }
        },
        modifier = modifier,
        update = { chart ->
            val firstBar = if (entries.all { it.label == null }) 1 else 0
            chart.setBars(entries, firstBar)
            chart.xAxis.valueFormatter = formatter { entries.getOrNull(it.toInt() - firstBar)?.label ?: "${it.toInt()}" }
            chart.data.setValueTextColor(chart.context.getResourceColor(R.attr.colorOnBackground))
            chart.data.setValueFormatter(formatter { it.toInt().toString() })
            chart.data.setValueTextSize(10f)
            chart.invalidate()
        },
    )
}

/** Bar chart of read durations in milliseconds, in which a bar can be selected. */
@Composable
fun StatsDurationChart(
    entries: List<ChartEntry>,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        factory = { context ->
            BarChart(context).apply {
                setUp()
                isDragEnabled = false
                isDoubleTapToZoomEnabled = false
                marker = DurationMarker(context).also { it.chartView = this }
                val durationFormatter = formatter { it.toLong().getReadDuration() }
                axisLeft.textColor = context.getResourceColor(R.attr.colorOnBackground)
                axisLeft.axisLineColor = context.getResourceColor(R.attr.colorOnBackground)
                axisLeft.valueFormatter = durationFormatter
            }
        },
        modifier = modifier,
        update = { chart ->
            chart.setBars(entries, firstBar = 0)
            chart.data.setDrawValues(false)
            chart.xAxis.valueFormatter = formatter { entries.getOrNull(it.toInt())?.label.orEmpty() }
            chart.axisLeft.axisMaximum = chart.data.yMax.getRoundedMaxLabel()
            chart.axisLeft.axisMinimum = 0f
            chart.axisLeft.setLabelCount(4, true)
            chart.setOnChartValueSelectedListener(
                object : OnChartValueSelectedListener {
                    override fun onValueSelected(e: Entry, h: Highlight) = onSelect(e.x.toInt())
                    override fun onNothingSelected() = onSelect(null)
                },
            )
            chart.notifyDataSetChanged()
            if (selectedIndex != null) {
                chart.highlightValue(selectedIndex.toFloat(), 0, false)
            } else {
                chart.highlightValues(null)
            }
            chart.invalidate()
        },
    )
}

/** @param points the count of titles by year. */
@Composable
fun StatsLineChart(points: List<Pair<Float, Float>>, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { context ->
            LineChart(context).apply {
                val textColor = context.getResourceColor(R.attr.colorOnBackground)
                description.isEnabled = false
                legend.isEnabled = false
                axisLeft.isEnabled = false
                axisRight.isEnabled = false
                xAxis.setDrawGridLines(false)
                xAxis.position = XAxis.XAxisPosition.BOTTOM
                xAxis.granularity = 1f
                xAxis.textColor = textColor
                xAxis.valueFormatter = formatter { it.toInt().toString() }
            }
        },
        modifier = modifier,
        update = { chart ->
            val color = chart.context.getResourceColor(R.attr.colorOnBackground)
            val dataSet = LineDataSet(points.map { (x, y) -> Entry(x, y) }, null)
            dataSet.color = color
            dataSet.setDrawFilled(true)
            dataSet.fillDrawable = ContextCompat.getDrawable(chart.context, R.drawable.line_chart_fill)
            chart.fitScreen()
            chart.data = LineData(dataSet).apply {
                setValueTextColor(color)
                setValueFormatter(formatter { it.toInt().toString() })
                setValueTextSize(10f)
            }
            chart.invalidate()
        },
    )
}

private fun BarChart.setUp() {
    description.isEnabled = false
    legend.isEnabled = false
    axisRight.isEnabled = false
    xAxis.setDrawGridLines(false)
    xAxis.position = XAxis.XAxisPosition.BOTTOM
    xAxis.textColor = context.getResourceColor(R.attr.colorOnBackground)
}

private fun BarChart.setBars(entries: List<ChartEntry>, firstBar: Int) {
    val dataSet = BarDataSet(
        entries.mapIndexed { index, entry -> BarEntry((index + firstBar).toFloat(), entry.value) },
        null,
    )
    dataSet.colors = entries.map { it.color }
    data = BarData(dataSet).apply { barWidth = 0.6f }
    xAxis.setLabelCount(entries.size, false)
}

private fun formatter(format: (Float) -> String) = object : ValueFormatter() {
    override fun getFormattedValue(value: Float) = format(value)
}

/**
 * Round the rounded max label of the bar chart to avoid weird values
 */
private fun Float.getRoundedMaxLabel(): Float {
    val longValue = toLong()
    val hours = TimeUnit.MILLISECONDS.toHours(longValue) % 24
    val minutes = TimeUnit.MILLISECONDS.toMinutes(longValue) % 60

    val multiple = when {
        hours > 1L -> TimeUnit.MINUTES.toMillis(30)
        minutes >= 15L || hours == 1L -> TimeUnit.MINUTES.toMillis(15)
        else -> TimeUnit.MINUTES.toMillis(3)
    }
    return ceil(this / multiple) * multiple
}

/** Balloon displayed over the selected bar. */
private class DurationMarker(context: Context) : MarkerView(context, R.layout.custom_marker_view) {

    private val markerText: TextView = findViewById<View>(R.id.marker_text) as TextView

    override fun refreshContent(e: Entry, highlight: Highlight) {
        markerText.text = e.y.toLong().getReadDuration()
        super.refreshContent(e, highlight)
    }

    override fun getOffset(): MPPointF = MPPointF((-(width / 2)).toFloat(), (-height).toFloat())
}
