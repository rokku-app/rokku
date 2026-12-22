package yokai.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.db.SqlDriver
import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.data.database.models.MangaImpl
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import yokai.core.di.createDatabaseDriver
import yokai.data.chapter.ChapterRepositoryImpl
import yokai.data.manga.MangaRepositoryImpl
import yokai.domain.chapter.models.ChapterDetails
import yokai.domain.chapter.models.ChapterUpdate
import yokai.domain.manga.models.MangaDetails
import yokai.domain.manga.models.MangaUpdate
import kotlin.time.Instant

@RunWith(AndroidJUnit4::class)
class SourceDetailsStorageTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "source-details-test.db"

    private lateinit var driver: SqlDriver
    private lateinit var database: Database
    private lateinit var mangas: MangaRepositoryImpl
    private lateinit var chapters: ChapterRepositoryImpl

    private val details = MangaDetails(
        altTitles = listOf("Other, with a comma", "\"quoted\""),
        language = "en",
        originalLanguage = "ja",
        contentRating = SManga.ContentRating.Mature,
        rating = SManga.Rating(87, 1200),
        readingMode = SManga.ReadingMode.LongStrip,
        externalLinks = listOf(SManga.ExternalLink("Site", "https://example.org")),
        extraInfo = listOf(SManga.ExtraInfo("Studio", "Someone")),
        trackers = mapOf(SManga.Tracker.AniList to "12"),
        stats = SManga.Stats(views = 5_000_000_000),
    )
    private val chapterDetails = ChapterDetails(
        volume = "3",
        language = "en",
        contentAccess = SChapter.ContentAccess.Scheduled(Instant.fromEpochMilliseconds(1_800_000_000_123)),
        note = "Free next week",
        thumbnail = SChapter.Thumbnail("https://example.org/1.jpg", 1.7777),
        stats = SChapter.Stats(views = 10, likes = 1),
    )

    @Before
    fun setUp() {
        context.deleteDatabase(name)
        driver = createDatabaseDriver(context, name)
        database = Database(driver)
        val handler = AndroidDatabaseHandler(database, driver)
        mangas = MangaRepositoryImpl(handler)
        chapters = ChapterRepositoryImpl(handler)
    }

    @After
    fun tearDown() {
        driver.close()
        context.deleteDatabase(name)
    }

    private fun manga(details: MangaDetails?) = MangaImpl(source = 1, url = "/manga").apply {
        ogTitle = "Manga"
        this.details = details
    }

    @Test
    fun mangaDetailsAreStoredKeptAndCleared() = runBlocking {
        mangas.insert(manga(null).apply { url = "/first" })
        val id = mangas.insert(manga(details))!!
        assertEquals("/manga", mangas.getMangaById(id)!!.url)
        assertEquals(details, mangas.getDetails(id))

        mangas.update(MangaUpdate(id, title = "Renamed"))
        assertEquals(details, mangas.getDetails(id))

        mangas.update(MangaUpdate(id, details = MangaDetails.EMPTY))
        assertEquals(MangaDetails.EMPTY, mangas.getDetails(id))
    }

    @Test
    fun mangaDetailsGoWithTheirManga() = runBlocking {
        val id = mangas.insert(manga(details))!!
        database.mangasQueries.deleteNotInLibraryBySourceIds(listOf(1))
        assertNull(mangas.getMangaById(id))
        assertNull(mangas.getDetails(id))
    }

    @Test
    fun chapterDetailsAreStoredKeptAndCleared() = runBlocking {
        val mangaId = mangas.insert(manga(null))!!
        val chapter = ChapterImpl().apply {
            manga_id = mangaId
            url = "/chapter"
            name = "Chapter"
            setDetails(chapterDetails)
        }
        val id = chapters.insertBulk(listOf(chapter)).single().id!!
        suspend fun saved() = ChapterDetails.of(chapters.getChapterById(id)!!)
        assertEquals(chapterDetails, saved())

        chapters.update(ChapterUpdate(id, read = true))
        assertEquals(chapterDetails, saved())

        chapters.update(ChapterUpdate(id, details = ChapterDetails()))
        assertEquals(ChapterDetails(), saved())
        assertEquals(true, chapters.getChapterById(id)!!.read)
    }
}
