package eu.kanade.tachiyomi.ui.manga

import eu.kanade.tachiyomi.data.database.models.MangaImpl
import eu.kanade.tachiyomi.data.database.models.defaultReaderType
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.ui.reader.settings.ReadingModeType
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import org.junit.jupiter.api.Test
import yokai.domain.manga.models.MangaDetails

class SourceMangaDetailsTest {

    @Test
    fun `text from the source is not read as markdown`() {
        "a *b*\n[c](d) <e>".escapeMarkdown() shouldBe "a \\*b\\* \\[c\\]\\(d\\) \\<e\\>"
    }

    @Test
    fun `only web addresses become links`() {
        SManga.ExternalLink("Site", "https://example.org/a b>").toMarkdown() shouldBe
            "[Site](<https://example.org/a%20b%3E>)"
        SManga.ExternalLink("Raw", "https://example.org", "ko").toMarkdown() shouldStartWith
            "[Raw](<https://example.org>) \\("
        SManga.ExternalLink("App", "intent://example.org").toMarkdown() shouldBe "App"
    }

    @Test
    fun `reading mode given by the source wins over the tags`() {
        val manga = MangaImpl(source = 1, url = "/manga").apply {
            title = "Manga"
            genre = "Webtoon"
            details = MangaDetails(readingMode = SManga.ReadingMode.RightToLeft)
        }
        manga.defaultReaderType() shouldBe ReadingModeType.RIGHT_TO_LEFT.flagValue
    }

    @Test
    fun `tracker entry matches by number or by the end of its address`() {
        val entry = TrackSearch.create(1).apply {
            media_id = 12
            tracking_url = "https://example.org/manga/some-slug/"
        }
        entry.isEntry("12") shouldBe true
        entry.isEntry("some-slug") shouldBe true
        entry.isEntry("1") shouldBe false
    }
}
