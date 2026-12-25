package eu.kanade.tachiyomi.data.library

import eu.kanade.tachiyomi.data.database.models.LibraryManga
import eu.kanade.tachiyomi.data.database.models.MangaImpl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LibraryUpdateCategoriesTest {

    // Entry 1 is in categories 1 and 2, with one row for each like the library query returns
    private val library = listOf(entry(1, 1), entry(1, 2), entry(2, 1), entry(3, 2), entry(4, 0))

    private fun entry(id: Long, category: Int) = LibraryManga(MangaImpl(id = id, url = "/$id"), category = category)

    private fun update(rows: List<LibraryManga>, included: Set<Int>, excluded: Set<Int>) =
        rows.inCategories(included, excluded).map { it.manga.id }

    @Test
    fun `every entry is updated once without categories set`() {
        assertEquals(listOf(1L, 2L, 3L, 4L), update(library, emptySet(), emptySet()))
    }

    @Test
    fun `entry in an excluded category is left out whatever the order of its rows`() {
        assertEquals(listOf(2L, 4L), update(library, emptySet(), setOf(2)))
        assertEquals(listOf(4L, 2L), update(library.reversed(), emptySet(), setOf(2)))
    }

    @Test
    fun `excluded category wins over an included one`() {
        assertEquals(listOf(2L), update(library, setOf(1), setOf(2)))
    }
}
