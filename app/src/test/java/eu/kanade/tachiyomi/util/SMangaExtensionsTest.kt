package eu.kanade.tachiyomi.util

import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.util.manga.titleOrNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SMangaExtensionsTest {

    @Test
    fun `A title that was never set is null instead of a crash`() {
        SManga.create().titleOrNull shouldBe null
        SManga.create().apply { title = "Title" }.titleOrNull shouldBe "Title"
    }
}
