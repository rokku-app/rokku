package yokai.domain.extension.repo.interactor

import eu.kanade.tachiyomi.data.backup.models.BackupExtensionRepo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import yokai.domain.extension.repo.model.ExtensionRepo

class NormalizeRepoUrlTest {

    private val base = "https://raw.githubusercontent.com/keiyoushi/extensions/repo"

    @Test
    fun `mihon extension store index url restores to the base url`() {
        assertEquals(base, CreateExtensionRepo.normalizeToBaseUrl("https://github.com/keiyoushi/extensions/raw/repo/index.pb"))
    }

    @Test
    fun `legacy and repo json urls restore to the base url`() {
        assertEquals(base, CreateExtensionRepo.normalizeToBaseUrl("$base/index.min.json"))
        assertEquals(base, CreateExtensionRepo.normalizeToBaseUrl("$base/repo.json"))
    }

    @Test
    fun `rokku backup url round trips to the base url`() {
        val backup = BackupExtensionRepo.copyFrom(ExtensionRepo(base, "Keiyoushi", "KEI", "https://keiyoushi.github.io", "key"))
        assertEquals("$base/repo.json", backup.baseUrl)
        assertEquals(base, CreateExtensionRepo.normalizeToBaseUrl(backup.baseUrl))
    }

    @Test
    fun `keyboard capitalized scheme and host are normalized, path case is kept`() {
        assertEquals(base, CreateExtensionRepo.normalizeToBaseUrl("Https://GitHub.com/keiyoushi/extensions/raw/repo/index.pb"))
        assertEquals("https://example.com/Repo/index.pb", CreateExtensionRepo.normalizeIndexUrl("HTTPS://Example.COM/Repo/index.pb"))
    }

    @Test
    fun `base url is kept`() {
        assertEquals(base, CreateExtensionRepo.normalizeToBaseUrl(base))
    }

    @Test
    fun `non https url is rejected`() {
        assertNull(CreateExtensionRepo.normalizeToBaseUrl("http://example.com/repo"))
    }
}
