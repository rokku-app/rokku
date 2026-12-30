package eu.kanade.tachiyomi.ui.reader

import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.ReaderChapter
import eu.kanade.tachiyomi.ui.reader.model.ReaderPage
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChapterFinishWatcherTest {
    private var finished = 0

    private fun pages(chapterId: Long, count: Int): List<ReaderPage> {
        val chapter = ReaderChapter(mockk<Chapter> { every { id } returns chapterId })
        val pages = List(count) { ReaderPage(it).apply { this.chapter = chapter } }
        chapter.state = ReaderChapter.State.Loaded(pages)
        return pages
    }

    private fun TestScope.select(watcher: ChapterFinishWatcher, page: ReaderPage, extra: Boolean = false): Boolean =
        watcher.onPageSelected(page, extra) { finished++ }.also { runCurrent() }

    @Test
    fun `a loaded last page finishes the chapter straight away`() = runTest {
        val watcher = ChapterFinishWatcher(backgroundScope)
        val pages = pages(1, 3).onEach { it.status = Page.State.Ready }
        assertFalse(select(watcher, pages[1]))
        assertTrue(select(watcher, pages[2]))
        assertTrue(select(watcher, pages[1], extra = true))
        assertEquals(0, finished)
    }

    @Test
    fun `a last page that fails only finishes the chapter once a retry works`() = runTest {
        val watcher = ChapterFinishWatcher(backgroundScope)
        val page = pages(1, 1).single()
        assertFalse(select(watcher, page))
        page.status = Page.State.Error
        runCurrent()
        assertEquals(0, finished)
        page.status = Page.State.Ready
        runCurrent()
        assertEquals(1, finished)
    }

    @Test
    fun `going back before the last page loads doesn't finish the chapter`() = runTest {
        val watcher = ChapterFinishWatcher(backgroundScope)
        val pages = pages(1, 3)
        assertFalse(select(watcher, pages[2]))
        assertFalse(select(watcher, pages[1]))
        pages[2].status = Page.State.Ready
        runCurrent()
        assertEquals(0, finished)
    }

    @Test
    fun `each chapter waits for its own last page`() = runTest {
        val watcher = ChapterFinishWatcher(backgroundScope)
        val first = pages(1, 3)
        val second = pages(2, 1)
        select(watcher, first[2])
        select(watcher, second[0])
        select(watcher, first[1])
        first[2].status = Page.State.Ready
        second[0].status = Page.State.Ready
        runCurrent()
        assertEquals(1, finished)
    }
}
