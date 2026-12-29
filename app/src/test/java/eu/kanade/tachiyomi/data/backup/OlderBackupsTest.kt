package eu.kanade.tachiyomi.data.backup

import com.hippo.unifile.UniFile
import eu.kanade.tachiyomi.data.backup.create.olderBackups
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class OlderBackupsTest {

    private fun backup(fileName: String) = mockk<UniFile> { every { name } returns fileName }

    private fun older(limit: Int, vararg names: String) =
        names.map(::backup).olderBackups(backup("app.rokku_2026-12-25_10-00-00.tachibk"), limit).map { it.name }

    @Test
    fun `only the newest backups up to the limit are kept`() {
        val result = older(
            2,
            "app.rokku_2026-12-23_10-00-00.tachibk",
            "app.rokku_2026-12-25_10-00-00.tachibk",
            "app.rokku_2026-12-24_10-00-00.tachibk",
        )

        assertEquals(listOf("app.rokku_2026-12-23_10-00-00.tachibk"), result)
    }

    @Test
    fun `new backup is kept even when an old name sorts above it`() {
        val result = older(1, "tachiyomi_2023-01-01_10-00.tachibk", "app.rokku_2026-12-25_10-00-00.tachibk")

        assertEquals(listOf("tachiyomi_2023-01-01_10-00.tachibk"), result)
    }
}
