package eu.kanade.tachiyomi.extension

import eu.kanade.tachiyomi.extension.model.ContentWarning
import eu.kanade.tachiyomi.extension.model.Extension
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExtensionStatusTest {

    private val installed = Extension.Installed(
        name = "Source",
        pkgName = "pkg",
        versionName = "1.6.1",
        versionCode = 1,
        libVersion = 1.6,
        lang = "en",
        contentWarning = ContentWarning.SAFE,
        pkgFactory = null,
        sources = emptyList(),
        icon = null,
        isShared = true,
    )

    private fun available(versionCode: Long) = Extension.Available(
        name = "Source",
        pkgName = "pkg",
        versionName = "1.6.$versionCode",
        versionCode = versionCode,
        libVersion = 1.6,
        lang = "en",
        contentWarning = ContentWarning.SAFE,
        apkName = "pkg.apk",
        iconUrl = "",
        sources = emptyList(),
        repoUrl = "https://repo",
    )

    @Test
    fun `missing extension is obsolete only when every repo answered`() {
        assertTrue(installed.withAvailable(null, isListComplete = true).isObsolete)
        assertEquals(installed, installed.withAvailable(null, isListComplete = false))
    }

    @Test
    fun `extension found again is no longer obsolete`() {
        val updated = installed.copy(isObsolete = true).withAvailable(available(1), isListComplete = true)

        assertFalse(updated.isObsolete)
        assertFalse(updated.hasUpdate)
        assertEquals("https://repo", updated.repoUrl)
    }

    @Test
    fun `newer version is an update`() {
        assertTrue(installed.withAvailable(available(2), isListComplete = false).hasUpdate)
    }
}
