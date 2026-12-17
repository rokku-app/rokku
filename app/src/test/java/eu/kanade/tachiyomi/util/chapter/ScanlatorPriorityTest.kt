package eu.kanade.tachiyomi.util.chapter

import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.ChapterImpl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ScanlatorPriorityTest {

    private var nextId = 1L

    private fun chapter(number: Float, scanlator: String?, read: Boolean = false) = ChapterImpl().apply {
        id = nextId++
        url = "chapter-$id"
        name = "Chapter $number"
        chapter_number = number
        this.scanlator = scanlator
        this.read = read
    }

    private val priority = listOf("Alpha", "Beta")

    private fun pick(
        candidates: List<Chapter>,
        others: List<Chapter> = emptyList(),
        kept: Set<Chapter> = emptySet(),
        priority: List<String> = this.priority,
    ) = pickPreferredVersions(candidates, others, priority) { it in kept }

    @Test
    fun `keeps every candidate when the manga has no priority list`() {
        val candidates = listOf(chapter(1f, "Alpha"), chapter(1f, "Beta"))

        assertEquals(candidates, pick(candidates, priority = emptyList()))
    }

    @Test
    fun `keeps only the version from the best ranked group`() {
        val beta = chapter(1f, "Beta")
        val alpha = chapter(1f, "Alpha")
        val gamma = chapter(1f, "Gamma")

        assertEquals(listOf(alpha), pick(listOf(beta, alpha, gamma)))
    }

    @Test
    fun `falls back to a group outside the list instead of skipping the chapter`() {
        val gamma = chapter(2f, "Gamma")
        val unknown = chapter(2f, null)

        assertEquals(listOf(gamma), pick(listOf(gamma, unknown)))
    }

    @Test
    fun `skips a number whose kept version ranks at least as well`() {
        val keptAlpha = chapter(3f, "Alpha")
        val newBeta = chapter(3f, "Beta")

        assertEquals(emptyList<Chapter>(), pick(listOf(newBeta), listOf(keptAlpha), setOf(keptAlpha)))
    }

    @Test
    fun `downloads a better ranked version that arrives after a worse one was kept`() {
        val keptBeta = chapter(4f, "Beta")
        val newAlpha = chapter(4f, "Alpha")

        assertEquals(listOf(newAlpha), pick(listOf(newAlpha), listOf(keptBeta), setOf(keptBeta)))
    }

    @Test
    fun `ignores versions that are neither read nor kept`() {
        val notDownloadedAlpha = chapter(5f, "Alpha")
        val newBeta = chapter(5f, "Beta")

        assertEquals(listOf(newBeta), pick(listOf(newBeta), listOf(notDownloadedAlpha)))
    }

    @Test
    fun `skips a number that was already read in another version`() {
        val readGamma = chapter(6f, "Gamma", read = true)
        val newAlpha = chapter(6f, "Alpha")

        assertEquals(emptyList<Chapter>(), pick(listOf(newAlpha), listOf(readGamma)))
    }

    @Test
    fun `keeps chapters without a recognized number and keeps candidate order`() {
        val extra = chapter(-1f, "Beta")
        val second = chapter(8f, "Beta")
        val first = chapter(7f, "Alpha")
        val firstDuplicate = chapter(7f, "Beta")

        assertEquals(listOf(extra, second, first), pick(listOf(extra, second, first, firstDuplicate)))
    }

    @Test
    fun `does not treat a candidate listed among the others as already kept`() {
        val newBeta = chapter(9f, "Beta")

        assertEquals(listOf(newBeta), pick(listOf(newBeta), listOf(newBeta), setOf(newBeta)))
    }

    @Test
    fun `merge keeps hidden groups in their slot and appends new groups`() {
        val saved = listOf("Gamma", "Alpha", "Beta")

        assertEquals(listOf("Beta", "Alpha", "Gamma", "Delta"), mergeScanlatorPriority(saved, listOf("Beta", "Gamma", "Delta")))
        assertEquals(listOf("Beta", "Alpha"), mergeScanlatorPriority(emptyList(), listOf("Beta", "Alpha")))
    }

    @Test
    fun `missing and blank scanlators share the empty key and its place on the list`() {
        assertEquals(NO_SCANLATOR, null.scanlatorKey())
        assertEquals(NO_SCANLATOR, "  ".scanlatorKey())
        assertEquals("Alpha", "Alpha".scanlatorKey())

        val withNoGroupFirst = listOf(NO_SCANLATOR, "Alpha")
        assertEquals(0, scanlatorRank(null, withNoGroupFirst))
        assertEquals(0, scanlatorRank(" ", withNoGroupFirst))
        assertEquals(1, scanlatorRank("Alpha", withNoGroupFirst))

        val noGroup = chapter(10f, null)
        val alpha = chapter(10f, "Alpha")
        assertEquals(listOf(noGroup), pick(listOf(alpha, noGroup), priority = withNoGroupFirst))
    }

    @Test
    fun `ranks a joint release by its best listed group`() {
        val joint = "Gamma${ChapterUtil.scanlatorSeparator}Alpha"

        assertEquals(0, scanlatorRank(joint, priority))
        assertEquals(1, scanlatorRank("Beta", priority))
        assertEquals(2, scanlatorRank("Gamma", priority))
        assertEquals(2, scanlatorRank(null, priority))
    }
}
