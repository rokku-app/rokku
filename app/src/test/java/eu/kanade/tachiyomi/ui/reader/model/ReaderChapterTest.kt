package eu.kanade.tachiyomi.ui.reader.model

import eu.kanade.tachiyomi.data.database.models.Chapter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReaderChapterTest {

    @Test
    fun `a negative requested page falls back to the first page`() {
        val chapter = ReaderChapter(Chapter.create())

        chapter.requestedPage = -294767231

        assertEquals(0, chapter.requestedPage)
    }
}
