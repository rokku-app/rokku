package eu.kanade.tachiyomi.source.model

import kotlinx.serialization.json.JsonObject
import java.io.Serializable
import java.math.RoundingMode
import kotlin.time.Instant

interface SChapter : Serializable {

    var url: String

    var name: String

    /**
     * Thumbnail of the chapter, `null` if the source has none.
     *
     * @since tachiyomix 1.7
     */
    var thumbnail: Thumbnail?
        get() = null
        set(_) {}

    /**
     * Volume number in the format of [number]. `null` or `"nan"` if the source doesn't know it.
     *
     * @since tachiyomix 1.7
     */
    var volume: String?
        get() = null
        set(_) {}

    var chapter_number: Float

    /**
     * Chapter number as text, such as `"1"`, `"1.5"` or `"1a"`. `null` for an unnumbered chapter and `"nan"`
     * for an unknown number, which the app then reads off the name.
     *
     * Backed by [chapter_number], which the app sorts and matches by.
     *
     * @since tachiyomix 1.7
     */
    var number: String?
        get() = chapterNumberToText(chapter_number)
        set(value) {
            chapter_number = chapterNumberFromText(value)
        }

    var scanlator: String?

    /**
     * Groups credited for the chapter, backed by [scanlator].
     *
     * @since tachiyomix 1.7
     */
    var scanlators: List<String>
        get() = scanlator.splitList()
        set(value) {
            scanlator = value.joinToString().ifEmpty { null }
        }

    var date_upload: Long

    /**
     * Language of the chapter as an IETF BCP 47 tag, `null` to go by [SManga.language].
     *
     * @since tachiyomix 1.7
     */
    var language: String?
        get() = null
        set(_) {}

    /**
     * Whether the chapter can be read as is or has to be unlocked on the source.
     *
     * @since tachiyomix 1.7
     */
    var contentAccess: ContentAccess
        get() = ContentAccess.Open
        set(_) {}

    /**
     * Free-form text from the source shown with the chapter.
     *
     * @since tachiyomix 1.7
     */
    var note: String?
        get() = null
        set(_) {}

    /**
     * Counts for the chapter.
     *
     * @since tachiyomix 1.7
     */
    var stats: Stats
        get() = Stats()
        set(_) {}

    /**
     * Extra metadata associated with the chapter.
     *
     * The JSON object is not visible to users and intended for internal or source-specific
     * purposes. Apps may define their own namespaced keys (e.g., `"mihon.*"`) for sources to populate.
     *
     * This allows apps to attach and ask for custom information without affecting the visible
     * chapter data.
     *
     * @since tachiyomix 1.6
     */
    var memo: JsonObject

    fun copyFrom(other: SChapter) {
        name = other.name
        url = other.url
        date_upload = other.date_upload
        chapter_number = other.chapter_number
        scanlator = other.scanlator
        memo = other.safeMemo()
        thumbnail = other.thumbnail
        volume = other.volume
        language = other.language
        contentAccess = other.contentAccess
        note = other.note
        stats = other.stats
    }

    /**
     * @property url Absolute URL of the image.
     * @property aspectRatio Width divided by height, which the app keeps between `0.5` and `2.0`.
     * @since tachiyomix 1.7
     */
    data class Thumbnail(
        val url: String,
        val aspectRatio: Double = 1.0,
    ) : Serializable

    /**
     * Counts for a chapter on the source, each `null` if the source doesn't provide it.
     *
     * @since tachiyomix 1.7
     */
    data class Stats(
        val views: Long? = null,
        val likes: Long? = null,
    ) : Serializable

    /**
     * @since tachiyomix 1.7
     */
    sealed interface ContentAccess : Serializable {
        /** Readable without unlocking. */
        data object Open : ContentAccess {
            private fun readResolve(): Any = Open
        }

        /** Unlocked by the user. */
        data object Unlocked : ContentAccess {
            private fun readResolve(): Any = Unlocked
        }

        /** Needs unlocking before it can be read. */
        data object Locked : ContentAccess {
            private fun readResolve(): Any = Locked
        }

        /** Locked, and unlocks on its own at [unlockAt]. */
        data class Scheduled(val unlockAt: Instant) : ContentAccess
    }

    companion object {
        fun create(): SChapter {
            return SChapterImpl()
        }
    }
}

/**
 * Safely reads [SChapter.memo] from older extension binaries that predate the property.
 */
fun SChapter.safeMemo(): JsonObject = try {
    memo
} catch (_: LinkageError) {
    JsonObject(emptyMap())
}

private const val UNKNOWN_NUMBER = -1f
private const val UNNUMBERED = -2f

private fun chapterNumberToText(number: Float): String? = when {
    number == UNNUMBERED -> null
    !number.isFinite() || number <= UNKNOWN_NUMBER -> "nan"
    else -> number.toBigDecimal().setScale(3, RoundingMode.HALF_EVEN).stripTrailingZeros().toPlainString()
}

private fun chapterNumberFromText(text: String?): Float {
    if (text == null) return UNNUMBERED
    val letter = text.lastOrNull()?.takeIf { it in 'a'..'z' }
    val number = text.removeSuffix(letter?.toString().orEmpty()).toFloatOrNull()
        ?.takeIf { it.isFinite() && it > UNKNOWN_NUMBER }
        ?: return UNKNOWN_NUMBER
    // Same place after the whole number that chapter recognition gives a letter
    val tenths = letter?.let { it - 'a' + 1 } ?: return number
    return if (tenths < 10 && '.' !in text) number + tenths / 10f else number
}
