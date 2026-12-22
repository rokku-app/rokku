package yokai.domain.manga.models

import eu.kanade.tachiyomi.source.model.SManga
import java.io.Serializable

/**
 * What a source tells about a manga beyond the columns every manga list loads.
 */
data class MangaDetails(
    val altTitles: List<String> = emptyList(),
    val language: String? = null,
    val originalLanguage: String? = null,
    val contentRating: SManga.ContentRating? = null,
    val rating: SManga.Rating? = null,
    val readingMode: SManga.ReadingMode? = null,
    val externalLinks: List<SManga.ExternalLink> = emptyList(),
    val extraInfo: List<SManga.ExtraInfo> = emptyList(),
    val trackers: Map<SManga.Tracker, String> = emptyMap(),
    val stats: SManga.Stats = SManga.Stats(),
) : Serializable {

    /** Drops what can't be shown, since sources and backups can hold anything. */
    fun sanitized() = copy(
        altTitles = altTitles.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
        language = language?.trim()?.lowercase()?.ifEmpty { null },
        originalLanguage = originalLanguage?.trim()?.lowercase()?.ifEmpty { null },
        rating = rating?.let { SManga.Rating(it.score.coerceIn(0, 100), it.votes?.takeIf { votes -> votes >= 0 }) },
        externalLinks = externalLinks.filter { it.url.isNotBlank() },
        extraInfo = extraInfo.filter { it.value.isNotBlank() },
        trackers = trackers.filterValues { it.isNotBlank() },
        stats = SManga.Stats(
            views = stats.views?.takeIf { it >= 0 },
            likes = stats.likes?.takeIf { it >= 0 },
            followers = stats.followers?.takeIf { it >= 0 },
        ),
    )

    companion object {
        val EMPTY = MangaDetails()

        fun of(manga: SManga) = MangaDetails(
            altTitles = manga.altTitles,
            language = manga.language,
            originalLanguage = manga.originalLanguage,
            contentRating = manga.contentRating,
            rating = manga.rating,
            readingMode = manga.readingMode,
            externalLinks = manga.externalLinks,
            extraInfo = manga.extraInfo,
            trackers = manga.trackers,
            stats = manga.stats,
        ).sanitized()
    }
}
