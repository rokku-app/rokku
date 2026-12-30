package eu.kanade.tachiyomi.ui.reader

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A chapter is finished when its last page is on screen and has loaded. Call from the main thread.
 */
class ChapterFinishWatcher(private val scope: CoroutineScope) {
    private val waiting = mutableMapOf<Long?, Job>()

    /**
     * Returns whether [page] finishes its chapter now. If it's the end of the chapter but hasn't loaded yet,
     * [onLoaded] is called once it has, unless another page of the same chapter is selected first.
     */
    fun onPageSelected(page: ReaderPage, hasExtraPage: Boolean, onLoaded: suspend () -> Unit): Boolean {
        val chapterId = page.chapter.chapter.id
        waiting.remove(chapterId)?.cancel()

        val lastPage = page.chapter.pages?.lastOrNull() ?: return false
        val reachedEnd = (lastPage.index == page.index && page.firstHalf != true) ||
            (hasExtraPage && lastPage.index - 1 == page.index)
        if (!reachedEnd) return false
        // The chapter's own page is checked, as the second half of a split page has a status of its own
        if (lastPage.status == Page.State.Ready) return true

        waiting[chapterId] = scope.launch {
            lastPage.statusFlow.first { it == Page.State.Ready }
            withContext(NonCancellable) { onLoaded() }
        }
        return false
    }
}
