package eu.kanade.tachiyomi.util.chapter

import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import yokai.domain.chapter.models.ChapterUpdate

class ChaptersAfterSyncTest {

    private fun chapter(id: Long?, url: String, upload: Long = 100, scanlator: String? = null) =
        ChapterImpl().apply {
            this.id = id
            this.url = url
            this.name = url
            this.date_upload = upload
            this.date_fetch = 50
            this.scanlator = scanlator
        }

    @Test
    fun `keeps unchanged chapters and appends added ones`() {
        val db = listOf(chapter(1, "a"), chapter(2, "b"))
        val added = listOf(chapter(null, "c"))

        val result = chaptersAfterSync(db, emptyList(), emptyList(), added, emptySet())

        assertEquals(listOf("a", "b", "c"), result.map { it.url })
    }

    @Test
    fun `drops deleted chapters, including duplicates of a kept url`() {
        val duplicate = chapter(3, "a")
        val db = listOf(chapter(1, "a"), chapter(2, "b"), duplicate)

        val result = chaptersAfterSync(db, listOf(chapter(2, "b"), duplicate), emptyList(), emptyList(), emptySet())

        assertEquals(listOf(1L), result.map { it.id })
    }

    @Test
    fun `applies the new upload date of changed chapters without touching the db list`() {
        val original = chapter(1, "a", upload = 100)

        val result = chaptersAfterSync(
            listOf(original),
            emptyList(),
            listOf(ChapterUpdate(1, dateUpload = 999)),
            emptyList(),
            emptySet(),
        )

        assertEquals(999L, result.single().date_upload)
        assertEquals(50L, result.single().date_fetch)
        assertEquals(100L, original.date_upload)
    }

    @Test
    fun `leaves out excluded scanlators but keeps chapters without one`() {
        val db = listOf(chapter(1, "a", scanlator = "Hidden"), chapter(2, "b"))
        val added = listOf(chapter(null, "c", scanlator = "Hidden"), chapter(null, "d", scanlator = "Shown"))

        val result = chaptersAfterSync(db, emptyList(), emptyList(), added, setOf("Hidden"))

        assertEquals(listOf("b", "d"), result.map { it.url })
    }

    @Test
    fun `excluding the empty key leaves out chapters with a missing or blank scanlator`() {
        val db = listOf(chapter(1, "a"), chapter(2, "b", scanlator = " "), chapter(3, "c", scanlator = "Shown"))
        val added = listOf(chapter(null, "d", scanlator = ""))

        val result = chaptersAfterSync(db, emptyList(), emptyList(), added, setOf(NO_SCANLATOR))

        assertEquals(listOf("c"), result.map { it.url })
    }
}
