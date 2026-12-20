package eu.kanade.tachiyomi.ui.reader.viewer

import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import eu.kanade.tachiyomi.ui.reader.model.ViewerChapters

/**
 * Interface for implementing a viewer.
 */
interface BaseViewer {

    /**
     * Returns the view this viewer uses.
     */
    fun getView(): View

    /**
     * Destroys this viewer. Called when leaving the reader or swapping viewers.
     */
    fun destroy() {}

    /**
     * Tells this viewer to set the given [chapters] as active.
     */
    fun setChapters(chapters: ViewerChapters)

    /**
     * Tells this viewer to move to the given [page].
     */
    fun moveToPage(page: ReaderPage, animated: Boolean = true)

    /**
     * Moves to the next page.
     */
    fun moveToNext()

    /**
     * Moves to the previous page.
     */
    fun moveToPrevious()

    /**
     * Whether pages advance from right to left.
     */
    val isRightToLeft: Boolean get() = false

    /**
     * Whether this viewer scrolls continuously instead of turning whole pages.
     */
    val isScrollable: Boolean get() = false

    /**
     * Scrolls by [distance] pixels at once, if [isScrollable].
     */
    fun scrollBy(distance: Float) {}

    /**
     * Called from the containing activity when a key [event] is received. It should return true
     * if the event was handled, false otherwise.
     */
    fun handleKeyEvent(event: KeyEvent): Boolean

    /**
     * Called from the containing activity when a generic motion [event] is received. It should
     * return true if the event was handled, false otherwise.
     */
    fun handleGenericMotionEvent(event: MotionEvent): Boolean
}
