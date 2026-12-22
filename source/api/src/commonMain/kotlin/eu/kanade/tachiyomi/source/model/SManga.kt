package eu.kanade.tachiyomi.source.model

import kotlinx.serialization.json.JsonObject
import java.io.Serializable

interface SManga : Serializable {

    var url: String

    var title: String

    /**
     * Other titles the manga is known by, such as official translations and romanizations.
     *
     * @since tachiyomix 1.7
     */
    var altTitles: List<String>
        get() = emptyList()
        set(_) {}

    var thumbnail_url: String?

    var artist: String?

    var author: String?

    var status: Int

    /**
     * Main language of the manga as an IETF BCP 47 tag, `null` to go by the source's language.
     *
     * @since tachiyomix 1.7
     */
    var language: String?
        get() = null
        set(_) {}

    /**
     * Language the manga was first published in as an IETF BCP 47 tag, `null` if unknown.
     *
     * @since tachiyomix 1.7
     */
    var originalLanguage: String?
        get() = null
        set(_) {}

    /**
     * Age-based content rating, `null` if unknown.
     *
     * @since tachiyomix 1.7
     */
    var contentRating: ContentRating?
        get() = null
        set(_) {}

    /**
     * Rating readers gave the manga on the source, `null` if there is none.
     *
     * @since tachiyomix 1.7
     */
    var rating: Rating?
        get() = null
        set(_) {}

    var description: String?

    var genre: String?

    /**
     * Genres of the manga, backed by [genre].
     *
     * @since tachiyomix 1.7
     */
    var genres: List<String>
        get() = genre.splitList()
        set(value) {
            genre = value.joinToString().ifEmpty { null }
        }

    /**
     * Links to other sites about the manga.
     *
     * @since tachiyomix 1.7
     */
    var externalLinks: List<ExternalLink>
        get() = emptyList()
        set(_) {}

    /**
     * Labelled information that has no property of its own.
     *
     * @since tachiyomix 1.7
     */
    var extraInfo: List<ExtraInfo>
        get() = emptyList()
        set(_) {}

    /**
     * Ids of the manga on the trackers the source knows them for.
     *
     * @since tachiyomix 1.7
     */
    var trackers: Map<Tracker, String>
        get() = emptyMap()
        set(_) {}

    /**
     * Counts for the whole manga.
     *
     * @since tachiyomix 1.7
     */
    var stats: Stats
        get() = Stats()
        set(_) {}

    /**
     * Reading mode the source suggests, `null` if it doesn't know.
     *
     * @since tachiyomix 1.7
     */
    var readingMode: ReadingMode?
        get() = null
        set(_) {}

    var update_strategy: UpdateStrategy

    var initialized: Boolean

    /**
     * Extra metadata associated with the manga.
     *
     * The JSON object is not visible to users and intended for internal or source-specific
     * purposes. Apps may define their own namespaced keys (e.g., `"mihon.*"`) for sources to populate.
     *
     * This allows apps to attach and ask for custom information without affecting the visible
     * manga data.
     *
     * @since tachiyomix 1.6
     */
    var memo: JsonObject

    fun copy() = create().also {
        it.url = url
        it.title = title
        it.artist = artist
        it.author = author
        it.description = description
        it.genre = genre
        it.status = status
        it.thumbnail_url = thumbnail_url
        it.update_strategy = update_strategy
        it.initialized = initialized
        it.memo = safeMemo()
        it.altTitles = altTitles
        it.language = language
        it.originalLanguage = originalLanguage
        it.contentRating = contentRating
        it.rating = rating
        it.externalLinks = externalLinks
        it.extraInfo = extraInfo
        it.trackers = trackers
        it.stats = stats
        it.readingMode = readingMode
    }

    /**
     * @property score Percentile score, from 0 to 100.
     * @property votes Number of ratings behind [score], `null` if unknown.
     * @since tachiyomix 1.7
     */
    data class Rating(
        val score: Int,
        val votes: Int? = null,
    ) : Serializable

    /**
     * @property label What the link is, shown as given.
     * @property url Absolute URL of the link.
     * @property language Language of the linked site as an IETF BCP 47 tag, `null` if unknown.
     * @since tachiyomix 1.7
     */
    @kotlinx.serialization.Serializable
    data class ExternalLink(
        val label: String,
        val url: String,
        val language: String? = null,
    ) : Serializable

    /**
     * @property label What the value is, shown as given.
     * @property value Value of the entry, shown as given.
     * @since tachiyomix 1.7
     */
    @kotlinx.serialization.Serializable
    data class ExtraInfo(
        val label: String,
        val value: String,
    ) : Serializable

    /**
     * Counts for a manga on the source, each `null` if the source doesn't provide it.
     *
     * @since tachiyomix 1.7
     */
    data class Stats(
        val views: Long? = null,
        val likes: Long? = null,
        val followers: Long? = null,
    ) : Serializable

    /**
     * Trackers a source can give the manga's id for in [SManga.trackers].
     *
     * @since tachiyomix 1.7
     */
    enum class Tracker {
        AniList,
        Bangumi,
        Comick,
        Hikka,
        Kitsu,
        MangaBaka,
        MangaUpdates,
        MyAnimeList,
        Shikimori,
        AnimePlanet,
        NovelUpdates,
    }

    /**
     * @since tachiyomix 1.7
     */
    enum class ReadingMode {
        RightToLeft,
        LeftToRight,

        /** One continuous vertical strip, as in most webtoons. */
        LongStrip,
    }

    /**
     * Age-based content rating of a manga.
     *
     * @since tachiyomix 1.7
     */
    enum class ContentRating {
        /** Suitable for all ages. */
        Everyone,

        /** Suitable for teens. May contain violence, suggestive themes or strong language. */
        Teen,

        /** Suitable for mature readers. May contain intense violence, gore, sexual content or strong language. */
        Mature,

        /** Suitable for adults only. */
        Adults,
    }

    companion object {
        const val UNKNOWN = 0
        const val ONGOING = 1
        const val COMPLETED = 2
        const val LICENSED = 3
        const val PUBLISHING_FINISHED = 4
        const val CANCELLED = 5
        const val ON_HIATUS = 6

        /**
         * The source stopped releasing the manga, while its publication goes on.
         *
         * @since tachiyomix 1.7
         */
        const val DROPPED = 7

        /**
         * The manga is announced but hasn't started publishing.
         *
         * @since tachiyomix 1.7
         */
        const val UPCOMING = 8

        fun create(): SManga {
            return SMangaImpl()
        }
    }
}

/**
 * Safely reads [SManga.memo] from older extension binaries that predate the property.
 */
fun SManga.safeMemo(): JsonObject = try {
    memo
} catch (_: LinkageError) {
    JsonObject(emptyMap())
}

internal fun String?.splitList(): List<String> =
    orEmpty().split(", ").map { it.trim() }.filterNot { it.isBlank() }.distinct()
