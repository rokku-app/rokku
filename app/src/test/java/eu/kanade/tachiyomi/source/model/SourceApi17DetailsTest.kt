package eu.kanade.tachiyomi.source.model

import eu.kanade.tachiyomi.data.backup.models.BackupChapter
import eu.kanade.tachiyomi.data.backup.models.BackupManga
import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import eu.kanade.tachiyomi.data.database.models.MangaImpl
import eu.kanade.tachiyomi.data.database.models.toChapter
import eu.kanade.tachiyomi.util.chapter.detailsChanged
import io.kotest.matchers.shouldBe
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromByteArray
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import org.junit.jupiter.api.Test
import yokai.domain.chapter.models.ChapterDetails
import yokai.domain.manga.models.MangaDetails
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import kotlin.time.Instant

@OptIn(ExperimentalSerializationApi::class)
class SourceApi17DetailsTest {

    private val details = MangaDetails(
        altTitles = listOf("Other, with a comma", "別名"),
        language = "en",
        originalLanguage = "ja",
        contentRating = SManga.ContentRating.Teen,
        rating = SManga.Rating(87, 1200),
        readingMode = SManga.ReadingMode.LongStrip,
        externalLinks = listOf(SManga.ExternalLink("Site", "https://example.org", "ja")),
        extraInfo = listOf(SManga.ExtraInfo("Studio", "Someone")),
        trackers = mapOf(SManga.Tracker.MyAnimeList to "12"),
        stats = SManga.Stats(views = 5_000_000_000, likes = 3, followers = 2),
    )
    private val chapterDetails = ChapterDetails(
        volume = "3",
        language = "en",
        contentAccess = SChapter.ContentAccess.Scheduled(Instant.fromEpochMilliseconds(1_800_000_000_000)),
        note = "Free next week",
        thumbnail = SChapter.Thumbnail("https://example.org/1.jpg", 1.5),
        stats = SChapter.Stats(views = 10, likes = 1),
    )

    private fun sourceManga() = SManga.create().apply {
        url = "/manga"
        title = "Manga"
        altTitles = details.altTitles
        language = details.language
        originalLanguage = details.originalLanguage
        contentRating = details.contentRating
        rating = details.rating
        readingMode = details.readingMode
        externalLinks = details.externalLinks
        extraInfo = details.extraInfo
        trackers = details.trackers
        stats = details.stats
    }

    private fun dbManga(details: MangaDetails?) = MangaImpl(id = 1, source = 1, url = "/manga").apply {
        ogTitle = "Manga"
        this.details = details
    }

    private fun dbChapter() = ChapterImpl().apply {
        url = "/chapter"
        name = "Chapter"
        setDetails(chapterDetails)
    }

    @Test
    fun `manga details reach the entry and the copy its source gets`() {
        val manga = dbManga(null).apply { copyFrom(sourceManga()) }

        manga.details shouldBe details
        manga.toMangaUpdate().details shouldBe details
        MangaDetails.of(manga.copy()) shouldBe details
    }

    @Test
    fun `details that were not loaded never overwrite the stored ones`() {
        dbManga(null).toMangaUpdate().details shouldBe null
        dbManga(details).apply { copyFrom(dbManga(null)) }.details shouldBe details
    }

    @Test
    fun `details the source no longer gives are cleared`() {
        val plain = SManga.create().apply {
            url = "/manga"
            title = "Manga"
        }
        dbManga(details).apply { copyFrom(plain) }.details shouldBe MangaDetails.EMPTY
    }

    @Test
    fun `values that make no sense are dropped`() {
        val manga = SManga.create().apply {
            altTitles = listOf(" A ", "A", "")
            rating = SManga.Rating(140, -1)
            stats = SManga.Stats(views = -1)
        }
        MangaDetails.of(manga) shouldBe MangaDetails(altTitles = listOf("A"), rating = SManga.Rating(100))

        val chapter = SChapter.create().apply {
            volume = "nan"
            note = " "
            thumbnail = SChapter.Thumbnail("https://example.org/1.jpg", Double.NaN)
        }
        ChapterDetails.of(chapter) shouldBe
            ChapterDetails(thumbnail = SChapter.Thumbnail("https://example.org/1.jpg", 1.0))
    }

    @Test
    fun `chapter details survive every kind of copy`() {
        ChapterDetails.of(dbChapter().copy()) shouldBe chapterDetails
        ChapterDetails.of((dbChapter() as SChapter).toChapter()) shouldBe chapterDetails
    }

    @Test
    fun `entries and chapters can still be saved in a screen's state`() {
        MangaDetails.of(javaRoundTrip(sourceManga())) shouldBe details
        listOf(
            chapterDetails.contentAccess,
            SChapter.ContentAccess.Open,
            SChapter.ContentAccess.Unlocked,
            SChapter.ContentAccess.Locked,
        ).forEach { access ->
            val chapter = javaRoundTrip(dbChapter().apply { contentAccess = access })
            ChapterDetails.of(chapter) shouldBe chapterDetails.copy(contentAccess = access)
        }
    }

    @Test
    fun `an access that can't be read back is locked`() {
        fun access(code: Long) = ChapterDetails.of(null, null, code, null, null, null, null, null, null).contentAccess

        access(0) shouldBe SChapter.ContentAccess.Open
        access(3) shouldBe SChapter.ContentAccess.Locked
        access(99) shouldBe SChapter.ContentAccess.Locked
    }

    @Test
    fun `library updates don't rewrite chapters for their counts alone`() {
        val counted = chapterDetails.copy(stats = SChapter.Stats(views = 11, likes = 1))

        detailsChanged(chapterDetails, counted, refreshCounts = true) shouldBe true
        detailsChanged(chapterDetails, counted, refreshCounts = false) shouldBe false
        detailsChanged(chapterDetails, counted.copy(note = null), refreshCounts = false) shouldBe true
    }

    @Test
    fun `details survive a backup`() {
        val chapter = with(chapterDetails) {
            BackupChapter.mapper(
                1, 1, "/chapter", "Chapter", null, false, false, 0, 0, 1.0, 0, 0, 0, "{}",
                volume, language, 3, 1_800_000_000_000, note, thumbnail?.url, thumbnail?.aspectRatio, stats.views,
                stats.likes,
            )
        }
        val backup = BackupManga(source = 1, url = "/manga", title = "Manga", chapters = listOf(chapter))
            .apply { setDetails(details) }

        val bytes = ProtoBuf.encodeToByteArray(backup)
        val restored = ProtoBuf.decodeFromByteArray<BackupManga>(bytes)

        restored.getMangaImpl().details shouldBe details
        ChapterDetails.of(restored.getChaptersImpl().single()) shouldBe chapterDetails

        val mihon = ProtoBuf.decodeFromByteArray<MihonManga>(bytes)
        mihon.altTitles shouldBe details.altTitles
        mihon.contentRating shouldBe 1
        mihon.readingMode shouldBe 2
        mihon.trackers shouldBe mapOf("myanimelist" to "12")
        mihon.externalLinks.single().url shouldBe "https://example.org"
        mihon.chapters.single().contentAccess shouldBe 3
        mihon.chapters.single().unlockAt shouldBe 1_800_000_000_000
        mihon.chapters.single().thumbnailAspectRatio shouldBe 1.5
    }

    @Test
    fun `a backup without details restores none`() {
        val bytes = ProtoBuf.encodeToByteArray(
            BackupManga(source = 1, url = "/manga", chapters = listOf(BackupChapter("/chapter", "Chapter"))),
        )
        val restored = ProtoBuf.decodeFromByteArray<BackupManga>(bytes)

        restored.getMangaImpl().details shouldBe MangaDetails.EMPTY
        ChapterDetails.of(restored.getChaptersImpl().single()) shouldBe ChapterDetails()
    }

    private inline fun <reified T : Any> javaRoundTrip(value: T): T {
        val bytes = ByteArrayOutputStream().also { ObjectOutputStream(it).writeObject(value) }.toByteArray()
        return ObjectInputStream(ByteArrayInputStream(bytes)).readObject() as T
    }

    // Declared as Mihon does, to notice when the two stop reading each other's backups
    @Serializable
    private class MihonManga(
        @ProtoNumber(16) val chapters: List<MihonChapter> = emptyList(),
        @ProtoNumber(114) val altTitles: List<String> = emptyList(),
        @ProtoNumber(117) val contentRating: Int? = null,
        @ProtoNumber(119) val readingMode: Int? = null,
        @ProtoNumber(122) val externalLinks: List<MihonLink> = emptyList(),
        @ProtoNumber(123) val trackers: Map<String, String> = emptyMap(),
    )

    @Serializable
    private class MihonLink(
        @ProtoNumber(1) val label: String,
        @ProtoNumber(2) val url: String,
        @ProtoNumber(3) val language: String? = null,
    )

    @Serializable
    private class MihonChapter(
        @ProtoNumber(18) val contentAccess: Int = 0,
        @ProtoNumber(20) val unlockAt: Long? = null,
        @ProtoNumber(22) val thumbnailAspectRatio: Double = 1.0,
    )
}
