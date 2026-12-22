package eu.kanade.tachiyomi.ui.manga

import android.view.ActionMode
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.ItemTouchHelper
import dev.icerock.moko.resources.StringResource
import dev.icerock.moko.resources.compose.stringResource
import eu.davidea.flexibleadapter.items.IFlexible
import eu.kanade.tachiyomi.R
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.ui.manga.chapter.BaseChapterAdapter
import eu.kanade.tachiyomi.ui.manga.chapter.ChapterItem
import eu.kanade.tachiyomi.ui.manga.chapter.MissingChaptersItem
import eu.kanade.tachiyomi.ui.reader.viewer.calculateChapterDifference
import eu.kanade.tachiyomi.util.chapter.ChapterUtil
import eu.kanade.tachiyomi.util.system.isLTR
import uy.kohesive.injekt.injectLazy
import yokai.domain.ui.UiPreferences
import yokai.i18n.MR
import yokai.util.lang.getString
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols

class MangaDetailsAdapter(
    val controller: MangaDetailsController,
) : BaseChapterAdapter<IFlexible<*>>(controller) {

    val preferences: PreferencesHelper by injectLazy()
    val uiPreferences: UiPreferences by injectLazy()

    val hasShownSwipeTut
        get() = preferences.shownChapterSwipeTutorial()

    var items: List<ChapterItem> = emptyList()
        private set

    /** Shared by every row so the titles line up, null when no chapter has a thumbnail. */
    var thumbnailRatio: Double? = null
        private set

    val delegate: MangaDetailsInterface = controller
    val presenter = controller.presenter

    val decimalFormat = DecimalFormat(
        "#.###",
        DecimalFormatSymbols()
            .apply { decimalSeparator = '.' },
    )

    fun setChapters(items: List<ChapterItem>?) {
        this.items = items ?: emptyList()
        val ratios = this.items.mapNotNull { it.thumbnail?.aspectRatio }.sorted()
        thumbnailRatio = ratios.getOrNull(ratios.size / 2)
        performFilter()
    }

    fun indexOf(item: ChapterItem): Int {
        return items.indexOf(item)
    }

    fun indexOf(chapterId: Long): Int {
        return currentItems.indexOfFirst { it is ChapterItem && it.id == chapterId }
    }

    fun performFilter() {
        val s = getFilter(String::class.java)
        val filteredItems = if (s.isNullOrBlank()) {
            items
        } else {
            items.filter { it.name.contains(s, true) }
        }
        updateDataSet(withMissingChapterSeparators(filteredItems))
    }

    private fun withMissingChapterSeparators(chapterList: List<ChapterItem>): List<IFlexible<*>> {
        if (uiPreferences.hideChapterMissingCount().get() || chapterList.isEmpty()) {
            return chapterList
        }

        // The list may be sorted ascending or descending by chapter number, so the
        // earliest chapter can be sitting at either end of it.
        val earliestAtStart = chapterList.first().chapter_number <= chapterList.last().chapter_number
        val earliestChapterItem = if (earliestAtStart) chapterList.first() else chapterList.last()
        val leadingMissingCount = calculateChapterDifference(earliestChapterItem.chapter_number, 0f).toInt()

        val result = ArrayList<IFlexible<*>>(chapterList.size + 1)
        if (earliestAtStart && leadingMissingCount > 0) {
            result.add(MissingChaptersItem(leadingMissingCount))
        }
        chapterList.forEachIndexed { index, chapterItem ->
            if (index > 0) {
                val previousChapterItem = chapterList[index - 1]
                val (higherChapterItem, lowerChapterItem) =
                    if (chapterItem.chapter_number >= previousChapterItem.chapter_number) {
                        chapterItem to previousChapterItem
                    } else {
                        previousChapterItem to chapterItem
                    }
                val missingCount = calculateChapterDifference(
                    higherChapterItem.chapter_number,
                    lowerChapterItem.chapter_number,
                ).toInt()
                if (missingCount > 0) {
                    result.add(MissingChaptersItem(missingCount))
                }
            }
            result.add(chapterItem)
        }
        if (!earliestAtStart && leadingMissingCount > 0) {
            result.add(MissingChaptersItem(leadingMissingCount))
        }
        return result
    }

    override fun onItemSwiped(position: Int, direction: Int) {
        super.onItemSwiped(position, direction)
        when (direction) {
            ItemTouchHelper.RIGHT -> if (recyclerView.resources.isLTR) {
                controller.bookmarkChapter(position)
            } else {
                controller.toggleReadChapter(position)
            }

            ItemTouchHelper.LEFT -> if (recyclerView.resources.isLTR) {
                controller.toggleReadChapter(position)
            } else {
                controller.bookmarkChapter(position)
            }
        }
    }

    override fun onCreateBubbleText(position: Int): String {
        val chapter =
            getItem(position) as? ChapterItem ?: return recyclerView.context.getString(MR.strings.top)
        return when (val scrollType = presenter.scrollType) {
            MangaDetailsPresenter.MULTIPLE_VOLUMES, MangaDetailsPresenter.MULTIPLE_SEASONS -> {
                val volume = ChapterUtil.getGroupNumber(chapter)
                if (volume != null) {
                    recyclerView.context.getString(
                        if (scrollType == MangaDetailsPresenter.MULTIPLE_SEASONS) {
                            MR.strings.season_
                        } else {
                            MR.strings.volume_
                        },
                        volume,
                    )
                } else {
                    getChapterName(chapter)
                }
            }

            MangaDetailsPresenter.TENS_OF_CHAPTERS -> recyclerView.context.getString(
                MR.strings.chapters_,
                get10sRange(chapter.chapter_number),
            )

            else -> getChapterName(chapter)
        }
    }

    private fun getChapterName(item: ChapterItem): String {
        return if (item.chapter_number > 0) {
            recyclerView.context.getString(
                MR.strings.chapter_,
                decimalFormat.format(item.chapter_number),
            )
        } else {
            item.name
        }
    }

    private fun get10sRange(value: Float): String {
        val number = value.toInt()
        return if (number < 10) {
            "0-9"
        } else {
            val hundred = number / 10
            "${hundred}0-${hundred + 1}9"
        }
    }

    interface MangaDetailsInterface : MangaHeaderInterface, DownloadInterface

    interface MangaHeaderInterface {
        fun coverColor(): Int?
        fun pageBackgroundColor(): Int?
        fun accentColor(): Int?
        fun mangaPresenter(): MangaDetailsPresenter
        fun prepareToShareManga()
        fun openInWebView()
        fun startDownloadRange(position: Int)
        fun readNextChapter(readingButton: View)
        fun topCoverHeight(): Int
        fun showFloatingActionMode(view: TextView, content: String? = null, isTag: Boolean = false)
        fun showChapterFilter()
        fun favoriteManga(longPress: Boolean)
        fun copyContentToClipboard(content: String, label: StringResource, useToast: Boolean = false)
        fun copyContentToClipboard(content: String, label: Int, useToast: Boolean = false)
        fun customActionMode(view: TextView): ActionMode.Callback
        fun copyContentToClipboard(content: String, label: String?, useToast: Boolean = false)
        fun zoomImageFromThumb(thumbView: View)
        fun showCoverContextMenu(view: View)
        fun showTrackingSheet()
        fun showNextUpdateDialog()
        fun updateScroll()
        fun setFavButtonPopup(popupView: View)
        fun openRelatedManga(manga: eu.kanade.tachiyomi.domain.manga.models.Manga)
        fun openRelatedMangaScreen()
    }
}
