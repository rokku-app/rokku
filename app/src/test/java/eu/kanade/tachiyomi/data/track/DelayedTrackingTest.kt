package eu.kanade.tachiyomi.data.track

import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.database.models.TrackImpl
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import yokai.domain.track.interactor.GetTrack
import yokai.domain.track.interactor.InsertTrack
import java.io.IOException

class DelayedTrackingTest {

    private val service = mockk<TrackService> {
        coEvery { refresh(any()) } answers { firstArg() }
    }
    private val trackManager = mockk<TrackManager> {
        every { getService(any()) } returns null
        every { getService(2) } returns service
    }
    private val getTrack = mockk<GetTrack>()
    private val insertTrack = mockk<InsertTrack>(relaxed = true)

    private suspend fun send(chapter: Float, tracks: List<Track> = listOf(track())) = run {
        coEvery { getTrack.awaitAllByMangaId(1L) } returns tracks
        sendDelayedTracking(DelayedTracking(1, 2, chapter), trackManager, getTrack, insertTrack)
    }

    private fun track() = TrackImpl().apply {
        manga_id = 1
        sync_id = 2
        last_chapter_read = 5f
    }

    @Test
    fun `entry survives being saved`() {
        val item = DelayedTracking(1, 2, 10.5f)

        assertEquals("1:2:10.5", item.toString())
        assertEquals(item, DelayedTracking.parse("1:2:10.5"))
        assertNull(DelayedTracking.parse("null:2:10.5"))
        assertNull(DelayedTracking.parse("1:2"))
    }

    @Test
    fun `queue keeps the chapter furthest ahead of each tracker`() {
        val queue = setOf("1:2:10.0", "1:3:4.0", "11:2:1.0")

        assertEquals(queue, queue.withDelayedTracking(DelayedTracking(1, 2, 5f)))
        assertEquals(
            setOf("1:2:12.0", "1:3:4.0", "11:2:1.0"),
            queue.withDelayedTracking(DelayedTracking(1, 2, 12f)),
        )
    }

    @Test
    fun `sent progress leaves the queue`() = runTest {
        coEvery { service.update(any(), any()) } answers { firstArg() }

        assertTrue(send(7f))
        coVerify { insertTrack.await(match<Track> { it.last_chapter_read == 7f }) }
    }

    @Test
    fun `failed progress stays in the queue`() = runTest {
        coEvery { service.update(any(), any()) } throws IOException()

        assertFalse(send(7f))
        coVerify(exactly = 0) { insertTrack.await(any()) }
    }

    @Test
    fun `progress already on the tracker is not lowered`() = runTest {
        assertTrue(send(3f))
        coVerify(exactly = 0) { service.update(any(), any()) }
    }

    @Test
    fun `progress further ahead on the site is kept`() = runTest {
        coEvery { service.refresh(any()) } answers { firstArg<Track>().apply { last_chapter_read = 20f } }

        assertTrue(send(7f))
        coVerify(exactly = 0) { service.update(any(), any()) }
        coVerify { insertTrack.await(match<Track> { it.last_chapter_read == 20f }) }
    }

    @Test
    fun `progress is sent over what was changed on the site`() = runTest {
        coEvery { service.refresh(any()) } answers { firstArg<Track>().apply { score = 8f } }
        coEvery { service.update(any(), any()) } answers { firstArg() }

        assertTrue(send(7f))
        coVerify { service.update(match { it.last_chapter_read == 7f && it.score == 8f }, true) }
    }

    @Test
    fun `progress of a removed entry leaves the queue`() = runTest {
        assertTrue(send(7f, tracks = emptyList()))
    }
}
