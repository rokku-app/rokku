package eu.kanade.tachiyomi.data.backup

import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupHistory
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.backup.restore.restorers.MangaBackupRestorer
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.data.database.models.History
import eu.kanade.tachiyomi.data.database.models.MangaImpl
import eu.kanade.tachiyomi.data.library.CustomMangaManager
import eu.kanade.tachiyomi.domain.manga.models.Manga
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import yokai.domain.chapter.interactor.GetChapter
import yokai.domain.chapter.interactor.InsertChapter
import yokai.domain.chapter.interactor.UpdateChapter
import yokai.domain.chapter.models.ChapterUpdate
import yokai.domain.history.interactor.GetHistory
import yokai.domain.history.interactor.UpsertHistory
import yokai.domain.manga.interactor.GetManga
import yokai.domain.manga.interactor.UpdateManga
import yokai.domain.manga.models.MangaUpdate

class MangaBackupRestorerTest {

    private val customMangaManager = mockk<CustomMangaManager> { every { getManga(any()) } returns null }
    private val getManga = mockk<GetManga>()
    private val updateManga = mockk<UpdateManga>(relaxed = true)
    private val getChapter = mockk<GetChapter>()
    private val insertChapter = mockk<InsertChapter>()
    private val updateChapter = mockk<UpdateChapter>(relaxed = true)
    private val getHistory = mockk<GetHistory>()
    private val upsertHistory = mockk<UpsertHistory>(relaxed = true)

    private val mangaUpdates = mutableListOf<MangaUpdate>()
    private val chapterUpdates = mutableListOf<ChapterUpdate>()
    private val insertedChapters = mutableListOf<Chapter>()
    private val savedHistory = mutableListOf<History>()

    private val restorer = MangaBackupRestorer(
        customMangaManager = customMangaManager,
        getCategories = mockk(relaxed = true),
        setMangaCategories = mockk(relaxed = true),
        getChapter = getChapter,
        insertChapter = insertChapter,
        updateChapter = updateChapter,
        getManga = getManga,
        insertManga = mockk(relaxed = true),
        updateManga = updateManga,
        setExcludedScanlators = mockk(relaxed = true),
        getExcludedScanlators = mockk(relaxed = true),
        getScanlatorPriority = mockk(relaxed = true),
        setScanlatorPriority = mockk(relaxed = true),
        getHistory = getHistory,
        upsertHistory = upsertHistory,
        getTrack = mockk(relaxed = true),
        insertTrack = mockk(relaxed = true),
    )

    @BeforeEach
    fun setUp() {
        startKoin { modules(module { single { customMangaManager } }) }
    }

    @AfterEach
    fun tearDown() {
        stopKoin()
    }

    private suspend fun restore(
        backup: BackupManga,
        dbManga: Manga = dbManga(),
        dbChapters: List<Chapter> = emptyList(),
        dbHistory: List<History> = emptyList(),
    ) {
        coEvery { getManga.awaitByUrlAndSource(any(), any()) } returns dbManga
        coEvery { updateManga.await(capture(mangaUpdates)) } returns true
        coEvery { getChapter.awaitAll(any<Manga>(), any()) } answers {
            dbChapters.filterNot { secondArg<Boolean>() && it.scanlator == HIDDEN }
        }
        coEvery { updateChapter.awaitAll(any()) } answers {
            chapterUpdates += firstArg<List<ChapterUpdate>>()
            true
        }
        coEvery { insertChapter.awaitBulk(any()) } answers {
            firstArg<List<Chapter>>().also { insertedChapters += it }
        }
        coEvery { getHistory.awaitAllByMangaId(any()) } returns dbHistory
        coEvery { upsertHistory.awaitBulk(any()) } answers { savedHistory += firstArg<List<History>>() }

        var error: Throwable? = null
        restorer.restoreManga(backup, emptyList(), onComplete = {}, onError = { _, e -> error = e })
        error?.let { throw it }
    }

    private fun dbManga(favorite: Boolean = true, dateAdded: Long = 500) = MangaImpl(id = 1, source = 1, url = "/m").apply {
        title = "Manga"
        this.favorite = favorite
        date_added = dateAdded
        last_update = 900
    }

    private fun backupManga(
        favorite: Boolean = true,
        dateAdded: Long = 500,
        chapters: List<BackupChapter> = emptyList(),
        history: List<BackupHistory> = emptyList(),
    ) = BackupManga(
        source = 1,
        url = "/m",
        title = "Manga",
        favorite = favorite,
        dateAdded = dateAdded,
        chapters = chapters,
        history = history,
    )

    private fun dbChapter(lastPage: Int = 0, left: Int = 0, isRead: Boolean = false, group: String? = null) =
        ChapterImpl().apply {
            id = 10
            manga_id = 1
            url = "/c"
            name = "Chapter"
            read = isRead
            last_page_read = lastPage
            pages_left = left
            scanlator = group
        }

    private fun history(lastRead: Long, timeRead: Long) = History.create().apply {
        chapter_id = 10
        last_read = lastRead
        time_read = timeRead
    }

    @Test
    fun `library entry stays when the backup has it outside the library`() = runTest {
        restore(backupManga(favorite = false, dateAdded = 100))

        val update = mangaUpdates.first()
        assertEquals(true, update.favorite)
        assertEquals(500L, update.dateAdded)
        assertEquals(900L, update.lastUpdate)
    }

    @Test
    fun `entry outside the library joins it with the date of the backup`() = runTest {
        restore(backupManga(dateAdded = 700), dbManga(favorite = false, dateAdded = 500))

        val update = mangaUpdates.first()
        assertEquals(true, update.favorite)
        assertEquals(700L, update.dateAdded)
    }

    @Test
    fun `oldest known date is kept when both have the entry`() = runTest {
        restore(backupManga(dateAdded = 300))
        restore(backupManga(dateAdded = 0))

        assertEquals(listOf(300L, 500L), mangaUpdates.mapNotNull { it.dateAdded })
    }

    @Test
    fun `older backup does not move an unfinished chapter back`() = runTest {
        restore(
            backupManga(chapters = listOf(BackupChapter("/c", "Chapter", lastPageRead = 3, pagesLeft = 17))),
            dbChapters = listOf(dbChapter(lastPage = 12, left = 8)),
        )

        val update = chapterUpdates.single()
        assertEquals(12L, update.lastPageRead)
        assertEquals(8L, update.pagesLeft)
    }

    @Test
    fun `chapter read in the backup is restored as read`() = runTest {
        restore(
            backupManga(chapters = listOf(BackupChapter("/c", "Chapter", read = true))),
            dbChapters = listOf(dbChapter(lastPage = 12, left = 8)),
        )

        assertEquals(true, chapterUpdates.single().read)
    }

    @Test
    fun `chapter from a hidden group is updated instead of inserted again`() = runTest {
        restore(
            backupManga(chapters = listOf(BackupChapter("/c", "Chapter", scanlator = HIDDEN, read = true))),
            dbChapters = listOf(dbChapter(group = HIDDEN)),
        )

        assertEquals(emptyList<Chapter>(), insertedChapters)
        assertEquals(10L, chapterUpdates.single().id)
        coVerify(exactly = 0) { insertChapter.awaitBulk(any()) }
    }

    @Test
    fun `only the reading time missing from the database is added`() = runTest {
        val backup = backupManga(
            chapters = listOf(BackupChapter("/c", "Chapter")),
            history = listOf(BackupHistory("/c", lastRead = 50, readDuration = 60)),
        )

        listOf(60L, 45L, 90L).forEach { saved ->
            restore(backup, dbChapters = listOf(dbChapter()), dbHistory = listOf(history(80, saved)))
        }
        restore(backup, dbChapters = listOf(dbChapter()))

        assertEquals(listOf(0L, 15L, 0L, 60L), savedHistory.map { it.time_read })
        assertEquals(listOf(80L, 80L, 80L, 50L), savedHistory.map { it.last_read })
    }

    private companion object {
        const val HIDDEN = "Hidden"
    }
}
