package eu.kanade.tachiyomi.data.download

import com.hippo.unifile.UniFile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class DeleteChapterDirsTest {

    @TempDir
    lateinit var root: File

    private val dir by lazy { File(root, "Title").apply { mkdirs() } }

    @Test
    fun `only the chapters of this title that no other one has are deleted`() {
        listOf("Ch 1", "Ch 2_tmp", "Ch 3").forEach { File(dir, it).mkdirs() }
        File(dir, "Ch 4.cbz").writeText("four")
        File(dir, "Ch 5.cbz_tmp").writeText("five")

        val deleted = UniFile.fromFile(dir)!!.deleteChapterDirs(
            names = setOf("Ch 1", "Ch 2", "Ch 3", "Ch 4", "Ch 5"),
            keep = setOf("Ch 3"),
        )

        assertEquals(setOf("Ch 1", "Ch 2", "Ch 4", "Ch 5"), deleted.toSet())
        assertEquals(listOf("Ch 3"), dir.list()!!.toList())
    }

    @Test
    fun `a folder with an unfinished download is not empty`() {
        val tmp = File(dir, "Ch 1_tmp").apply { mkdirs() }

        UniFile.fromFile(dir)!!.deleteIfEmpty()
        assertTrue(tmp.exists())

        tmp.delete()
        UniFile.fromFile(dir)!!.deleteIfEmpty()
        assertFalse(dir.exists())
    }
}
