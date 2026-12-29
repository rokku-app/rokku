package eu.kanade.tachiyomi.ui.more.stats.details

import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.util.Pair
import com.google.android.material.datepicker.MaterialDatePicker
import eu.kanade.tachiyomi.ui.base.controller.BaseComposeController
import eu.kanade.tachiyomi.ui.library.FilteredLibraryController
import eu.kanade.tachiyomi.ui.library.filter.FilterBottomSheet
import eu.kanade.tachiyomi.ui.manga.MangaDetailsController
import eu.kanade.tachiyomi.ui.more.stats.details.StatsDetailsPresenter.Stats
import eu.kanade.tachiyomi.util.system.toLocalCalendar
import eu.kanade.tachiyomi.util.system.toUtcCalendar
import eu.kanade.tachiyomi.util.view.setTitleText
import eu.kanade.tachiyomi.util.view.withFadeTransaction
import yokai.i18n.MR
import yokai.presentation.stats.StatsDetailsScreen
import yokai.util.lang.getString

class StatsDetailsController : BaseComposeController() {

    // These outlive the view, which is gone while the titles of a statistic are on screen.
    private val presenter = StatsDetailsPresenter().also { it.onCreate() }
    private val listState = LazyListState()
    private var query by mutableStateOf<String?>(null)

    @Composable
    override fun ScreenContent() {
        val state by presenter.state.collectAsState()
        StatsDetailsScreen(
            state = state,
            presenter = presenter,
            listState = listState,
            query = query,
            onQueryChange = { query = it },
            onItemClick = ::onItemClicked,
            onPeriodClick = ::pickReadDurationPeriod,
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        presenter.onDestroy()
    }

    fun updateLibrary() = presenter.updateLibrary()

    private fun pickReadDurationPeriod() {
        val activity = activity as? AppCompatActivity ?: return
        val dialog = MaterialDatePicker.Builder.dateRangePicker()
            .setTitleText(MR.strings.read_duration)
            .setSelection(
                Pair(
                    presenter.startDate.timeInMillis.toUtcCalendar()?.timeInMillis,
                    presenter.endDate.timeInMillis.toUtcCalendar()?.timeInMillis,
                ),
            )
            .build()

        dialog.addOnPositiveButtonClickListener { utcMillis ->
            presenter.updateReadDurationPeriod(
                utcMillis.first.toLocalCalendar()?.timeInMillis ?: utcMillis.first,
                utcMillis.second.toLocalCalendar()?.timeInMillis ?: utcMillis.second,
            )
        }
        dialog.show(activity.supportFragmentManager, activity.getString(MR.strings.read_duration))
    }

    private fun onItemClicked(item: StatsDetailsPresenter.StatsData) {
        val id = item.id
        val name = item.label ?: return
        val context = activity ?: return
        val state = presenter.state.value
        val filters = state.filters
        val statuses = filters.statuses.map { presenter.statusStats.indexOf(it) + 1 }.toTypedArray()
        val seriesTypes = filters.seriesTypes.map { presenter.seriesTypeStats.indexOf(it) + 1 }.toTypedArray()
        val languages = filters.languages.mapNotNull { lang ->
            presenter.languagesStats.firstNotNullOfOrNull { if (it.value == lang) it.key else null }
        }.toTypedArray()
        val categories = filters.categories.mapNotNull { it.id }.toTypedArray()
        val sources = filters.sources.map { it.id }.toTypedArray()
        when (val selectedStat = state.stat) {
            Stats.SOURCE, Stats.TAG, Stats.STATUS, Stats.SERIES_TYPE, Stats.SCORE, Stats.START_YEAR, Stats.LANGUAGE, Stats.CATEGORY -> {
                router.pushController(
                    FilteredLibraryController(
                        if (selectedStat == Stats.SCORE) {
                            name + if (name.toIntOrNull() != null) "★" else ""
                        } else {
                            name
                        },
                        filterMangaType = when (selectedStat) {
                            Stats.SERIES_TYPE -> arrayOf(presenter.seriesTypeStats.indexOf(name) + 1)
                            else -> seriesTypes
                        },
                        filterStatus = when (selectedStat) {
                            Stats.STATUS -> arrayOf(presenter.statusStats.indexOf(name) + 1)
                            else -> statuses
                        },
                        filterSources = when (selectedStat) {
                            Stats.SOURCE -> arrayOf(id!!)
                            Stats.LANGUAGE -> emptyArray()
                            else -> sources
                        },
                        filterLanguages = when (selectedStat) {
                            Stats.LANGUAGE -> {
                                val language = presenter.languagesStats.firstNotNullOfOrNull {
                                    if (it.value == name) it.key else null
                                }
                                listOfNotNull(language).toTypedArray()
                            }

                            else -> languages
                        },
                        filterCategories = when (selectedStat) {
                            Stats.CATEGORY -> arrayOf(id!!.toInt())
                            else -> categories
                        },
                        filterTags = if (selectedStat == Stats.TAG) arrayOf(name) else emptyArray(),
                        filterTrackingScore = if (selectedStat == Stats.SCORE) id?.toInt() ?: -1 else 0,
                        filterStartYear = if (selectedStat == Stats.START_YEAR) id?.toInt() ?: -1 else 0,
                    ).withFadeTransaction(),
                )
            }

            Stats.TRACKER -> {
                val serviceName: String? = id?.let {
                    val loggedServices = presenter.trackManager.services.filter { it.isLogged }
                    val service = loggedServices.find { it.id == id } ?: return
                    return@let context.getString(service.nameRes())
                }
                router.pushController(
                    FilteredLibraryController(
                        serviceName ?: name,
                        filterMangaType = seriesTypes,
                        filterStatus = statuses,
                        filterSources = sources,
                        filterLanguages = languages,
                        filterCategories = categories,
                        filterTracked = if (serviceName == null) {
                            FilterBottomSheet.STATE_EXCLUDE
                        } else {
                            FilterBottomSheet.STATE_INCLUDE
                        },
                        filterTrackerName = serviceName,
                    ).withFadeTransaction(),
                )
            }

            Stats.LENGTH -> {
                val range: IntRange = if (name.contains("-")) {
                    val values = name.split("-").map { it.toInt() }
                    IntRange(values.min(), values.max())
                } else if (name.contains("+")) {
                    val values = name.split("+").mapNotNull { it.toIntOrNull() }
                    IntRange(values[0], Int.MAX_VALUE)
                } else {
                    IntRange(name.toInt(), name.toInt())
                }
                router.pushController(
                    FilteredLibraryController(
                        context.getString(MR.plurals.chapters_plural, range.last, name),
                        filterMangaType = seriesTypes,
                        filterStatus = statuses,
                        filterSources = sources,
                        filterLanguages = languages,
                        filterCategories = categories,
                        filterLength = range,
                    ).withFadeTransaction(),
                )
            }

            Stats.READ_DURATION -> {
                id?.let {
                    router.pushController(MangaDetailsController(id).withFadeTransaction())
                }
            }
        }
    }
}
