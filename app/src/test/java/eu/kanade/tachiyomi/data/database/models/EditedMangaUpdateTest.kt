package eu.kanade.tachiyomi.data.database.models

import eu.kanade.tachiyomi.data.library.CustomMangaManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import eu.kanade.tachiyomi.source.model.SManga
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

class EditedMangaUpdateTest {

    private val edits = MangaImpl(id = 1).apply {
        ogTitle = "Edited"
        ogAuthor = "Edited author"
        ogArtist = "Edited artist"
        ogDesc = "Edited description"
        ogGenre = "Edited genre"
        ogStatus = SManga.COMPLETED
    }

    @BeforeEach
    fun setUp() {
        val customMangaManager = mockk<CustomMangaManager> { every { getManga(any()) } returns edits }
        startKoin { modules(module { single { customMangaManager } }) }
    }

    @AfterEach
    fun tearDown() = stopKoin()

    private fun editedManga() = MangaImpl(id = 1, source = 1, url = "/manga").apply {
        favorite = true
        ogTitle = "Original"
        ogAuthor = "Author"
        ogArtist = "Artist"
        ogDesc = "Description"
        ogGenre = "Action, Drama"
        ogStatus = SManga.ONGOING
    }

    @Test
    fun `details edited by the user do not replace the original ones`() {
        val manga = editedManga()
        manga.title shouldBe "Edited"

        manga.shouldSaveOriginalDetails()
    }

    @Test
    fun `source returning the entry it was given does not replace the original details`() {
        val manga = editedManga()

        manga.copyFrom(manga.copy())

        manga.shouldSaveOriginalDetails()
    }

    private fun Manga.shouldSaveOriginalDetails() {
        val update = toMangaUpdate()
        update.title shouldBe "Original"
        update.author shouldBe "Author"
        update.artist shouldBe "Artist"
        update.description shouldBe "Description"
        update.genres shouldBe listOf("Action", "Drama")
        update.status shouldBe SManga.ONGOING
    }
}
