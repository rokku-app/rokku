package eu.kanade.tachiyomi.ui.migration.manga.process

import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.database.models.History
import eu.kanade.tachiyomi.data.database.models.updateCoverLastModified
import eu.kanade.tachiyomi.data.library.CustomMangaManager
import eu.kanade.tachiyomi.data.track.EnhancedTrackService
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.ui.migration.MigrationFlags
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.category.interactor.GetCategories
import yokai.domain.category.interactor.SetMangaCategories
import yokai.domain.chapter.interactor.GetChapter
import yokai.domain.chapter.interactor.UpdateChapter
import yokai.domain.chapter.models.ChapterUpdate
import yokai.domain.history.interactor.GetHistory
import yokai.domain.history.interactor.UpsertHistory
import yokai.domain.library.custom.model.CustomMangaInfo.Companion.getMangaInfo
import yokai.domain.manga.interactor.UpdateManga
import yokai.domain.manga.models.MangaUpdate
import yokai.domain.track.interactor.GetTrack
import yokai.domain.track.interactor.InsertTrack
import java.util.Date

/**
 * Moves what [flags] asks for from [prevManga] to [manga] and adds the latter to the library.
 *
 * @param replace whether [prevManga] leaves the library
 */
suspend fun migrateManga(
    flags: Int,
    enhancedServices: List<EnhancedTrackService>,
    coverCache: CoverCache,
    customMangaManager: CustomMangaManager,
    prevSource: Source?,
    source: Source,
    prevManga: Manga,
    manga: Manga,
    replace: Boolean,
) {
    // Update chapters read
    if (MigrationFlags.hasChapters(flags)) {
        val getChapter: GetChapter = Injekt.get()
        val updateChapter: UpdateChapter = Injekt.get()
        val getHistory: GetHistory = Injekt.get()
        val upsertHistory: UpsertHistory = Injekt.get()

        val prevMangaChapters = getChapter.awaitAll(prevManga, false)
        val maxChapterRead =
            prevMangaChapters.filter { it.read }.maxOfOrNull { it.chapter_number } ?: 0f
        val dbChapters = getChapter.awaitAll(manga, false)
        val prevHistoryList = getHistory.awaitAllByMangaId(prevManga.id!!)
        val historyList = mutableListOf<History>()
        val chapterUpdates = mutableListOf<ChapterUpdate>()
        for (chapter in dbChapters) {
            if (chapter.isRecognizedNumber) {
                var update: ChapterUpdate? = null
                val prevChapter =
                    prevMangaChapters.find {
                        it.isRecognizedNumber &&
                            it.chapter_number == chapter.chapter_number
                    }

                if (prevChapter != null) {
                    // copy data from prevChapter -> chapter
                    update = ChapterUpdate(
                        id = chapter.id!!,
                        bookmark = prevChapter.bookmark,
                        read = prevChapter.read,
                        dateFetch = prevChapter.date_fetch,
                    )
                    prevHistoryList.find { it.chapter_id == prevChapter.id }
                        ?.let { prevHistory ->
                            val history = History.create(chapter).apply {
                                last_read = prevHistory.last_read
                                time_read = prevHistory.time_read
                            }
                            historyList.add(history)
                        }
                } else if (chapter.chapter_number <= maxChapterRead) {
                    update = ChapterUpdate(
                        id = chapter.id!!,
                        read = true,
                    )
                }
                update?.let { chapterUpdates.add(it) }
            }
        }
        updateChapter.awaitAll(chapterUpdates)
        upsertHistory.awaitBulk(historyList)
    }
    // Update categories
    if (MigrationFlags.hasCategories(flags)) {
        val categories = Injekt.get<GetCategories>().awaitByMangaId(prevManga.id)
        Injekt.get<SetMangaCategories>().await(
            manga.id,
            categories.mapNotNull { it.id?.toLong() },
        )
    }
    // Update track
    if (MigrationFlags.hasTracks(flags)) {
        val tracksToUpdate =
            Injekt.get<GetTrack>().awaitAllByMangaId(prevManga.id).mapNotNull { track ->
                track.id = null
                track.manga_id = manga.id!!

                val service = enhancedServices
                    .firstOrNull { it.isTrackFrom(track, prevManga, prevSource) }
                if (service != null) {
                    service.migrateTrack(track, manga, source)
                } else {
                    track
                }
            }
        Injekt.get<InsertTrack>().awaitBulk(tracksToUpdate)
    }
    val updateManga: UpdateManga = Injekt.get()
    // Update favorite status
    if (replace) {
        prevManga.favorite = false
        updateManga.await(
            MangaUpdate(
                id = prevManga.id!!,
                favorite = false,
            ),
        )
    }

    manga.favorite = true
    // Update custom cover & info
    manga.date_added =
        if (replace) prevManga.date_added else Date().time

    if (MigrationFlags.hasCustomMangaInfo(flags)) {
        if (coverCache.getCustomCoverFile(prevManga).exists()) {
            coverCache.setCustomCoverToCache(
                manga,
                coverCache.getCustomCoverFile(prevManga).inputStream(),
            )
            manga.updateCoverLastModified()
        }

        customMangaManager.getManga(prevManga)?.let { customManga ->
            customMangaManager.updateMangaInfo(
                prevManga.id,
                manga.id,
                customManga.getMangaInfo(),
            )
        }
    }

    updateManga.await(
        MangaUpdate(
            id = manga.id!!,
            title = manga.title,
            favorite = manga.favorite,
            dateAdded = manga.date_added,
        ),
    )
}
