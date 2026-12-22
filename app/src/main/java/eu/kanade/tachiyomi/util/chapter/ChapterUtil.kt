package eu.kanade.tachiyomi.util.chapter

import android.content.Context
import android.content.res.ColorStateList
import android.icu.text.CompactDecimalFormat
import android.text.format.DateUtils
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.core.widget.TextViewCompat
import androidx.vectordrawable.graphics.drawable.VectorDrawableCompat
import dev.icerock.moko.resources.PluralsResource
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.hideChapterTitle
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.ui.manga.chapter.ChapterItem
import eu.kanade.tachiyomi.util.system.LocaleHelper
import eu.kanade.tachiyomi.util.system.contextCompatColor
import eu.kanade.tachiyomi.util.system.dpToPx
import eu.kanade.tachiyomi.util.system.dpToPxEnd
import eu.kanade.tachiyomi.util.system.getResourceColor
import eu.kanade.tachiyomi.util.system.timeSpanFromNow
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.i18n.MR
import yokai.util.lang.getString
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.time.Clock
import kotlin.time.Instant

class ChapterUtil {
    companion object {

        private val decimalFormat = DecimalFormat(
            "#.###",
            DecimalFormatSymbols()
                .apply { decimalSeparator = '.' },
        )

        fun formatChapterNumber(chapterNumber: Double): String =
            decimalFormat.format(chapterNumber)

        fun relativeDate(chapter: Chapter): String? {
            return when (chapter.date_upload > 0) {
                true -> chapter.date_upload.timeSpanFromNow
                false -> null
            }
        }

        fun setTextViewForChapter(
            textView: TextView,
            chapter: Chapter,
            showBookmark: Boolean = true,
            hideStatus: Boolean = false,
            isDetails: Boolean = false,
        ) {
            val context = textView.context
            textView.setTextColor(chapterColor(context, chapter, hideStatus, isDetails))
            if (!hideStatus && showBookmark) {
                setBookmark(textView, chapter)
            }
        }

        private fun setBookmark(textView: TextView, chapter: Chapter) {
            if (chapter.bookmark) {
                val context = textView.context
                val drawable = VectorDrawableCompat.create(
                    textView.resources,
                    R.drawable.ic_bookmark_24dp,
                    context.theme,
                )
                drawable?.setBounds(0, 0, textView.textSize.toInt(), textView.textSize.toInt())
                textView.setCompoundDrawablesRelative(
                    drawable,
                    null,
                    null,
                    null,
                )
                TextViewCompat.setCompoundDrawableTintList(
                    textView,
                    ColorStateList.valueOf(bookmarkedColor(context)),
                )
                textView.compoundDrawablePadding = 3.dpToPx
                textView.translationX = (-2f).dpToPxEnd(textView.resources)
            } else {
                textView.setCompoundDrawablesRelative(null, null, null, null)
                textView.translationX = 0f
            }
        }

        fun chapterColor(context: Context, chapter: Chapter, hideStatus: Boolean = false, secondary: Boolean = false): Int {
            return when {
                hideStatus -> unreadColor(context, secondary)
                chapter.read -> readColor(context)
                else -> unreadColor(context, secondary)
            }
        }

        fun readColor(context: Context, chapter: Chapter): Int {
            return when {
                chapter.read -> readColor(context)
                else -> unreadColor(context)
            }
        }

        fun bookmarkColor(context: Context, chapter: Chapter): Int {
            return when {
                chapter.bookmark -> bookmarkedColor(context)
                else -> readColor(context)
            }
        }

        private fun readColor(context: Context): Int = context.contextCompatColor(R.color.read_chapter)

        private fun unreadColor(context: Context, secondary: Boolean = false): Int {
            val color = context.getResourceColor(R.attr.colorOnSurface)
            // 78% alpha for chapter details, 100% for chapter number/title
            return ColorUtils.setAlphaComponent(color, if (secondary) 198 else 255)
        }

        private fun bookmarkedColor(context: Context): Int = context.getResourceColor(R.attr.colorSecondary)

        private val volumeRegex = Regex("""(vol|volume)\.? *([0-9]+)?""", RegexOption.IGNORE_CASE)
        private val seasonRegex = Regex("""(Season |S)([0-9]+)?""")

        fun getGroupNumber(chapter: Chapter): Int? {
            chapter.volume?.toDoubleOrNull()?.let { return it.toInt() }
            val groups = volumeRegex.find(chapter.name)?.groups
            if (groups != null) return groups[2]?.value?.toIntOrNull()
            val seasonGroups = seasonRegex.find(chapter.name)?.groups
            if (seasonGroups != null) return seasonGroups[2]?.value?.toIntOrNull()
            return null
        }

        private fun getVolumeNumber(chapter: Chapter): Int? {
            chapter.volume?.toDoubleOrNull()?.let { return it.toInt() }
            val groups = volumeRegex.find(chapter.name)?.groups
            if (groups != null) return groups[2]?.value?.toIntOrNull()
            return null
        }

        private fun getSeasonNumber(chapter: Chapter): Int? {
            val groups = seasonRegex.find(chapter.name)?.groups
            if (groups != null) return groups[2]?.value?.toIntOrNull()
            return null
        }

        fun hasMultipleVolumes(chapters: List<Chapter>): Boolean {
            val volumeSet = mutableSetOf<Int>()
            chapters.forEach {
                val volNum = getVolumeNumber(it)
                if (volNum != null) {
                    volumeSet.add(volNum)
                    if (volumeSet.size >= 2) return true
                }
            }
            return false
        }

        fun hasMultipleSeasons(chapters: List<Chapter>): Boolean {
            val volumeSet = mutableSetOf<Int>()
            chapters.forEach {
                val volNum = getSeasonNumber(it)
                if (volNum != null) {
                    volumeSet.add(volNum)
                    if (volumeSet.size >= 2) return true
                }
            }
            return false
        }

        fun hasTensOfChapters(chapters: List<ChapterItem>): Boolean {
            return chapters.size > 20
        }

        const val scanlatorSeparator = " [.] "

        fun getScanlators(scanlators: String?): List<String> {
            if (scanlators.isNullOrBlank()) return emptyList()
            return scanlators.split(scanlatorSeparator).distinct()
        }

        fun getScanlatorString(scanlators: Set<String>): String {
            if (scanlators.isEmpty()) return ""
            return scanlators.toList().sorted().joinToString(scanlatorSeparator)
        }

        fun Chapter.preferredChapterName(context: Context, manga: Manga, preferences: PreferencesHelper): String {
            val title = if (manga.hideChapterTitle(preferences) && isRecognizedNumber) {
                val number = formatChapterNumber(chapter_number.toDouble())
                context.getString(MR.strings.chapter_, number)
            } else {
                name
            }
            return if (needsUnlocking() && !title.startsWith(LOCK)) "$LOCK $title" else title
        }

        private const val LOCK = "🔒"

        fun SChapter.needsUnlocking(now: Instant = Clock.System.now()): Boolean = when (val access = contentAccess) {
            SChapter.ContentAccess.Open, SChapter.ContentAccess.Unlocked -> false
            SChapter.ContentAccess.Locked -> true
            is SChapter.ContentAccess.Scheduled -> access.unlockAt > now
        }

        /** What the source tells about the chapter besides its name, date and group. */
        fun sourceDetails(context: Context, chapter: Chapter, sourceLang: String?): String {
            val access = chapter.contentAccess
            val facts = listOfNotNull(
                if (access is SChapter.ContentAccess.Scheduled && chapter.needsUnlocking()) {
                    val time = DateUtils.formatDateTime(
                        context,
                        access.unlockAt.toEpochMilliseconds(),
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
                    )
                    context.getString(MR.strings.chapter_unlocks_, time)
                } else {
                    null
                },
                chapter.volume?.let { context.getString(MR.strings.chapter_volume_, it) },
                chapter.language?.takeIf { it != sourceLang?.lowercase() }?.let(LocaleHelper::getLocalizedDisplayName),
                chapter.stats.views?.let { countText(context, MR.plurals.views_, it) },
                chapter.stats.likes?.let { countText(context, MR.plurals.likes_, it) },
            )
            // Lines break between facts, not inside one
            val line = facts.joinToString(" • ") { it.replace(' ', '\u00A0') }.ifEmpty { null }
            return listOfNotNull(line, chapter.note).joinToString("\n")
        }

        fun countText(context: Context, plural: PluralsResource, count: Long): String {
            val format = CompactDecimalFormat.getInstance(Locale.getDefault(), CompactDecimalFormat.CompactStyle.SHORT)
            return context.getString(plural, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), format.format(count))
        }

        @Composable
        fun Chapter.preferredChapterName(manga: Manga): String {
            val preferences: PreferencesHelper = Injekt.get()
            val context = LocalContext.current
            return preferredChapterName(context, manga, preferences)
        }
    }
}
