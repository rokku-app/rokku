package yokai.domain.recents.interactor

import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.data.database.models.HistoryImpl
import eu.kanade.tachiyomi.data.database.models.MangaChapterHistory
import eu.kanade.tachiyomi.data.database.models.MangaImpl
import eu.kanade.tachiyomi.domain.manga.models.Manga
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import yokai.domain.chapter.ChapterRepository
import yokai.domain.history.HistoryRepository

class GetRecentsTest {

    private val historyRepository: HistoryRepository = mockk()
    private val getRecents = GetRecents(mockk<ChapterRepository>(), historyRepository)

    private fun entry(title: String) = MangaChapterHistory(MangaImpl().apply { this.title = title }, ChapterImpl(), HistoryImpl())

    private val history = listOf("Ёлка Тест", "One Piece", "ёлочка", "Éclair", "Другое").map(::entry)

    @Test
    fun `ascii search stays in the query`() = runTest {
        coEvery { historyRepository.getRecentsUngrouped(false, "one", 50L, 0L) } returns history.subList(1, 2)

        getRecents.awaitUngrouped(filterScanlators = false, isResuming = false, search = "one")
            .map { it.manga.title } shouldContainExactly listOf("One Piece")
    }

    @Test
    fun `search with non-ascii letters ignores their case`() = runTest {
        coEvery { historyRepository.getRecentsUngrouped(false, "", -1L, 0L) } returns history

        getRecents.awaitUngrouped(filterScanlators = false, isResuming = false, search = "ЁЛ")
            .map { it.manga.title } shouldContainExactly listOf("Ёлка Тест", "ёлочка")
        getRecents.awaitUngrouped(filterScanlators = false, isResuming = false, search = "éclair")
            .map { it.manga.title } shouldContainExactly listOf("Éclair")
        coVerify(exactly = 0) { historyRepository.getRecentsUngrouped(any(), "ЁЛ", any(), any()) }
    }

    @Test
    fun `search with non-ascii letters pages the filtered entries`() = runTest {
        val many = (1..120).map { entry("Тест $it") }
        coEvery { historyRepository.getRecentsBySeries(true, "", -1L, 0L) } returns many

        getRecents.awaitBySeries(filterScanlators = true, isResuming = false, search = "тест", offset = 50L)
            .map { it.manga.title } shouldContainExactly (51..100).map { "Тест $it" }
    }

    @Test
    fun `search with non-ascii letters finds both the original and the edited title`() = runTest {
        val edited = mockk<Manga> {
            every { ogTitle } returns "Éclair"
            every { title } returns "Тест"
        }
        coEvery { historyRepository.getRecentsUngrouped(false, "", -1L, 0L) } returns
            listOf(MangaChapterHistory(edited, ChapterImpl(), HistoryImpl()))

        listOf("éclair", "тест").forEach {
            getRecents.awaitUngrouped(filterScanlators = false, isResuming = false, search = it).size shouldBe 1
        }
    }
}
