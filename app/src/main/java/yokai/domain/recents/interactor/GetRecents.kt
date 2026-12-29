package yokai.domain.recents.interactor

import eu.kanade.tachiyomi.data.database.models.MangaChapter
import eu.kanade.tachiyomi.data.database.models.MangaChapterHistory
import eu.kanade.tachiyomi.domain.manga.models.Manga
import yokai.domain.chapter.ChapterRepository
import yokai.domain.history.HistoryRepository
import yokai.util.limitAndOffset

class GetRecents(
    private val chapterRepository: ChapterRepository,
    private val historyRepository: HistoryRepository,
) {
    suspend fun awaitUpdates(
        filterScanlators: Boolean,
        isResuming: Boolean,
        search: String = "",
        offset: Long = 0L,
        categoryIds: Collection<Long> = emptyList(),
    ): List<MangaChapter> {
        val (limit, actualOffset) = limitAndOffset(true, isResuming, offset)

        return searchByTitle(search, limit, actualOffset, { it.manga }) { query, queryLimit, queryOffset ->
            chapterRepository.getRecents(filterScanlators, query, queryLimit, queryOffset, categoryIds)
        }
    }

    suspend fun awaitUngrouped(
        filterScanlators: Boolean,
        isResuming: Boolean,
        search: String = "",
        offset: Long = 0L,
    ): List<MangaChapterHistory> {
        val (limit, actualOffset) = limitAndOffset(true, isResuming, offset)

        return searchByTitle(search, limit, actualOffset, { it.manga }) { query, queryLimit, queryOffset ->
            historyRepository.getRecentsUngrouped(filterScanlators, query, queryLimit, queryOffset)
        }
    }

    suspend fun awaitBySeries(
        filterScanlators: Boolean,
        isResuming: Boolean,
        search: String = "",
        offset: Long = 0L,
    ): List<MangaChapterHistory> {
        val (limit, actualOffset) = limitAndOffset(true, isResuming, offset)

        return searchByTitle(search, limit, actualOffset, { it.manga }) { query, queryLimit, queryOffset ->
            historyRepository.getRecentsBySeries(filterScanlators, query, queryLimit, queryOffset)
        }
    }

    suspend fun awaitAll(
        includeRead: Boolean,
        filterScanlators: Boolean,
        isEndless: Boolean,
        isResuming: Boolean,
        search: String = "",
        offset: Long = 0L,
    ): List<MangaChapterHistory> {
        val (limit, actualOffset) = limitAndOffset(isEndless, isResuming, offset)

        return searchByTitle(search, limit, actualOffset, { it.manga }) { query, queryLimit, queryOffset ->
            historyRepository.getRecentsAll(includeRead, filterScanlators, query, queryLimit, queryOffset)
        }
    }

    suspend fun awaitUpdates(limit: Long = 0L): List<MangaChapterHistory> =
        historyRepository.getRecentsAll(
            includeRead = false,
            filterScanlators = true,
            search = "",
            limit = limit,
            offset = 0L,
        )

    /**
     * SQLite's lower() and LIKE only fold ASCII, so in SQL a search with letters such as Ё or É only matches titles
     * written in the same case. Such searches load every entry and filter and page them by title here instead.
     */
    private suspend fun <T> searchByTitle(
        search: String,
        limit: Long,
        offset: Long,
        manga: (T) -> Manga,
        query: suspend (search: String, limit: Long, offset: Long) -> List<T>,
    ): List<T> {
        if (!search.hasNonAsciiCasedLetter()) return query(search, limit, offset)
        val lowercaseSearch = search.lowercase()
        return query("", NO_LIMIT, 0L)
            .filter {
                val item = manga(it)
                item.ogTitle.lowercase().contains(lowercaseSearch) || item.title.lowercase().contains(lowercaseSearch)
            }
            .drop(offset.toInt())
            .take(limit.toInt())
    }

    private fun String.hasNonAsciiCasedLetter() = any { it.code > 127 && it.lowercaseChar() != it.uppercaseChar() }

    private companion object {
        /** SQLite reads a negative LIMIT as no limit. */
        const val NO_LIMIT = -1L
    }
}
