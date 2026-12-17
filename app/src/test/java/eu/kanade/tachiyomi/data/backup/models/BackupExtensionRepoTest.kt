package eu.kanade.tachiyomi.data.backup.models

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import yokai.domain.extension.repo.model.ExtensionRepo

class BackupExtensionRepoTest {

    private val base = "https://raw.githubusercontent.com/keiyoushi/extensions/repo"

    private fun backup(indexUrl: String, isLegacy: Boolean? = null) =
        BackupExtensionRepo(indexUrl, "Keiyoushi", "KEI", "https://keiyoushi.github.io", "key", isLegacy = isLegacy)

    @Test
    fun `mihon store backup keeps its index url`() {
        val repo = backup("https://github.com/keiyoushi/extensions/raw/repo/index.pb", isLegacy = false).getExtensionRepo()

        assertEquals(base, repo.baseUrl)
        assertEquals("https://github.com/keiyoushi/extensions/raw/repo/index.pb", repo.indexUrl)
        assertFalse(repo.isLegacy)
    }

    @Test
    fun `older rokku backup restores as a legacy repo`() {
        val repo = backup("$base/repo.json").getExtensionRepo()

        assertEquals(base, repo.baseUrl)
        assertEquals("$base/repo.json", repo.indexUrl)
        assertTrue(repo.isLegacy)
    }

    @Test
    fun `bare base url restores unresolved`() {
        assertNull(backup(base).getExtensionRepo().indexUrl)
    }

    @Test
    fun `backup writes the saved index url and store fields`() {
        val repo = ExtensionRepo(
            baseUrl = base,
            name = "Keiyoushi",
            shortName = "KEI",
            website = "https://keiyoushi.github.io",
            signingKeyFingerprint = "key",
            indexUrl = "$base/index.pb",
            contactDiscord = "https://discord.gg/x",
            isLegacy = false,
            iconUrl = "https://keiyoushi.github.io/icon.png",
        )
        val backup = BackupExtensionRepo.copyFrom(repo)

        assertEquals("$base/index.pb", backup.baseUrl)
        assertEquals(false, backup.isLegacy)
        assertEquals(repo, backup.getExtensionRepo())
    }

    @Test
    fun `unresolved repo is written as a legacy repo json`() {
        val backup = BackupExtensionRepo.copyFrom(ExtensionRepo(base, "Keiyoushi", null, "w", "key"))

        assertEquals("$base/repo.json", backup.baseUrl)
        assertNull(backup.isLegacy)
    }
}
