package eu.kanade.tachiyomi.source.model

import kotlinx.serialization.json.JsonObject
import java.io.Serializable
import java.math.RoundingMode

interface SChapter : Serializable {

    var url: String

    var name: String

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
