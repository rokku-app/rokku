package eu.kanade.tachiyomi.ui.more.stats

import androidx.compose.runtime.Immutable
import eu.kanade.tachiyomi.data.database.models.LibraryManga
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.data.preference.CANCELLED_STATUSES
import eu.kanade.tachiyomi.data.preference.MANGA_CANCELLED
import eu.kanade.tachiyomi.data.preference.MANGA_HAS_UNREAD
import eu.kanade.tachiyomi.data.preference.MANGA_NON_COMPLETED
import eu.kanade.tachiyomi.data.preference.MANGA_NON_READ
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.track.TrackManager
import eu.kanade.tachiyomi.data.track.TrackService
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.SourceManager
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.base.presenter.BaseCoroutinePresenter
import eu.kanade.tachiyomi.ui.more.stats.StatsHelper.getReadDuration
import eu.kanade.tachiyomi.util.isLocal
import eu.kanade.tachiyomi.util.system.launchIO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.data.DatabaseHandler
import yokai.domain.manga.interactor.GetLibraryManga
import yokai.domain.track.interactor.GetTrack
import yokai.i18n.MR
import yokai.util.lang.getString

/**
 * Presenter of [StatsController].
 */
class StatsPresenter(
    private val prefs: PreferencesHelper = Injekt.get(),
    private val trackManager: TrackManager = Injekt.get(),
    private val downloadManager: DownloadManager = Injekt.get(),
    private val sourceManager: SourceManager = Injekt.get(),
) : BaseCoroutinePresenter<StatsController>() {

    private val _state = MutableStateFlow<Stats?>(null)
    val state = _state.asStateFlow()

    private val handler: DatabaseHandler by injectLazy()
    private val getLibraryManga: GetLibraryManga by injectLazy()
    private val getTrack: GetTrack by injectLazy()

    override fun onCreate() {
        super.onCreate()
        presenterScope.launchIO { _state.value = loadStats() }
    }

    private suspend fun loadStats(): Stats {
        val libraryMangas = getLibraryManga.await()
        val mangas = libraryMangas.distinct()
        val tracks = mangas.map { getTrack.awaitAllByMangaId(it.manga.id) }.filter { it.isNotEmpty() }
        return Stats(
            titles = mangas.size,
            chapters = mangas.sumOf { it.totalChapters },
            readChapters = mangas.sumOf { it.read },
            scores = tracks
                .map { list -> list.filter { it.score > 0 }.mapNotNull { get10PointScore(it) }.average() }
                .filter { it > 0.0 },
            trackedTitles = tracks.size,
            globalUpdateTitles = getGlobalUpdateManga(libraryMangas).size,
            downloadedChapters = mangas.sumOf { downloadManager.getDownloadCount(it.manga) },
            readDuration = getReadDuration(),
            localTitles = mangas.count { it.manga.isLocal() },
            tags = mangas.flatMap { it.manga.genres }.distinctBy { it.uppercase() }.size,
            sources = getSources().size,
            trackers = getLoggedTrackers().size,
            statuses = mangas.groupingBy { it.manga.status }.eachCount(),
        )
    }

    private fun getLoggedTrackers(): List<TrackService> {
        return trackManager.services.filter { it.isLogged }
    }

    private fun getSources(): List<CatalogueSource> {
        val languages = prefs.enabledLanguages().get()
        val hiddenCatalogues = prefs.hiddenSources().get()
        return sourceManager.getCatalogueSources()
            .filter { it.lang in languages }
            .filterNot { it.id.toString() in hiddenCatalogues }
    }

    private fun getGlobalUpdateManga(libraryMangas: List<LibraryManga>): Map<Long?, List<LibraryManga>> {
        val includedCategories = prefs.libraryUpdateCategories().get().map(String::toInt)
        val excludedCategories = prefs.libraryUpdateCategoriesExclude().get().map(String::toInt)
        val restrictions = prefs.libraryUpdateMangaRestriction().get()
        return libraryMangas.groupBy { it.manga.id }
            .filterNot { it.value.any { manga -> manga.category in excludedCategories } }
            .filter { includedCategories.isEmpty() || it.value.any { manga -> manga.category in includedCategories } }
            .filterNot {
                val manga = it.value.first()
                (MANGA_NON_COMPLETED in restrictions && manga.manga.status == SManga.COMPLETED) ||
                    (MANGA_CANCELLED in restrictions && manga.manga.status in CANCELLED_STATUSES) ||
                    (MANGA_HAS_UNREAD in restrictions && manga.unread != 0) ||
                    (MANGA_NON_READ in restrictions && manga.totalChapters > 0 && !manga.hasRead)
            }
    }

    private fun get10PointScore(track: Track): Float? {
        val service = trackManager.getService(track.sync_id)
        return service?.get10PointScore(track.score)
    }

    private suspend fun getReadDuration(): String {
        val chaptersTime = handler.awaitOneOrNull { historyQueries.getTotalReadDuration() }?.sum?.toLong()
        return chaptersTime.getReadDuration(prefs.context.getString(MR.strings.none))
    }

    @Immutable
    data class Stats(
        val titles: Int,
        val chapters: Int,
        val readChapters: Int,
        val scores: List<Double>,
        val trackedTitles: Int,
        val globalUpdateTitles: Int,
        val downloadedChapters: Int,
        val readDuration: String,
        val localTitles: Int,
        val tags: Int,
        val sources: Int,
        val trackers: Int,
        val statuses: Map<Int, Int>,
    )
}
