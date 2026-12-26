package eu.kanade.tachiyomi.data.download

import android.text.TextUtils
import com.hippo.unifile.UniFile
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class MoveChaptersTest {

    @TempDir
    lateinit var root: File

    private val old by lazy { File(root, "Edited").apply { mkdirs() } }
    private val new by lazy { File(root, "Original").apply { mkdirs() } }

    @BeforeEach
    fun setUp() {
        mockkStatic(TextUtils::class)
        every { TextUtils.isEmpty(any()) } answers { firstArg<CharSequence?>().isNullOrEmpty() }
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(TextUtils::class)
    }

    @Test
    fun `chapters move to the existing directory`() {
        page(old, "Ch 1/001.png", "one")
        page(old, "Ch 2.cbz", "two")
        page(new, "Ch 3/001.png", "three")

        assertTrue(move())

        assertEquals("one", File(new, "Ch 1/001.png").readText())
        assertEquals("two", File(new, "Ch 2.cbz").readText())
        assertEquals("three", File(new, "Ch 3/001.png").readText())
        assertEquals(setOf("Ch 1", "Ch 2.cbz", "Ch 3"), new.list()!!.toSet())
        assertFalse(old.exists())
    }

    @Test
    fun `a chapter in both directories is kept in both`() {
        page(old, "Ch 1/001.png", "old")
        page(new, "Ch 1/001.png", "new")

        assertFalse(move())

        assertEquals("old", File(old, "Ch 1/001.png").readText())
        assertEquals("new", File(new, "Ch 1/001.png").readText())
    }

    @Test
    fun `a chapter that can't be read stays where it is`() {
        File(old, "Ch 1").mkdirs()
        page(old, "Ch 2/001.png", "two")

        assertTrue(move())

        assertTrue(File(old, "Ch 1").exists())
        assertEquals(setOf("Ch 2"), new.list()!!.toSet())
    }

    private fun move() = UniFile.fromFile(old)!!.moveChaptersTo(UniFile.fromFile(new)!!)

    private fun page(dir: File, path: String, content: String) {
        File(dir, path).apply { parentFile!!.mkdirs() }.writeText(content)
    }
}
