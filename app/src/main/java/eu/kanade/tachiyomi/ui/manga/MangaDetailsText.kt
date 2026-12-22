package eu.kanade.tachiyomi.ui.manga

import android.content.Context
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.chapter.ChapterUtil
import eu.kanade.tachiyomi.util.system.LocaleHelper
import yokai.domain.manga.models.MangaDetails
import yokai.i18n.MR
import yokai.util.lang.getString

/** What the source tells about the manga besides its description, as markdown to show below it. */
fun MangaDetails.toMarkdown(context: Context, sourceLang: String?): String {
    fun field(label: String, value: String) = "**${label.escapeMarkdown()}:** ${value.escapeMarkdown()}"

    val counts = listOfNotNull(
        rating?.let { rating ->
            val votes = rating.votes?.let { " (${ChapterUtil.countText(context, MR.plurals.votes_, it.toLong())})" }
            "★ ${ChapterUtil.formatChapterNumber(rating.score / 10.0)}${votes.orEmpty()}"
        },
        stats.views?.let { ChapterUtil.countText(context, MR.plurals.views_, it) },
        stats.likes?.let { ChapterUtil.countText(context, MR.plurals.likes_, it) },
        stats.followers?.let { ChapterUtil.countText(context, MR.plurals.followers_, it) },
    )

    val lines = buildList {
        if (counts.isNotEmpty()) add(counts.joinToString(" • ").escapeMarkdown())
        contentRating?.let {
            val name = when (it) {
                SManga.ContentRating.Everyone -> MR.strings.content_rating_everyone
                SManga.ContentRating.Teen -> MR.strings.content_rating_teen
                SManga.ContentRating.Mature -> MR.strings.content_rating_mature
                SManga.ContentRating.Adults -> MR.strings.content_rating_adults
            }
            add(field(context.getString(MR.strings.content_rating), context.getString(name)))
        }
        language?.takeIf { it != sourceLang?.lowercase() }?.let {
            add(field(context.getString(MR.strings.language), LocaleHelper.getDisplayName(it)))
        }
        originalLanguage?.let {
            add(field(context.getString(MR.strings.original_language), LocaleHelper.getDisplayName(it)))
        }
        extraInfo.forEach { add(if (it.label.isBlank()) it.value.escapeMarkdown() else field(it.label, it.value)) }
        if (altTitles.isNotEmpty()) {
            add(field(context.getString(MR.strings.alternative_titles), altTitles.joinToString(" • ")))
        }
        if (externalLinks.isNotEmpty()) {
            val label = context.getString(MR.strings.links).escapeMarkdown()
            add("**$label:** " + externalLinks.joinToString(" • ") { it.toMarkdown() })
        }
    }
    return lines.joinToString("\n")
}

/** Only web addresses open: a source could otherwise point a tap at any app on the device. */
internal fun SManga.ExternalLink.toMarkdown(): String {
    val name = label.ifBlank { url }.escapeMarkdown()
    val site = language?.let { " " + "(${LocaleHelper.getDisplayName(it)})".escapeMarkdown() }.orEmpty()
    val isWeb = url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
    if (!isWeb) return name + site
    return "[$name](<${url.replace(unsafeInUrl) { "%%%02X".format(it.value.single().code) }}>)$site"
}

internal fun String.escapeMarkdown(): String =
    trim().replace(whitespace, " ").replace(asciiPunctuation) { "\\${it.value}" }

private val whitespace = Regex("""\s+""")
private val asciiPunctuation = Regex("""[!-/:-@\[-`{-~]""")
private val unsafeInUrl = Regex("""[\s<>\\]""")
