package eu.kanade.tachiyomi.ui.more.stats.details

import android.graphics.drawable.Drawable
import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable
import dev.icerock.moko.resources.StringResource
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.database.models.LibraryManga
import eu.kanade.tachiyomi.data.database.models.MangaChapterHistory
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.database.models.seriesType
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.track.TrackManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.source.LocalSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.icon
import eu.kanade.tachiyomi.source.nameBasedOnEnabledLanguages
import eu.kanade.tachiyomi.ui.base.presenter.BaseCoroutinePresenter
import eu.kanade.tachiyomi.ui.more.stats.StatsHelper
import eu.kanade.tachiyomi.util.isLocal
import eu.kanade.tachiyomi.util.mapSeriesType
import eu.kanade.tachiyomi.util.mapStatus
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.roundToTwoDecimal
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.data.DatabaseHandler
import yokai.domain.category.interactor.GetCategories
import yokai.domain.chapter.interactor.GetChapter
import yokai.domain.history.interactor.GetHistory
import yokai.domain.manga.interactor.GetLibraryManga
import yokai.domain.track.interactor.GetTrack
import yokai.i18n.MR
import yokai.util.lang.getString
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

class StatsDetailsPresenter(
    private val prefs: PreferencesHelper = Injekt.get(),
    val trackManager: TrackManager = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
) : BaseCoroutinePresenter<StatsDetailsController>() {
    private val handler: DatabaseHandler by injectLazy()
    private val getCategories: GetCategories by injectLazy()
    private val getChapter: GetChapter by injectLazy()
    private val getLibraryManga: GetLibraryManga by injectLazy()
    private val getTrack: GetTrack by injectLazy()
    private val getHistory: GetHistory by injectLazy()

    private val context = prefs.context
    var libraryMangas = runBlocking { getLibrary() }
        set(value) {
            field = value
            mangasDistinct = field.distinct()
        }
    private var mangasDistinct = libraryMangas.distinct()
    val sources = getEnabledSources()
    val extensionManager by injectLazy<ExtensionManager>()
    val enabledLanguages = prefs.enabledLanguages().get()

    private val _state = MutableStateFlow(State())
    val state = _state.asStateFlow()

    private var loadJob: Job? = null

    private val selectedStat get() = state.value.stat
    private val selectedSeriesType get() = state.value.filters.seriesTypes
    private val selectedSource get() = state.value.filters.sources
    private val selectedStatus get() = state.value.filters.statuses
    private val selectedLanguage get() = state.value.filters.languages
    private val selectedCategory get() = state.value.filters.categories

    var startDate: Calendar = Calendar.getInstance().apply {
        set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
        set(Calendar.HOUR_OF_DAY, 0)
        clear(Calendar.MINUTE)
        clear(Calendar.SECOND)
        clear(Calendar.MILLISECOND)
    }
    var endDate: Calendar = Calendar.getInstance().apply {
        timeInMillis = startDate.timeInMillis - 1
        add(Calendar.WEEK_OF_YEAR, 1)
    }
    private var daysRange = getDaysRange()
    val seriesTypeStats by lazy {
        arrayOf(
            context.getString(MR.strings.manga),
            context.getString(MR.strings.manhwa),
            context.getString(MR.strings.manhua),
            context.getString(MR.strings.comic),
            context.getString(MR.strings.webtoon),
        )
    }
    val statusStats by lazy {
        arrayOf(
            context.getString(MR.strings.ongoing),
            context.getString(MR.strings.completed),
            context.getString(MR.strings.licensed),
            context.getString(MR.strings.publishing_finished),
            context.getString(MR.strings.cancelled),
            context.getString(MR.strings.on_hiatus),
            context.getString(MR.strings.dropped),
            context.getString(MR.strings.upcoming),
        )
    }
    private val defaultCategory by lazy {
        if (libraryMangas.any { it.category == 0 }) arrayOf(Category.createDefault(context)) else emptyArray()
    }
    val categoriesStats by lazy { defaultCategory + getCategories().toTypedArray() }
    val languagesStats by lazy {
        prefs.enabledLanguages().get()
            .associateWith { lang -> LocaleHelper.getSourceDisplayName(lang, context) }
            .toSortedMap()
    }
    private val pieColorList = StatsHelper.PIE_CHART_COLOR_LIST

    override fun onCreate() {
        super.onCreate()
        load()
    }

    fun selectStat(stat: Stats) {
        _state.update { it.copy(stat = stat, selectedDay = null, result = null) }
        load()
    }

    fun setFilters(filters: Filters) {
        _state.update { it.copy(filters = filters) }
        load()
    }

    fun sortBy(sort: StatsSort) {
        _state.update { state ->
            state.copy(sort = sort, result = state.result?.let { it.copy(stats = it.stats.sortedBy(sort)) })
        }
    }

    fun selectDay(index: Int?) = _state.update { it.copy(selectedDay = index) }

    /** Goes to the next or previous day when there is one selected, or to the next or previous period. */
    fun moveReadDuration(step: Int) {
        val day = state.value.selectedDay
        val days = state.value.result?.days?.indices ?: return
        if (day != null && day + step in days) {
            selectDay(day + step)
            return
        }
        startDate = startDate.plusDays(step * daysRange.toInt())
        endDate = endDate.plusDays(step * daysRange.toInt())
        _state.update { it.copy(selectedDay = day?.let { if (step > 0) days.first else days.last }) }
        load()
    }

    /**
     * Get the data of the selected stat
     */
    private fun load() {
        loadJob?.cancel()
        _state.update { it.copy(isLoading = true) }
        loadJob = presenterScope.launchIO {
            val result = when (selectedStat) {
                Stats.SERIES_TYPE -> Result(setupSeriesType())
                Stats.STATUS -> Result(setupStatus())
                Stats.SCORE -> Result(setupScores())
                Stats.LANGUAGE -> Result(setupLanguages())
                Stats.LENGTH -> Result(setupLength())
                Stats.TRACKER -> Result(setupTrackers())
                Stats.SOURCE -> Result(setupSources())
                Stats.CATEGORY -> Result(setupCategories())
                Stats.TAG -> Result(setupTags())
                Stats.START_YEAR -> Result(setupStartYear())
                Stats.READ_DURATION -> setupReadDuration()
            }
            ensureActive()
            _state.update {
                it.copy(
                    isLoading = false,
                    selectedDay = it.selectedDay.takeIf { result.stats.isNotEmpty() },
                    result = if (it.stat in STATS_WITHOUT_SORT) {
                        result
                    } else {
                        result.copy(stats = result.stats.sortedBy(it.sort))
                    },
                )
            }
        }
    }

    private suspend fun setupSeriesType(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        val libraryFormat = mangasDistinct.filterByChip().groupBy { it.manga.seriesType() }

        libraryFormat.forEach { (seriesType, mangaList) ->
            stats.add(
                StatsData(
                    color = pieColorList[stats.size],
                    count = mangaList.count(),
                    meanScore = mangaList.getMeanScoreRounded(),
                    chaptersRead = mangaList.sumOf { it.read },
                    totalChapters = mangaList.sumOf { it.totalChapters },
                    label = context.mapSeriesType(seriesType),
                    readDuration = mangaList.getReadDuration(),
                ),
            )
        }
        return stats
    }

    private suspend fun setupStatus(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        val libraryFormat = mangasDistinct.filterByChip().groupBy { it.manga.status }

        libraryFormat.forEach { (status, mangaList) ->
            stats.add(
                StatsData(
                    color = StatsHelper.STATUS_COLOR_MAP[status],
                    count = mangaList.count(),
                    meanScore = mangaList.getMeanScoreRounded(),
                    chaptersRead = mangaList.sumOf { it.read },
                    totalChapters = mangaList.sumOf { it.totalChapters },
                    label = context.mapStatus(status),
                    readDuration = mangaList.getReadDuration(),
                ),
            )
        }
        return stats
    }

    private suspend fun setupScores(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        val libraryFormat = mangasDistinct.filterByChip().groupBy { it.getMeanScoreToInt() }
        val scoreMap = StatsHelper.SCORE_COLOR_MAP.plus(null to pieColorList[1])

        scoreMap.forEach { (score, color) ->
            val mangaList = libraryFormat[score]
            stats.add(
                StatsData(
                    color = color,
                    count = mangaList?.count() ?: 0,
                    meanScore = score?.toDouble() ?: 0.0,
                    chaptersRead = mangaList?.sumOf { it.read } ?: 0,
                    totalChapters = mangaList?.sumOf { it.totalChapters } ?: 0,
                    label = score?.toString() ?: context.getString(MR.strings.not_rated),
                    readDuration = mangaList?.getReadDuration() ?: 0L,
                    id = score?.toLong(),
                ),
            )
        }
        return stats
    }

    private suspend fun setupLanguages(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        val libraryFormat = mangasDistinct.filterByChip().groupBy { it.getLanguage() }

        libraryFormat.forEach { (language, mangaList) ->
            stats.add(
                StatsData(
                    color = pieColorList[stats.size % 12],
                    count = mangaList.count(),
                    meanScore = mangaList.getMeanScoreRounded(),
                    chaptersRead = mangaList.sumOf { it.read },
                    totalChapters = mangaList.sumOf { it.totalChapters },
                    label = language,
                    readDuration = mangaList.getReadDuration(),
                ),
            )
        }
        return stats
    }

    private suspend fun setupLength(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        var mangaFiltered = mangasDistinct.filterByChip()
        StatsHelper.STATS_LENGTH.forEach { range ->
            val (min, max) = range.first to range.last.takeIf { it != Int.MAX_VALUE }
            val (match, unmatch) = mangaFiltered.partition { it.totalChapters in range }
            mangaFiltered = unmatch
            stats.add(
                StatsData(
                    color = StatsHelper.SCORE_COLOR_LIST[stats.size],
                    count = match.count(),
                    meanScore = match.getMeanScoreRounded(),
                    chaptersRead = match.sumOf { it.read },
                    totalChapters = match.sumOf { it.totalChapters },
                    label = if (min == max) {
                        min.toString()
                    } else {
                        listOf(min.toString(), max?.toString()).joinToString("-")
                            .replace("-null", "+")
                    },
                    readDuration = match.getReadDuration(),
                    id = range.last.toLong(),
                ),
            )
        }
        return stats
    }

    private suspend fun setupTrackers(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        val libraryFormat = mangasDistinct.filterByChip()
            .map { it to getTracks(it.manga).ifEmpty { listOf(null) } }
            .flatMap { it.second.map { track -> it.first to track } }
        val loggedServices = trackManager.services.filter { it.isLogged }

        val serviceWithTrackedManga = libraryFormat.groupBy { it.second?.sync_id }

        serviceWithTrackedManga.forEach { (serviceId, mangaAndTrack) ->
            val service = loggedServices.find { it.id == serviceId }
            val label = context.getString(service?.nameRes() ?: MR.strings.not_tracked)
            stats.add(
                StatsData(
                    color = service?.getTrackerColor() ?: pieColorList.first(),
                    count = mangaAndTrack.count(),
                    meanScore = mangaAndTrack.map { it.second }.getMeanScoreByTracker()?.roundToTwoDecimal(),
                    chaptersRead = mangaAndTrack.sumOf { it.first.read },
                    totalChapters = mangaAndTrack.sumOf { it.first.totalChapters },
                    label = label,
                    iconRes = service?.getLogo(),
                    iconBGColor = service?.getLogoColor(),
                    readDuration = mangaAndTrack.map { it.first }.getReadDuration(),
                    id = service?.id,
                ),
            )
        }
        return stats
    }

    private suspend fun setupSources(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        val libraryFormat = mangasDistinct.filterByChip().groupBy { it.manga.source }

        libraryFormat.forEach { (sourceId, mangaList) ->
            val source = sourceManager.getOrStub(sourceId)
            stats.add(
                StatsData(
                    color = pieColorList[1],
                    count = mangaList.count(),
                    meanScore = mangaList.getMeanScoreRounded(),
                    chaptersRead = mangaList.sumOf { it.read },
                    totalChapters = mangaList.sumOf { it.totalChapters },
                    label = source.nameBasedOnEnabledLanguages(enabledLanguages, extensionManager),
                    icon = source.icon(),
                    readDuration = mangaList.getReadDuration(),
                    id = sourceId,
                ),
            )
        }
        return stats
    }

    private suspend fun setupCategories(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        val libraryFormat = libraryMangas.filterByChip().groupBy { it.category }
        val categories = getCategories()

        libraryFormat.forEach { (category, mangaList) ->
            val label = categories.find { it.id == category }?.name ?: context.getString(MR.strings.default_value)
            stats.add(
                StatsData(
                    color = pieColorList[stats.size % pieColorList.size],
                    count = mangaList.count(),
                    meanScore = mangaList.getMeanScoreRounded(),
                    chaptersRead = mangaList.sumOf { it.read },
                    totalChapters = mangaList.sumOf { it.totalChapters },
                    label = label,
                    readDuration = mangaList.getReadDuration(),
                    id = category.toLong(),
                ),
            )
        }
        return stats
    }

    private suspend fun setupTags(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        val mangaFiltered = mangasDistinct.filterByChip()
        val tags = mangaFiltered.flatMap { it.manga.getTags() }.distinctBy { it.uppercase() }
        val libraryFormat = tags.map { tag ->
            tag to mangaFiltered.filter {
                it.manga.getTags().any { mangaTag -> mangaTag.equals(tag, true) }
            }
        }

        libraryFormat.forEach { (tag, mangaList) ->
            stats.add(
                StatsData(
                    color = pieColorList[1],
                    count = mangaList.count(),
                    meanScore = mangaList.getMeanScoreRounded(),
                    chaptersRead = mangaList.sumOf { it.read },
                    totalChapters = mangaList.sumOf { it.totalChapters },
                    label = tag,
                    readDuration = mangaList.getReadDuration(),
                ),
            )
        }
        return stats.sortedBy(state.value.sort).take(100)
    }

    private suspend fun setupStartYear(): List<StatsData> {
        val stats = ArrayList<StatsData>()
        val libraryFormat = mangasDistinct.filterByChip().groupBy { it.getStartYear() }

        libraryFormat.forEach { (year, mangaList) ->
            stats.add(
                StatsData(
                    color = if (year == null) pieColorList[0] else pieColorList[1],
                    count = mangaList.count(),
                    meanScore = mangaList.getMeanScoreRounded(),
                    chaptersRead = mangaList.sumOf { it.read },
                    totalChapters = mangaList.sumOf { it.totalChapters },
                    label = year?.toString() ?: context.getString(MR.strings.not_started),
                    readDuration = mangaList.getReadDuration(),
                    id = year?.toLong(),
                ),
            )
        }
        return stats
    }

    private suspend fun setupReadDuration(): Result {
        val historyByDay = getMangaHistoryGroupedByDay()
        val showLabels = historyByDay.size <= 14
        val days = historyByDay.map { (day, history) ->
            Day(
                date = convertCalendarToLongString(day),
                label = if (showLabels) getCalendarShortDay(day) else "",
                stats = history.toReadDurationStats(),
            )
        }
        return Result(
            stats = historyByDay.values.flatten().toReadDurationStats(),
            days = days,
            period = getPeriodString(),
        )
    }

    private fun List<MangaChapterHistory>.toReadDurationStats(): List<StatsData> {
        return groupBy { it.manga }
            .map { (manga, history) ->
                StatsData(
                    color = pieColorList[1],
                    count = 1,
                    label = manga.title,
                    subLabel = sources.find { it.id == manga.source }?.toString(),
                    readDuration = history.sumOf { it.history.time_read },
                    id = manga.id,
                )
            }
            .sortedByDescending { it.readDuration }
    }

    /**
     * Filter the stat data according to the chips selected
     */
    private fun List<LibraryManga>.filterByChip(): List<LibraryManga> {
        return this.filterByCategory(selectedStat == Stats.CATEGORY)
            .filterBySeriesType(selectedStat == Stats.SERIES_TYPE)
            .filterByStatus(selectedStat == Stats.STATUS)
            .filterByLanguage(
                selectedStat == Stats.LANGUAGE || (selectedStat != Stats.SOURCE && selectedSource.isNotEmpty()),
            )
            .filterBySource(selectedStat in listOf(Stats.SOURCE, Stats.LANGUAGE) || selectedLanguage.isNotEmpty())
    }

    private fun List<LibraryManga>.filterBySeriesType(noFilter: Boolean = false): List<LibraryManga> {
        return if (noFilter || selectedSeriesType.isEmpty()) {
            this
        } else {
            filter { manga ->
                context.mapSeriesType(manga.manga.seriesType()) in selectedSeriesType
            }
        }
    }

    private fun List<LibraryManga>.filterByStatus(noFilter: Boolean = false): List<LibraryManga> {
        return if (noFilter || selectedStatus.isEmpty()) {
            this
        } else {
            filter { manga ->
                context.mapStatus(manga.manga.status) in selectedStatus
            }
        }
    }

    private fun List<LibraryManga>.filterByLanguage(noFilter: Boolean = false): List<LibraryManga> {
        return if (noFilter || selectedLanguage.isEmpty()) {
            this
        } else {
            filter { manga ->
                manga.getLanguage() in selectedLanguage
            }
        }
    }

    private fun List<LibraryManga>.filterBySource(noFilter: Boolean = false): List<LibraryManga> {
        return if (noFilter || selectedSource.isEmpty()) {
            this
        } else {
            filter { manga ->
                manga.manga.source in selectedSource.map { it.id }
            }
        }
    }

    private fun List<LibraryManga>.filterByCategory(noFilter: Boolean = false): List<LibraryManga> {
        return if (noFilter || selectedCategory.isEmpty()) {
            this
        } else {
            libraryMangas.filter { manga ->
                manga.category in selectedCategory.map { it.id }
            }.distinct()
        }
    }

    private fun List<StatsData>.sortedBy(sort: StatsSort): List<StatsData> = sortedWith(
        when (sort) {
            StatsSort.COUNT_DESC ->
                compareByDescending<StatsData> { it.count }.thenByDescending { it.chaptersRead }
                    .thenByDescending { it.meanScore }

            StatsSort.MEAN_SCORE_DESC ->
                compareByDescending<StatsData> { it.meanScore }.thenByDescending { it.count }
                    .thenByDescending { it.chaptersRead }

            StatsSort.PROGRESS_DESC ->
                compareByDescending<StatsData> { it.chaptersRead }.thenByDescending { it.count }
                    .thenByDescending { it.meanScore }
        },
    )

    private fun Manga.getTags(): List<String> {
        return genres
    }

    /**
     * Get language name of a manga
     */
    private fun LibraryManga.getLanguage(): String {
        val code = if (manga.isLocal()) {
            LocalSource.getMangaLang(this.manga)
        } else {
            sourceManager.get(manga.source)?.lang
        } ?: return context.getString(MR.strings.unknown)
        return LocaleHelper.getLocalizedDisplayName(code)
    }

    /**
     * Get mean score rounded to two decimal of a list of manga
     */
    private suspend fun List<LibraryManga>.getMeanScoreRounded(): Double? {
        val mangaTracks = this.map { it to getTracks(it.manga) }
        val scoresList = mangaTracks.filter { it.second.isNotEmpty() }
            .mapNotNull { it.second.getMeanScoreByTracker() }
        return if (scoresList.isEmpty()) null else scoresList.average().roundToTwoDecimal()
    }

    /**
     * Get mean score rounded to int of a single manga
     */
    private suspend fun LibraryManga.getMeanScoreToInt(): Int? {
        val mangaTracks = getTracks(this.manga)
        val scoresList = mangaTracks.filter { it.score > 0 }
            .mapNotNull { it.get10PointScore() }
        return if (scoresList.isEmpty()) null else scoresList.average().roundToInt().coerceIn(1..10)
    }

    /**
     * Get mean score of a tracker
     */
    private fun List<Track?>.getMeanScoreByTracker(): Double? {
        val scoresList = this.filter { (it?.score ?: 0f) > 0 }
            .mapNotNull { it?.get10PointScore() }
        return if (scoresList.isEmpty()) null else scoresList.average()
    }

    /**
     * Convert the score to a 10 point score
     */
    private fun Track.get10PointScore(): Float? {
        val service = trackManager.getService(this.sync_id)
        return service?.get10PointScore(this.score)
    }

    private suspend fun LibraryManga.getStartYear(): Int? {
        if (getChapter.awaitAll(manga.id!!, false).any { it.read }) {
            val chapters = getHistory.awaitAllByMangaId(manga.id!!).filter { it.last_read > 0 }
            val date = chapters.minOfOrNull { it.last_read } ?: return null
            val cal = Calendar.getInstance().apply { timeInMillis = date }
            return if (date <= 0L) null else cal.get(Calendar.YEAR)
        }
        return null
    }

    private fun getEnabledSources(): List<Source> {
        return mangasDistinct.mapNotNull { sourceManager.get(it.manga.source) }
            .distinct().sortedBy { it.name }
    }

    private suspend fun getTracks(manga: Manga): MutableList<Track> {
        return getTrack.awaitAllByMangaId(manga.id).toMutableList()
    }

    fun updateLibrary() {
        presenterScope.launch {
            libraryMangas = getLibrary()
            load()
        }
    }

    private suspend fun getLibrary(): MutableList<LibraryManga> {
        return getLibraryManga.await().toMutableList()
    }

    private fun getCategories(): MutableList<Category> {
        return runBlocking { getCategories.await() }.toMutableList()
    }

    private suspend fun List<LibraryManga>.getReadDuration(): Long {
        return sumOf { manga -> getHistory.awaitAllByMangaId(manga.manga.id!!).sumOf { it.time_read } }
    }

    /**
     * Get the manga and history grouped by day during the selected period
     */
    private suspend fun getMangaHistoryGroupedByDay(): Map<Calendar, List<MangaChapterHistory>> {
        val history = handler.awaitList {
            historyQueries.getPerPeriod(startDate.timeInMillis, endDate.timeInMillis, MangaChapterHistory::mapper)
        }
        val calendar = Calendar.getInstance().apply {
            timeInMillis = startDate.timeInMillis
        }

        return (0 until daysRange).associate { _ ->
            Calendar.getInstance().apply { timeInMillis = calendar.timeInMillis } to history.filter {
                val calH = Calendar.getInstance().apply { timeInMillis = it.history.last_read }
                calH.get(Calendar.DAY_OF_YEAR) == calendar.get(Calendar.DAY_OF_YEAR) &&
                    calH.get(Calendar.YEAR) == calendar.get(Calendar.YEAR)
            }.also { calendar.add(Calendar.DAY_OF_WEEK, 1) }
        }
    }

    private fun getCalendarShortDay(calendar: Calendar): String {
        return calendar.getDisplayName(Calendar.DAY_OF_WEEK, Calendar.SHORT, Locale.getDefault())
            ?: context.getString(MR.strings.unknown)
    }

    private fun Calendar.plusDays(days: Int): Calendar =
        (clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, days) }

    private fun getDaysRange(): Long {
        return TimeUnit.MILLISECONDS.toDays(endDate.timeInMillis - startDate.timeInMillis) + 1
    }

    /**
     * Update the start date and end date according to time selected
     */
    fun updateReadDurationPeriod(startMillis: Long, endMillis: Long) {
        startDate = Calendar.getInstance().apply {
            timeInMillis = startMillis
            set(Calendar.HOUR_OF_DAY, 0)
            clear(Calendar.MINUTE)
            clear(Calendar.SECOND)
            clear(Calendar.MILLISECOND)
        }
        endDate = Calendar.getInstance().apply {
            timeInMillis = endMillis
            set(Calendar.HOUR_OF_DAY, 0)
            clear(Calendar.MINUTE)
            clear(Calendar.SECOND)
            clear(Calendar.MILLISECOND)
            add(Calendar.DAY_OF_YEAR, 1)
            timeInMillis -= 1
        }
        daysRange = getDaysRange()
        selectDay(null)
        load()
    }

    private fun convertCalendarToLongString(calendar: Calendar): String {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val showYear = calendar.get(Calendar.YEAR) != currentYear
        val flagYear = if (showYear) DateUtils.FORMAT_ABBREV_MONTH else 0
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or flagYear
        return DateUtils.formatDateTime(context, calendar.timeInMillis, flags)
    }

    private fun convertCalendarToString(calendar: Calendar, showYear: Boolean): String {
        val flagYear = if (showYear) DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_YEAR else 0
        val flags = DateUtils.FORMAT_SHOW_DATE or flagYear
        return DateUtils.formatDateTime(context, calendar.timeInMillis, flags)
    }

    private fun getPeriodString(): String {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        val showYear = listOf(startDate, endDate).any { it.get(Calendar.YEAR) != currentYear }
        val startDateString = convertCalendarToString(startDate, showYear)
        val endDateString = convertCalendarToString(endDate, showYear)
        return "$startDateString - $endDateString"
    }

    enum class Stats(val resourceId: StringResource) {
        SERIES_TYPE(MR.strings.series_type),
        STATUS(MR.strings.status),
        READ_DURATION(MR.strings.read_duration),
        SCORE(MR.strings.score),
        LENGTH(MR.strings.length),
        LANGUAGE(MR.strings.language),
        SOURCE(MR.strings.source),
        TRACKER(MR.strings.tracker),
        CATEGORY(MR.strings.category),
        TAG(MR.strings.tag),
        START_YEAR(MR.strings.start_year),
    }

    enum class StatsSort(val resourceId: StringResource) {
        COUNT_DESC(MR.strings.most_entries),
        PROGRESS_DESC(MR.strings.chapters_read),
        MEAN_SCORE_DESC(MR.strings.mean_tracking_score),
    }

    @Immutable
    data class State(
        val stat: Stats = Stats.SERIES_TYPE,
        val sort: StatsSort = StatsSort.COUNT_DESC,
        val filters: Filters = Filters(),
        val selectedDay: Int? = null,
        val result: Result? = null,
        val isLoading: Boolean = true,
    ) {
        val day: Day? get() = selectedDay?.let { result?.days?.getOrNull(it) }
    }

    @Immutable
    data class Filters(
        val seriesTypes: Set<String> = emptySet(),
        val sources: Set<Source> = emptySet(),
        val statuses: Set<String> = emptySet(),
        val languages: Set<String> = emptySet(),
        val categories: Set<Category> = emptySet(),
    ) {
        val isActive: Boolean
            get() = listOf(seriesTypes, sources, statuses, languages, categories).any { it.isNotEmpty() }
    }

    /** [days] and [period] are only filled in for [Stats.READ_DURATION]. */
    @Immutable
    data class Result(
        val stats: List<StatsData>,
        val days: List<Day> = emptyList(),
        val period: String = "",
    )

    @Immutable
    data class Day(val date: String, val label: String, val stats: List<StatsData>)

    @Immutable
    class StatsData(
        val color: Int? = null,
        val count: Int = 0,
        val meanScore: Double? = null,
        val chaptersRead: Int = 0,
        val totalChapters: Int = 0,
        val label: String? = null,
        @DrawableRes
        val iconRes: Int? = null,
        val iconBGColor: Int? = null,
        val icon: Drawable? = null,
        val subLabel: String? = null,
        val readDuration: Long = 0,
        val id: Long? = null,
    )

    companion object {
        val STATS_WITHOUT_SORT = setOf(Stats.SCORE, Stats.LENGTH, Stats.START_YEAR, Stats.READ_DURATION)
    }
}
