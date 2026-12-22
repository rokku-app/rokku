package eu.kanade.tachiyomi.source.model

import android.net.Uri
import eu.kanade.tachiyomi.data.database.models.MangaImpl
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class SourceApi17Test {

    private val manga = SManga.create().apply {
        url = "/manga"
        title = "Manga"
    }
    private val chapter = SChapter.create().apply {
        url = "/chapter"
        name = "Chapter"
    }

    @Test
    fun `number text is kept in chapter_number`() {
        mapOf(
            "1" to 1f,
            "1.5" to 1.5f,
            "12b" to 12.2f,
            "1.5b" to 1.5f,
            "0" to 0f,
            "nan" to -1f,
            "" to -1f,
            "?" to -1f,
            "NaN" to -1f,
            "Infinity" to -1f,
            "-1" to -1f,
            null to -2f,
        ).forEach { (text, expected) ->
            chapter.number = text
            chapter.chapter_number shouldBe expected
        }
    }

    @Test
    fun `chapter_number reads back as number text`() {
        mapOf(1f to "1", 10.1f to "10.1", 100f to "100", 0f to "0", -1f to "nan", Float.NaN to "nan", -2f to null)
            .forEach { (number, expected) ->
                chapter.chapter_number = number
                chapter.number shouldBe expected
            }
    }

    @Test
    fun `scanlators are stored joined the way extensions joined them`() {
        chapter.scanlators.shouldBeEmpty()
        chapter.scanlators = listOf("A", "B")
        chapter.scanlator shouldBe "A, B"
        chapter.scanlators.shouldContainExactly("A", "B")
        chapter.scanlators = emptyList()
        chapter.scanlator shouldBe null
    }

    @Test
    fun `genres are backed by genre`() {
        manga.genres.shouldBeEmpty()
        manga.genre = "Action,  Drama, , Action"
        manga.genres.shouldContainExactly("Action", "Drama")
        manga.genres = emptyList()
        manga.genre shouldBe null

        val dbManga = MangaImpl().apply { genres = listOf("Action", "Drama") }
        dbManga.ogGenre shouldBe "Action, Drama"
    }

    @Test
    fun `update made with callbacks only runs the ones asked for`() = runBlocking<Unit> {
        val update = SMangaUpdate(
            manga = { error("Details must not be fetched") },
            chapters = { listOf(chapter) },
        )

        update.chapters().shouldContainExactly(chapter)
    }

    @Test
    fun `extensions built before 1_7 link to SMangaUpdate`() = runBlocking<Unit> {
        val type = SMangaUpdate::class.java
        val update = type.getConstructor(SManga::class.java, List::class.java).newInstance(manga, listOf(chapter))
        fun legacy(name: String, returns: Class<*>) =
            type.methods.single { it.name == name && it.returnType == returns }.invoke(update)

        legacy("getManga", SManga::class.java) shouldBe manga
        legacy("getChapters", List::class.java) shouldBe listOf(chapter)
        legacy("component1", SManga::class.java) shouldBe manga
        legacy("component2", List::class.java) shouldBe listOf(chapter)
        update.manga() shouldBe manga
        update.chapters() shouldBe listOf(chapter)
    }

    @Test
    fun `Keiyoushi detects callback updates but no page music`() {
        val callback = Function1::class.java
        SMangaUpdate::class.java.getConstructor(callback, callback, callback)
        assertThrows<NoSuchMethodException> { Page::class.java.getMethod("getMusicKey") }
    }

    @Test
    fun `pages can be made with and without an index`() {
        Page::class.java
            .getConstructor(Int::class.java, String::class.java, String::class.java, Uri::class.java)
            .newInstance(3, "url", "image", null)
            .index shouldBe 3

        val page = Page("url", "image", "music")
        page.url shouldBe "url"
        page.imageUrl shouldBe "image"
    }
}
