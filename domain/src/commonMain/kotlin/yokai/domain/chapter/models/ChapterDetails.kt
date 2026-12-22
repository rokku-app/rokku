package yokai.domain.chapter.models

import eu.kanade.tachiyomi.source.model.SChapter
import kotlin.time.Instant

/**
 * What a source tells about a chapter beyond its name, number and date. Written as a whole, so a value the source
 * stops giving is cleared.
 */
data class ChapterDetails(
    val volume: String? = null,
    val language: String? = null,
    val contentAccess: SChapter.ContentAccess = SChapter.ContentAccess.Open,
    val note: String? = null,
    val thumbnail: SChapter.Thumbnail? = null,
    val stats: SChapter.Stats = SChapter.Stats(),
) {

    /** Drops what can't be shown and what the database can't hold, so a stored chapter equals its source. */
    fun sanitized() = ChapterDetails(
        volume = volume?.trim()?.takeUnless { it.isEmpty() || it == "nan" },
        language = language?.trim()?.lowercase()?.ifEmpty { null },
        contentAccess = when (contentAccess) {
            is SChapter.ContentAccess.Scheduled -> SChapter.ContentAccess.Scheduled(
                Instant.fromEpochMilliseconds(contentAccess.unlockAt.toEpochMilliseconds()),
            )

            else -> contentAccess
        },
        note = note?.trim()?.ifEmpty { null },
        thumbnail = thumbnail?.takeIf { it.url.isNotBlank() }?.let {
            val ratio = it.aspectRatio.takeIf { ratio -> ratio.isFinite() } ?: 1.0
            SChapter.Thumbnail(it.url, ratio.coerceIn(0.5, 2.0))
        },
        stats = SChapter.Stats(
            views = stats.views?.takeIf { it >= 0 },
            likes = stats.likes?.takeIf { it >= 0 },
        ),
    )

    companion object {
        fun of(chapter: SChapter) = ChapterDetails(
            volume = chapter.volume,
            language = chapter.language,
            contentAccess = chapter.contentAccess,
            note = chapter.note,
            thumbnail = chapter.thumbnail,
            stats = chapter.stats,
        ).sanitized()

        fun of(
            volume: String?,
            language: String?,
            contentAccess: Long,
            unlockAt: Long?,
            note: String?,
            thumbnailUrl: String?,
            thumbnailRatio: Double?,
            views: Long?,
            likes: Long?,
        ) = ChapterDetails(
            volume = volume,
            language = language,
            contentAccess = when (contentAccess) {
                OPEN -> SChapter.ContentAccess.Open

                UNLOCKED -> SChapter.ContentAccess.Unlocked

                SCHEDULED -> unlockAt?.let { SChapter.ContentAccess.Scheduled(Instant.fromEpochMilliseconds(it)) }
                    ?: SChapter.ContentAccess.Locked

                // Never shown as open when it can't be read back
                else -> SChapter.ContentAccess.Locked
            },
            note = note,
            thumbnail = thumbnailUrl?.let { SChapter.Thumbnail(it, thumbnailRatio ?: 1.0) },
            stats = SChapter.Stats(views, likes),
        ).sanitized()

        private const val OPEN = 0L
        private const val UNLOCKED = 1L
        private const val LOCKED = 2L
        private const val SCHEDULED = 3L

        /** Same codes as Mihon, which backups share. */
        val SChapter.ContentAccess.code: Long
            get() = when (this) {
                SChapter.ContentAccess.Open -> OPEN
                SChapter.ContentAccess.Unlocked -> UNLOCKED
                SChapter.ContentAccess.Locked -> LOCKED
                is SChapter.ContentAccess.Scheduled -> SCHEDULED
            }

        val SChapter.ContentAccess.unlockAtMillis: Long?
            get() = (this as? SChapter.ContentAccess.Scheduled)?.unlockAt?.toEpochMilliseconds()
    }
}
