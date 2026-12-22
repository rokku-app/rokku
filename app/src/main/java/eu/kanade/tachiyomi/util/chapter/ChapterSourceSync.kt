package eu.kanade.tachiyomi.util.chapter

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.History
import eu.kanade.tachiyomi.data.database.models.copyFrom
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import uy.kohesive.injekt.injectLazy
import yokai.data.DatabaseHandler
import yokai.domain.chapter.interactor.DeleteChapter
import yokai.domain.chapter.interactor.GetChapter
import yokai.domain.chapter.interactor.InsertChapter
import yokai.domain.chapter.interactor.UpdateChapter
import yokai.domain.chapter.models.ChapterDetails
import yokai.domain.chapter.models.ChapterUpdate
import yokai.domain.chapter.services.ChapterRecognition
import yokai.domain.history.interactor.GetHistory
import yokai.domain.history.interactor.UpsertHistory
import yokai.domain.library.LibraryPreferences
import yokai.domain.manga.interactor.GetExcludedScanlators
import yokai.domain.manga.interactor.GetManga
import yokai.domain.manga.interactor.UpdateManga
import yokai.domain.manga.models.MangaUpdate
import yokai.domain.manga.services.ChapterReleaseDate
import yokai.domain.manga.services.FetchInterval
import java.util.*
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Helper method for syncing the list of chapters from the source with the ones from the database.
 *
 * @param db the database.
 * @param rawSourceChapters a list of chapters from the source.
 * @param manga the manga of the chapters.
 * @param source the source of the chapters.
 * @param refreshCounts whether a chapter is written when only its views and likes changed. They change all the time, and
 * every write makes the library reload.
 * @return a pair of new insertions and deletions.
 */
suspend fun syncChaptersWithSource(
    rawSourceChapters: List<SChapter>,
    manga: Manga,
    source: Source,
    refreshCounts: Boolean = true,
    deleteChapter: DeleteChapter = Injekt.get(),
    getChapter: GetChapter = Injekt.get(),
    insertChapter: InsertChapter = Injekt.get(),
    updateChapter: UpdateChapter = Injekt.get(),
    updateManga: UpdateManga = Injekt.get(),
    handler: DatabaseHandler = Injekt.get(),
    libraryPreferences: LibraryPreferences = Injekt.get(),
    getExcludedScanlators: GetExcludedScanlators = Injekt.get(),
    getHistory: GetHistory = Injekt.get(),
    upsertHistory: UpsertHistory = Injekt.get(),
): Pair<List<Chapter>, List<Chapter>> {
    if (rawSourceChapters.isEmpty()) {
        throw Exception("No chapters found")
    }

    val downloadManager: DownloadManager by injectLazy()
    // Chapters from db.
    val dbChapters = getChapter.awaitAll(manga, false)

    val sourceChapters = rawSourceChapters
        .distinctBy { it.url }
        .mapIndexed { i, sChapter ->
            Chapter.create().apply {
                copyFrom(sChapter)
                name = with(ChapterSanitizer) { sChapter.name.sanitize(manga.title) }
                manga_id = manga.id
                source_order = i
            }
        }

    // Chapters from the source not in db.
    val toAdd = mutableListOf<Chapter>()

    // Chapters whose metadata have changed.
    val toChange = mutableListOf<ChapterUpdate>()

    // Chapters that changed in nothing that makes the manga count as updated.
    val detailChanges = mutableListOf<ChapterUpdate>()

    val duplicates = dbChapters.groupBy { it.url }
        .filter { it.value.size > 1 }
        .flatMap { (_, chapters) ->
            chapters.drop(1)
        }
    val sourceUrls = sourceChapters.mapTo(HashSet()) { it.url }
    val notInSource = dbChapters.filterNot { it.url in sourceUrls }
    val toDelete = duplicates + notInSource

    val managedUrls = HashSet<String>()
    val dbChaptersByUrl = dbChapters.distinctBy { it.url }.associateBy { it.url }

    for (sourceChapter in sourceChapters) {
        val chapter = sourceChapter

        if (!managedUrls.add(chapter.url)) continue

        if (source is HttpSource) {
            source.prepareNewChapter(chapter, manga)
        }
        chapter.scanlator = chapter.scanlator.scanlatorKey()
        chapter.chapter_number =
            ChapterRecognition.parseChapterNumber(chapter.name, manga.title, chapter.chapter_number)

        val dbChapter = dbChaptersByUrl[chapter.url]

        // Add the chapter if not in db already, or update if the metadata changed.
        if (dbChapter == null) {
            toAdd.add(chapter)
        } else {
            val details = ChapterDetails.of(chapter)
            if (shouldUpdateDbChapter(dbChapter, chapter)) {
                if ((dbChapter.name != chapter.name || dbChapter.scanlator != chapter.scanlator) &&
                    downloadManager.isChapterDownloaded(dbChapter, manga)
                ) {
                    downloadManager.renameChapter(source, manga, dbChapter, chapter)
                }
                val update = ChapterUpdate(
                    dbChapter.id!!,
                    scanlator = chapter.scanlator,
                    name = chapter.name,
                    dateUpload = chapter.date_upload,
                    chapterNumber = chapter.chapter_number.toDouble(),
                    sourceOrder = chapter.source_order.toLong(),
                    memo = chapter.memo,
                    details = details,
                )
                toChange.add(update)
            } else if (detailsChanged(ChapterDetails.of(dbChapter), details, refreshCounts)) {
                detailChanges.add(ChapterUpdate(dbChapter.id!!, details = details))
            }
        }
    }

    // Return if there's nothing to add, delete or change, avoid unnecessary db transactions.
    if (toAdd.isEmpty() && toDelete.isEmpty() && toChange.isEmpty()) {
        if (detailChanges.isNotEmpty()) updateChapter.awaitAll(detailChanges)
        val timeZone = TimeZone.currentSystemDefault()
        val window = FetchInterval.getWindow(Clock.System.now().toLocalDateTime(timeZone).date, timeZone)
        if (manga.fetch_interval == 0 || manga.next_update < window.start.toEpochMilliseconds()) {
            updateFetchInterval(manga, updateManga, getChapter, foundRelease = false)
        }
        return Pair(emptyList(), emptyList())
    }

    val changedOrDuplicateReadUrls = mutableSetOf<String>()

    val deletedChapterNumbers = TreeSet<Float>()
    val deletedReadChapterNumbers = TreeSet<Float>()
    val deletedBookmarkedChapterNumbers = TreeSet<Float>()

    val readChapterNumbers = dbChapters
        .asSequence()
        .filter { it.read && it.isRecognizedNumber }
        .map { it.chapter_number }
        .toSet()

    toDelete.forEach {
        if (it.read) deletedReadChapterNumbers.add(it.chapter_number)
        if (it.bookmark) deletedBookmarkedChapterNumbers.add(it.chapter_number)
        deletedChapterNumbers.add(it.chapter_number)
    }

    val deletedChapterNumberDateFetchMap = toDelete.sortedByDescending { it.date_fetch }
        .associate { it.chapter_number to it.date_fetch }

    val now = Date().time

    val markDuplicateAsRead = libraryPreferences.markDuplicateReadChapterAsRead().get()
        .contains(LibraryPreferences.MARK_DUPLICATE_READ_CHAPTER_READ_NEW)

    // Date fetch is set in such a way that the upper ones will have bigger value than the lower ones
    // Sources MUST return the chapters from most to less recent, which is common.
    var itemCount = toAdd.size
    var updatedToAdd = toAdd.map { toAddItem ->
        val chapter: Chapter = toAddItem.copy()

        chapter.date_fetch = now + itemCount--

        if (chapter.chapter_number in readChapterNumbers && markDuplicateAsRead) {
            changedOrDuplicateReadUrls.add(chapter.url)
            chapter.read = true
        }

        if (!chapter.isRecognizedNumber || chapter.chapter_number !in deletedChapterNumbers) return@map chapter

        chapter.read = chapter.chapter_number in deletedReadChapterNumbers
        chapter.bookmark = chapter.chapter_number in deletedBookmarkedChapterNumbers

        // Try to use the fetch date it originally had to not pollute 'Updates' tab
        deletedChapterNumberDateFetchMap[chapter.chapter_number]?.let {
            chapter.date_fetch = it
        }

        changedOrDuplicateReadUrls.add(chapter.url)

        chapter
    }

    val filteredScanlators = manga.id?.let { getExcludedScanlators.await(it) }.orEmpty()

    // A first fetch lists the back catalogue, and chapters coming back under a deleted number were out already
    val foundRelease = dbChapters.isNotEmpty() &&
        toAdd.any { chapter ->
            chapter.scanlator.scanlatorKey() !in filteredScanlators &&
                !(chapter.isRecognizedNumber && chapter.chapter_number in deletedChapterNumbers)
        }

    // Set this manga as updated since chapters were changed
    // Note that last_update actually represents last time the chapter list changed at all
    // Those changes already checked beforehand, so we can proceed to updating the manga
    manga.last_update = Date().time
    val knownChapters = chaptersAfterSync(dbChapters, toDelete, toChange, updatedToAdd, filteredScanlators)
    val fetchInterval = computeFetchInterval(manga, getChapter, foundRelease, knownChapters = knownChapters)

    // Deleting a chapter also deletes its history, so a source re-releasing chapters under new urls
    // would otherwise drop the manga from history
    val deletedHistory = if (toDelete.isNotEmpty() && manga.id != null) {
        val deletedIds = toDelete.mapNotNull { it.id }.toSet()
        getHistory.awaitAllByMangaId(manga.id!!).filter { it.chapter_id in deletedIds }
    } else {
        emptyList()
    }

    handler.await(inTransaction = true) {
        if (toDelete.isNotEmpty()) {
            val idsToDelete = toDelete.mapNotNull { it.id }
            deleteChapter.awaitAllById(idsToDelete)
        }

        if (updatedToAdd.isNotEmpty()) {
            updatedToAdd = insertChapter.awaitBulk(updatedToAdd)
        }

        if (deletedHistory.isNotEmpty()) {
            upsertHistory.awaitBulk(transferHistory(deletedHistory, toDelete, updatedToAdd))
        }

        if (toChange.isNotEmpty() || detailChanges.isNotEmpty()) {
            updateChapter.awaitAll(toChange + detailChanges)
        }

        // Fix order in source.
        sourceChapters.forEach { chapter ->
            if (chapter.manga_id == null) return@forEach
            chaptersQueries.fixSourceOrder(
                url = chapter.url,
                mangaId = chapter.manga_id!!,
                sourceOrder = chapter.source_order.toLong(),
            )
        }

        updateManga.await(
            MangaUpdate(
                manga.id!!,
                lastUpdate = manga.last_update,
                fetchInterval = fetchInterval?.first,
                nextUpdate = fetchInterval?.second,
            ),
        )
    }
    fetchInterval?.let { (interval, nextUpdate) ->
        manga.fetch_interval = interval
        manga.next_update = nextUpdate
    }

    return Pair(
        updatedToAdd.filterNot {
            it.url in changedOrDuplicateReadUrls || it.scanlator.scanlatorKey() in filteredScanlators
        },
        toDelete.filterNot { it.url in changedOrDuplicateReadUrls },
    )
}

/**
 * Moves the history of [deleted] chapters to the [added] chapters that replace them: same number,
 * preferring the same scanlator. Each history entry moves at most once.
 */
internal fun transferHistory(history: List<History>, deleted: List<Chapter>, added: List<Chapter>): List<History> {
    val deletedById = deleted.associateBy { it.id }
    val remaining = history.mapNotNull { entry -> deletedById[entry.chapter_id]?.let { it to entry } }.toMutableList()
    return added.mapNotNull { chapter ->
        val newId = chapter.id ?: return@mapNotNull null
        if (!chapter.isRecognizedNumber) return@mapNotNull null
        val sameNumber = remaining.filter { (old, _) -> old.chapter_number == chapter.chapter_number }
        val match = sameNumber.firstOrNull { (old, _) -> old.scanlator == chapter.scanlator }
            ?: sameNumber.firstOrNull()
            ?: return@mapNotNull null
        remaining.remove(match)
        History.create().apply {
            chapter_id = newId
            last_read = match.second.last_read
            time_read = match.second.time_read
        }
    }
}

/**
 * Works out when [manga] is next expected to release and stores it. A failure here must never
 * break the chapter sync, so it is only logged.
 *
 * @param restoredNextUpdate a next update from a backup, kept when it is still ahead since it was
 * worked out with the chapters the backup came from.
 * @param knownChapters the manga's chapters, when the caller already has them.
 */
suspend fun updateFetchInterval(
    manga: Manga,
    updateManga: UpdateManga,
    getChapter: GetChapter,
    foundRelease: Boolean,
    restoredNextUpdate: Long = 0,
    knownChapters: List<Chapter>? = null,
) {
    val mangaId = manga.id ?: return
    val (interval, nextUpdate) =
        computeFetchInterval(manga, getChapter, foundRelease, restoredNextUpdate, knownChapters) ?: return
    try {
        updateManga.await(MangaUpdate(mangaId, fetchInterval = interval, nextUpdate = nextUpdate))
        manga.fetch_interval = interval
        manga.next_update = nextUpdate
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.w(e) { "Failed to update the fetch interval of mangaId=${manga.id}" }
    }
}

/**
 * The fetch interval and next update for [manga], or null when they would not change or could
 * not be worked out. A failure is only logged, since it must never break the chapter sync.
 */
private suspend fun computeFetchInterval(
    manga: Manga,
    getChapter: GetChapter,
    foundRelease: Boolean,
    restoredNextUpdate: Long = 0,
    knownChapters: List<Chapter>? = null,
): Pair<Int, Long>? {
    manga.id ?: return null
    return try {
        val timeZone = TimeZone.currentSystemDefault()
        val now = Clock.System.now()
        // A custom interval doesn't depend on the chapters
        val chapters = if (manga.fetch_interval < 0) {
            emptyList()
        } else {
            (knownChapters ?: getChapter.awaitAll(manga)).map {
                ChapterReleaseDate(
                    dateUpload = it.date_upload.takeIf { upload -> upload > 0 }?.let(Instant::fromEpochMilliseconds),
                    dateFetch = Instant.fromEpochMilliseconds(it.date_fetch),
                )
            }
        }
        val window = FetchInterval.getWindow(now.toLocalDateTime(timeZone).date, timeZone)
        val result = FetchInterval.withFetchInterval(
            fetchInterval = manga.fetch_interval,
            lastUpdate = manga.last_update.takeIf { it > 0 }?.let(Instant::fromEpochMilliseconds),
            nextUpdate = manga.next_update.takeIf { it > 0 }?.let(Instant::fromEpochMilliseconds),
            chapters = chapters,
            dateTime = now.toLocalDateTime(timeZone),
            timeZone = timeZone,
            window = window,
            foundRelease = foundRelease,
        )
        val nextUpdate = restoredNextUpdate.takeIf { it >= window.start.toEpochMilliseconds() }
            ?: result.nextUpdate.toEpochMilliseconds()
        // Every write makes the library reload, so skip the ones that change nothing
        (result.fetchInterval to nextUpdate).takeUnless {
            result.fetchInterval == manga.fetch_interval && nextUpdate == manga.next_update
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.w(e) { "Failed to work out the fetch interval of mangaId=${manga.id}" }
        null
    }
}

/**
 * The chapters [GetChapter.awaitAll] would return once a sync is written, so the fetch interval can be
 * worked out without reading them back.
 */
internal fun chaptersAfterSync(
    dbChapters: List<Chapter>,
    deleted: List<Chapter>,
    changed: List<ChapterUpdate>,
    added: List<Chapter>,
    excludedScanlators: Set<String>,
): List<Chapter> {
    val deletedIds = deleted.mapNotNullTo(HashSet()) { it.id }
    val newUploadDates = changed.mapNotNull { update -> update.dateUpload?.let { update.id to it } }.toMap()
    val kept = dbChapters.filter { it.id !in deletedIds }.map { chapter ->
        newUploadDates[chapter.id]?.let { date -> chapter.copy().apply { date_upload = date } } ?: chapter
    }
    return (kept + added).filter { it.scanlator.scanlatorKey() !in excludedScanlators }
}

// checks if the chapter in db needs updated
private fun shouldUpdateDbChapter(dbChapter: Chapter, sourceChapter: Chapter): Boolean {
    return dbChapter.scanlator != sourceChapter.scanlator ||
        dbChapter.name != sourceChapter.name ||
        dbChapter.date_upload != sourceChapter.date_upload ||
        dbChapter.chapter_number != sourceChapter.chapter_number ||
        dbChapter.source_order != sourceChapter.source_order ||
        dbChapter.memo != sourceChapter.memo
}

internal fun detailsChanged(saved: ChapterDetails, new: ChapterDetails, refreshCounts: Boolean): Boolean =
    saved != if (refreshCounts) new else new.copy(stats = saved.stats)

/**
 * Immediately pulls fresh details and/or the chapter list for [manga] from [source], for a
 * manga that was just added to the library from a screen (browse, global search) where only
 * search-result-level info was loaded - as opposed to relying on the next scheduled library
 * update to pick it up. Failures are swallowed since this is a best-effort convenience fetch,
 * not a user-initiated refresh.
 */
suspend fun fetchAndApplyMangaUpdateOnAdd(
    manga: Manga,
    source: Source,
    fetchDetails: Boolean,
    fetchChapters: Boolean,
    updateManga: UpdateManga = Injekt.get(),
    getManga: GetManga = Injekt.get(),
) {
    if (!fetchDetails && !fetchChapters) return
    try {
        if (fetchDetails) getManga.loadDetails(manga)
        val update = source.getMangaUpdate(manga.copy(), emptyList(), fetchDetails, fetchChapters)
        if (fetchDetails) {
            manga.copyFrom(update.manga())
            manga.initialized = true
            updateManga.await(manga.toMangaUpdate())
        }
        val chapters = if (fetchChapters) update.chapters() else emptyList()
        if (chapters.isNotEmpty()) {
            syncChaptersWithSource(chapters, manga, source)
        }
    } catch (e: Exception) {
        Logger.w(e) { "Failed to fetch metadata/chapters on add for mangaId=${manga.id} source=${source.id}" }
    }
}
