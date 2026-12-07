package eu.kanade.tachiyomi.util.chapter

import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.data.database.models.History
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TransferHistoryTest {

    private fun chapter(id: Long, number: Float, scanlator: String? = null) =
        ChapterImpl().apply {
            this.id = id
            this.url = "/$id"
            this.chapter_number = number
            this.scanlator = scanlator
        }

    private fun history(chapterId: Long, lastRead: Long) =
        History.create().apply {
            chapter_id = chapterId
            last_read = lastRead
            time_read = lastRead * 10
        }

    @Test
    fun `moves history to the chapter with the same number`() {
        val result = transferHistory(
            history = listOf(history(1, 5)),
            deleted = listOf(chapter(1, 3f)),
            added = listOf(chapter(10, 2f), chapter(11, 3f)),
        )

        assertEquals(listOf(Triple(11L, 5L, 50L)), result.map { Triple(it.chapter_id, it.last_read, it.time_read) })
    }

    @Test
    fun `prefers the same scanlator and moves each entry once`() {
        val result = transferHistory(
            history = listOf(history(1, 5), history(2, 7)),
            deleted = listOf(chapter(1, 3f, "A"), chapter(2, 3f, "B")),
            added = listOf(chapter(10, 3f, "B"), chapter(11, 3f, "A"), chapter(12, 3f, "C")),
        )

        assertEquals(listOf(10L to 7L, 11L to 5L), result.map { it.chapter_id to it.last_read })
    }

    @Test
    fun `skips unrecognized numbers`() {
        val result = transferHistory(
            history = listOf(history(1, 5)),
            deleted = listOf(chapter(1, -1f)),
            added = listOf(chapter(10, -1f)),
        )

        assertEquals(emptyList<History>(), result)
    }
}
