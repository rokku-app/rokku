package eu.kanade.tachiyomi.data.database.models

import eu.kanade.tachiyomi.domain.manga.models.Manga

/**
 * Object containing manga, chapter and history
 *
 * @param manga object containing manga
 * @param chapter object containing chater
 * @param history object containing history
 */
data class MangaChapterHistory(
    val manga: Manga,
    val chapter: Chapter,
    val history: History,
    var extraChapters: List<ChapterHistory> = emptyList(),
) {

    companion object {
        fun createBlank() = MangaChapterHistory(
            MangaImpl(null, -1, ""),
            ChapterImpl(),
            HistoryImpl(),
        )

        fun mapper(
            // manga
            mangaId: Long,
            source: Long,
            mangaUrl: String,
            artist: String?,
            author: String?,
            description: String?,
            genre: String?,
            title: String,
            status: Long,
            thumbnailUrl: String?,
            favorite: Boolean,
            lastUpdate: Long?,
            initialized: Boolean,
            viewer: Long,
            hideTitle: Boolean,
            chapterFlags: Long,
            dateAdded: Long?,
            updateStrategy: Long,
            coverLastModified: Long,
            mangaMemo: String,
            mangaFetchInterval: Long,
            mangaNextUpdate: Long,
            // chapter
            chapterId: Long?,
            chapterMangaId: Long?,
            chapterUrl: String?,
            name: String?,
            scanlator: String?,
            read: Boolean?,
            bookmark: Boolean?,
            lastPageRead: Long?,
            pagesLeft: Long?,
            chapterNumber: Double?,
            sourceOrder: Long?,
            dateFetch: Long?,
            dateUpload: Long?,
            chapterMemo: String?,
            volume: String?,
            language: String?,
            contentAccess: Long?,
            unlockAt: Long?,
            note: String?,
            chapterThumbnailUrl: String?,
            thumbnailRatio: Double?,
            views: Long?,
            likes: Long?,
            // history
            historyId: Long?,
            historyChapterId: Long?,
            historyLastRead: Long?,
            historyTimeRead: Long?,
        ): MangaChapterHistory {
            val manga = Manga.mapper(
                id = mangaId,
                source = source,
                url = mangaUrl,
                artist = artist,
                author = author,
                description = description,
                genre = genre,
                title = title,
                status = status,
                thumbnailUrl = thumbnailUrl,
                favorite = favorite,
                lastUpdate = lastUpdate,
                initialized = initialized,
                viewerFlags = viewer,
                hideTitle = hideTitle,
                chapterFlags = chapterFlags,
                dateAdded = dateAdded,
                updateStrategy = updateStrategy,
                coverLastModified = coverLastModified,
                memo = mangaMemo,
                fetchInterval = mangaFetchInterval,
                nextUpdate = mangaNextUpdate,
            )

            val chapter = try {
                Chapter.mapper(
                    id = chapterId!!,
                    mangaId = chapterMangaId!!,
                    url = chapterUrl!!,
                    name = name!!,
                    scanlator = scanlator,
                    read = read!!,
                    bookmark = bookmark!!,
                    lastPageRead = lastPageRead!!,
                    pagesLeft = pagesLeft!!,
                    chapterNumber = chapterNumber!!,
                    sourceOrder = sourceOrder!!,
                    dateFetch = dateFetch!!,
                    dateUpload = dateUpload!!,
                    memo = chapterMemo ?: "{}",
                    volume = volume,
                    language = language,
                    contentAccess = contentAccess ?: 0,
                    unlockAt = unlockAt,
                    note = note,
                    thumbnailUrl = chapterThumbnailUrl,
                    thumbnailRatio = thumbnailRatio,
                    views = views,
                    likes = likes,
                )
            } catch (_: NullPointerException) {
                ChapterImpl()
            }

            val history = try {
                History.mapper(
                    id = historyId!!,
                    chapterId = historyChapterId!!,
                    lastRead = historyLastRead,
                    timeRead = historyTimeRead,
                )
            } catch (_: NullPointerException) {
                HistoryImpl().apply {
                    historyChapterId?.let { chapter_id = it }
                    historyLastRead?.let { last_read = it }
                    historyTimeRead?.let { time_read = it }
                }
            }

            return MangaChapterHistory(manga, chapter, history)
        }
    }
}

data class ChapterHistory(val chapter: Chapter, var history: History? = null) : Chapter by chapter
