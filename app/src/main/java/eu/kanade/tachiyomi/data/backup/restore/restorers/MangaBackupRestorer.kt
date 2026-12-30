package eu.kanade.tachiyomi.data.backup.restore.restorers

import eu.kanade.tachiyomi.data.backup.models.BackupCategory
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.database.models.Category
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.History
import eu.kanade.tachiyomi.data.database.models.MangaCategory
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.library.CustomMangaManager
import eu.kanade.tachiyomi.data.library.LibraryUpdateJob
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.util.chapter.ChapterUtil
import eu.kanade.tachiyomi.util.chapter.updateFetchInterval
import eu.kanade.tachiyomi.util.manga.MangaUtil
import eu.kanade.tachiyomi.util.system.launchNow
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.category.interactor.GetCategories
import yokai.domain.category.interactor.SetMangaCategories
import yokai.domain.chapter.interactor.GetChapter
import yokai.domain.chapter.interactor.InsertChapter
import yokai.domain.chapter.interactor.UpdateChapter
import yokai.domain.history.interactor.GetHistory
import yokai.domain.history.interactor.UpsertHistory
import yokai.domain.library.custom.model.CustomMangaInfo
import yokai.domain.manga.interactor.GetExcludedScanlators
import yokai.domain.manga.interactor.GetManga
import yokai.domain.manga.interactor.GetScanlatorPriority
import yokai.domain.manga.interactor.InsertManga
import yokai.domain.manga.interactor.SetExcludedScanlators
import yokai.domain.manga.interactor.SetScanlatorPriority
import yokai.domain.manga.interactor.UpdateManga
import yokai.domain.track.interactor.GetTrack
import yokai.domain.track.interactor.InsertTrack
import kotlin.math.max

class MangaBackupRestorer(
    private val customMangaManager: CustomMangaManager = Injekt.get(),
    private val getCategories: GetCategories = Injekt.get(),
    private val setMangaCategories: SetMangaCategories = Injekt.get(),
    private val getChapter: GetChapter = Injekt.get(),
    private val insertChapter: InsertChapter = Injekt.get(),
    private val updateChapter: UpdateChapter = Injekt.get(),
    private val getManga: GetManga = Injekt.get(),
    private val insertManga: InsertManga = Injekt.get(),
    private val updateManga: UpdateManga = Injekt.get(),
    private val setExcludedScanlators: SetExcludedScanlators = Injekt.get(),
    private val getExcludedScanlators: GetExcludedScanlators = Injekt.get(),
    private val getScanlatorPriority: GetScanlatorPriority = Injekt.get(),
    private val setScanlatorPriority: SetScanlatorPriority = Injekt.get(),
    private val getHistory: GetHistory = Injekt.get(),
    private val upsertHistory: UpsertHistory = Injekt.get(),
    private val getTrack: GetTrack = Injekt.get(),
    private val insertTrack: InsertTrack = Injekt.get(),
) {
    // Categories don't change while a restore is running (they're restored up-front, before any
    // manga), so fetch them once per restore instead of once per manga.
    private var dbCategoriesCache: List<Category>? = null

    private suspend fun getDbCategories(): List<Category> {
        return dbCategoriesCache ?: getCategories.await().also { dbCategoriesCache = it }
    }

    suspend fun restoreManga(
        backupManga: BackupManga,
        backupCategories: List<BackupCategory>,
        onComplete: (Manga) -> Unit,
        onError: (Manga, Throwable) -> Unit,
    ) {
        val manga = backupManga.getMangaImpl()
        val chapters = backupManga.getChaptersImpl()
        val categories = backupManga.categories
        val history =
            backupManga.brokenHistory.map { BackupHistory(it.url, it.lastRead, it.readDuration) } + backupManga.history
        val tracks = backupManga.getTrackingImpl()
        val customManga = backupManga.getCustomMangaInfo()
        val filteredScanlators = backupManga.excludedScanlators
        val backupNextUpdate = backupManga.nextUpdate

        try {
            val dbManga = getManga.awaitByUrlAndSource(manga.url, manga.source)
            if (dbManga == null) {
                // Manga not in database
                restoreNewManga(
                    manga,
                    chapters,
                    categories,
                    history,
                    tracks,
                    backupCategories,
                    filteredScanlators,
                    customManga,
                )
            } else {
                // Manga in database
                // Copy information from manga already in database
                manga.id = dbManga.id
                val backupMemo = manga.memo
                manga.copyFrom(dbManga)
                manga.fetch_interval = dbManga.fetch_interval
                manga.next_update = dbManga.next_update
                manga.last_update = dbManga.last_update
                manga.hide_title = dbManga.hide_title
                mergeFavorite(manga, dbManga)
                // copyFrom() favors the already-tracked db manga's memo, same as it does for
                // status/update_strategy, but memo is user data rather than source-refreshed
                // data: fall back to the backup's memo when the db manga doesn't have one yet.
                if (dbManga.memo.isEmpty()) {
                    manga.memo = backupMemo
                }
                // The next refresh brings them, and the description kept from the db may already spell them out
                manga.details = null
                updateManga.await(manga.toMangaUpdate())
                // Fetch rest of manga information
                restoreExistingManga(
                    manga,
                    backupNextUpdate,
                    chapters,
                    categories,
                    history,
                    tracks,
                    backupCategories,
                    filteredScanlators,
                    customManga,
                )
            }
            restoreScanlatorPriorityForManga(manga, backupManga.scanlatorPriority)
        } catch (e: Exception) {
            onError(manga, e)
        }

        onComplete(manga)
        LibraryUpdateJob.updateMutableFlow.tryEmit(manga.id)
    }

    private fun mergeFavorite(manga: Manga, dbManga: Manga) {
        manga.date_added = listOf(manga, dbManga)
            .filter { it.favorite && it.date_added > 0 }
            .minOfOrNull { it.date_added }
            ?: 0
        manga.favorite = manga.favorite || dbManga.favorite
    }

    /**
     * Fetches manga information
     *
     * @param manga manga that needs updating
     * @param chapters chapters of manga that needs updating
     * @param categories categories that need updating
     */
    private suspend fun restoreNewManga(
        manga: Manga,
        chapters: List<Chapter>,
        categories: List<Int>,
        history: List<BackupHistory>,
        tracks: List<Track>,
        backupCategories: List<BackupCategory>,
        filteredScanlators: List<String>,
        customManga: CustomMangaInfo?,
    ) {
        val fetchedManga = manga.also {
            it.initialized = it.description != null
            it.id = insertManga.await(it)
        }
        fetchedManga.id ?: return

        val (persistedChapters, allChapters) = restoreChapters(fetchedManga, chapters)
        updateFetchInterval(fetchedManga, updateManga, getChapter, foundRelease = false, fetchedManga.next_update, allChapters)
        restoreExtras(fetchedManga, persistedChapters, categories, history, tracks, backupCategories, filteredScanlators, customManga)
    }

    private suspend fun restoreExistingManga(
        backupManga: Manga,
        restoredNextUpdate: Long,
        chapters: List<Chapter>,
        categories: List<Int>,
        history: List<BackupHistory>,
        tracks: List<Track>,
        backupCategories: List<BackupCategory>,
        filteredScanlators: List<String>,
        customManga: CustomMangaInfo?,
    ) {
        val (persistedChapters, allChapters) = restoreChapters(backupManga, chapters)
        updateFetchInterval(backupManga, updateManga, getChapter, foundRelease = false, restoredNextUpdate, allChapters)
        restoreExtras(backupManga, persistedChapters, categories, history, tracks, backupCategories, filteredScanlators, customManga)
    }

    /**
     * Restores this manga's chapters and returns them as persisted in the database (i.e. with
     * their real chapter ids), so callers don't need to re-query chapters by url afterwards,
     * along with every chapter the manga now has.
     */
    private suspend fun restoreChapters(manga: Manga, chapters: List<Chapter>): Pair<List<Chapter>, List<Chapter>> {
        val dbChapters = getChapter.awaitAll(manga, filterScanlators = false)

        // Backups can contain the same chapter url more than once (e.g. re-exported after a
        // partial restore). Without deduping, every duplicate that doesn't match an existing
        // db chapter gets inserted as its own row, so the manga ends up with duplicate chapters.
        val distinctChapters = chapters
            .asReversed()
            .distinctBy { it.url }
            .asReversed()

        distinctChapters.forEach { chapter ->
            val dbChapter = dbChapters.find { it.url == chapter.url }
            if (dbChapter != null) {
                chapter.id = dbChapter.id
                chapter.copyFrom(dbChapter as SChapter)
                if ((dbChapter.read && !chapter.read) || dbChapter.last_page_read > chapter.last_page_read) {
                    chapter.read = chapter.read || dbChapter.read
                    chapter.last_page_read = dbChapter.last_page_read
                    chapter.pages_left = dbChapter.pages_left
                }
                if (!chapter.bookmark && dbChapter.bookmark) {
                    chapter.bookmark = dbChapter.bookmark
                }
            }

            chapter.manga_id = manga.id
        }

        val newChapters = distinctChapters.groupBy { it.id != null }
        val updatedChapters = newChapters[true] ?: emptyList()
        updatedChapters.let { updateChapter.awaitAll(it.map(Chapter::toProgressUpdate)) }
        // insertChapter.awaitBulk returns copies of the inserted chapters with their real ids,
        // it doesn't mutate the passed-in list.
        val insertedChapters = newChapters[false]?.let { insertChapter.awaitBulk(it) } ?: emptyList()
        return (updatedChapters + insertedChapters) to (dbChapters + insertedChapters)
    }

    private suspend fun restoreExtras(
        manga: Manga,
        persistedChapters: List<Chapter>,
        categories: List<Int>,
        history: List<BackupHistory>,
        tracks: List<Track>,
        backupCategories: List<BackupCategory>,
        filteredScanlators: List<String>,
        customManga: CustomMangaInfo?,
    ) {
        restoreCategories(manga, categories, backupCategories)
        restoreHistoryForManga(manga, persistedChapters, history)
        restoreTrackForManga(manga, tracks)
        restoreFilteredScanlatorsForManga(manga, filteredScanlators)
        customManga?.let {
            it.mangaId = manga.id!!
            launchNow {
                customMangaManager.saveMangaInfo(it)
            }
        }
    }

    /**
     * Restores the categories a manga is in.
     *
     * @param manga the manga whose categories have to be restored.
     * @param categories the categories to restore.
     */
    private suspend fun restoreCategories(manga: Manga, categories: List<Int>, backupCategories: List<BackupCategory>) {
        val dbCategories = getDbCategories()
        val mangaCategoriesToUpdate = ArrayList<MangaCategory>(categories.size)
        categories.forEach { backupCategoryOrder ->
            backupCategories.firstOrNull {
                it.order == backupCategoryOrder
            }?.let { backupCategory ->
                dbCategories.firstOrNull { dbCategory ->
                    dbCategory.name == backupCategory.name
                }?.let { dbCategory ->
                    mangaCategoriesToUpdate += MangaCategory.create(manga, dbCategory)
                }
            }
        }

        // Update database
        if (mangaCategoriesToUpdate.isNotEmpty()) {
            setMangaCategories.awaitAll(listOf(manga.id!!), mangaCategoriesToUpdate)
        }
    }

    /**
     * Restore history from Json
     *
     * @param manga the manga the history belongs to.
     * @param persistedChapters this manga's chapters as persisted in the database (with ids).
     * @param history list containing history to be restored
     */
    internal suspend fun restoreHistoryForManga(manga: Manga, persistedChapters: List<Chapter>, history: List<BackupHistory>) {
        if (history.isEmpty()) return

        // One query for the whole manga instead of one per history entry.
        val chapterIdByUrl = persistedChapters.associate { it.url to it.id }
        val dbHistoryByChapterId = getHistory.awaitAllByMangaId(manga.id!!).associateBy { it.chapter_id }

        val historyToBeUpdated = history
            .filter { chapterIdByUrl[it.url] != null }
            .groupBy { chapterIdByUrl.getValue(it.url)!! }
            .map { (chapterId, copies) ->
                val dbHistory = dbHistoryByChapterId[chapterId]
                val dbTimeRead = dbHistory?.time_read ?: 0
                History.create().apply {
                    chapter_id = chapterId
                    last_read = max(copies.maxOf { it.lastRead }, dbHistory?.last_read ?: 0)
                    // The upsert adds this to the time already saved
                    time_read = max(copies.sumOf { it.readDuration } - dbTimeRead, 0)
                }
            }
        upsertHistory.awaitBulk(historyToBeUpdated)
    }

    /**
     * Restores the sync of a manga.
     *
     * @param manga the manga whose sync have to be restored.
     * @param tracks the track list to restore.
     */
    private suspend fun restoreTrackForManga(manga: Manga, tracks: List<Track>) {
        // Fix foreign keys with the current manga id
        tracks.map { it.manga_id = manga.id!! }

        // Get tracks from database
        val dbTracks = getTrack.awaitAllByMangaId(manga.id!!)
        val trackToUpdate = mutableListOf<Track>()

        tracks.forEach { track ->
            var isInDatabase = false
            for (dbTrack in dbTracks) {
                if (track.sync_id == dbTrack.sync_id) {
                    // The sync is already in the db, only update its fields
                    if (track.media_id != dbTrack.media_id) {
                        dbTrack.media_id = track.media_id
                    }
                    if (track.library_id != dbTrack.library_id) {
                        dbTrack.library_id = track.library_id
                    }
                    dbTrack.last_chapter_read = max(dbTrack.last_chapter_read, track.last_chapter_read)
                    // Restoring never makes a private entry public
                    dbTrack.private = dbTrack.private || track.private
                    isInDatabase = true
                    trackToUpdate.add(dbTrack)
                    break
                }
            }
            if (!isInDatabase) {
                // Insert new sync. Let the db assign the id
                track.id = null
                trackToUpdate.add(track)
            }
        }
        // Update database
        if (trackToUpdate.isNotEmpty()) {
            insertTrack.awaitBulk(trackToUpdate)
        }
    }

    private suspend fun restoreFilteredScanlatorsForManga(manga: Manga, filteredScanlators: List<String>) {
        val currentExcluded = manga.id?.let { getExcludedScanlators.await(it) }.orEmpty()
        val actualList = currentExcluded + filteredScanlators
        MangaUtil.setScanlatorFilter(setExcludedScanlators, manga, actualList.toSet())
    }

    private suspend fun restoreScanlatorPriorityForManga(manga: Manga, backupPriority: List<String>) {
        val mangaId = manga.id ?: return
        if (backupPriority.isEmpty()) return
        val current = getScanlatorPriority.await(mangaId)
        setScanlatorPriority.await(mangaId, (current + backupPriority).distinct())
    }
}
