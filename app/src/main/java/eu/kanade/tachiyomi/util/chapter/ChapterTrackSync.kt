package eu.kanade.tachiyomi.util.chapter

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.database.models.Chapter
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.preference.PreferencesHelper
import eu.kanade.tachiyomi.data.track.DelayedTracking
import eu.kanade.tachiyomi.data.track.DelayedTrackingUpdateJob
import eu.kanade.tachiyomi.data.track.EnhancedTrackService
import eu.kanade.tachiyomi.data.track.TrackManager
import eu.kanade.tachiyomi.data.track.TrackService
import eu.kanade.tachiyomi.data.track.withDelayedTracking
import eu.kanade.tachiyomi.util.system.isOnline
import eu.kanade.tachiyomi.util.system.launchIO
import eu.kanade.tachiyomi.util.system.w
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.chapter.interactor.UpdateChapter
import yokai.domain.track.interactor.GetTrack
import yokai.domain.track.interactor.InsertTrack
import java.util.Date

/**
 * Helper method for syncing a remote track with the local chapters, and back
 *
 * @param db the database.
 * @param chapters a list of chapters from the source.
 * @param remoteTrack the remote Track object.
 * @param service the tracker service.
 */
suspend fun syncChaptersWithTrackServiceTwoWay(
    chapters: List<Chapter>,
    remoteTrack: Track,
    service: TrackService,
    updateChapter: UpdateChapter = Injekt.get(),
    insertTrack: InsertTrack = Injekt.get(),
) = withIOContext {
    if (service !is EnhancedTrackService) {
        return@withIOContext
    }

    val sortedChapters = chapters.sortedBy { it.chapter_number }
    sortedChapters
        .filter { chapter -> chapter.chapter_number <= remoteTrack.last_chapter_read && !chapter.read }
        .forEach { it.read = true }
    updateChapter.awaitAll(sortedChapters.map(Chapter::toProgressUpdate))

    // only take into account continuous reading
    val localLastRead = sortedChapters.takeWhile { it.read }.lastOrNull()?.chapter_number ?: 0F

    // update remote
    remoteTrack.last_chapter_read = maxOf(remoteTrack.last_chapter_read, localLastRead)

    try {
        service.update(remoteTrack)
        insertTrack.await(remoteTrack)
    } catch (e: Throwable) {
        Logger.w(e)
    }
}

private var trackingJobs = HashMap<Long, Pair<Job?, Float?>>()

/**
 * Starts the service that updates the last chapter read in sync services. This operation
 * will run in a background thread and errors are ignored.
 */
fun updateTrackChapterMarkedAsRead(
    preferences: PreferencesHelper,
    newLastChapter: Chapter?,
    mangaId: Long?,
    delay: Long = 3000,
    fetchTracks: (suspend () -> Unit)? = null,
) {
    if (!preferences.trackMarkedAsRead().get()) return
    mangaId ?: return

    val newChapterRead = newLastChapter?.chapter_number ?: 0f

    // To avoid unnecessary calls if multiple marked as read for same manga
    if ((trackingJobs[mangaId]?.second ?: 0f) < newChapterRead) {
        trackingJobs[mangaId]?.first?.cancel()

        // We want these to execute even if the presenter is destroyed
        trackingJobs[mangaId] = launchIO {
            delay(delay)
            updateTrackChapterRead(preferences, mangaId, newChapterRead)
            fetchTracks?.invoke()
            trackingJobs.remove(mangaId)
        } to newChapterRead
    }
}

suspend fun updateTrackChapterRead(
    preferences: PreferencesHelper,
    mangaId: Long?,
    newChapterRead: Float,
    retryWhenOnline: Boolean = false,
    getTrack: GetTrack = Injekt.get(),
    insertTrack: InsertTrack = Injekt.get(),
): List<Pair<TrackService, String?>> = trackUpdateMutex.withLock {
    val trackManager = Injekt.get<TrackManager>()
    val trackList = getTrack.awaitAllByMangaId(mangaId)
    val failures = mutableListOf<Pair<TrackService, String?>>()
    trackList.map { track ->
        val service = trackManager.getService(track.sync_id)
        if (service != null && service.isLogged && newChapterRead > track.last_chapter_read) {
            if (retryWhenOnline && !preferences.context.isOnline()) {
                delayTrackingUpdate(preferences, mangaId, newChapterRead, track)
            } else if (preferences.context.isOnline()) {
                try {
                    sendChapterRead(service, track, newChapterRead, insertTrack)
                } catch (e: Exception) {
                    Logger.e(e) { "Unable to update tracker [tracker id ${track.sync_id}]" }
                    failures.add(service to e.localizedMessage)
                    if (retryWhenOnline) {
                        delayTrackingUpdate(preferences, mangaId, newChapterRead, track)
                    }
                }
            }
        }
    }
    failures
}

/**
 * Sends [chapterNumber] on top of what the tracker has now, so progress, status and score changed
 * elsewhere aren't overwritten by the saved copy.
 */
internal suspend fun sendChapterRead(
    service: TrackService,
    track: Track,
    chapterNumber: Float,
    insertTrack: InsertTrack,
) {
    val remoteTrack = service.refresh(track)
    if (chapterNumber > remoteTrack.last_chapter_read) {
        remoteTrack.last_chapter_read = chapterNumber
        stampReadingDates(remoteTrack)
        service.update(remoteTrack, true)
    }
    insertTrack.await(remoteTrack)
}

// Reaching the last page again before the tracker answered would otherwise send the same update
// once per visit: the saved progress, which skips repeats, is only written after the request.
internal val trackUpdateMutex = Mutex()

/**
 * Fills in the reading dates the trackers already accept but nothing was setting. Existing values
 * are left alone: a date the reader entered, or one the service sent back, outranks a guess made
 * from local progress.
 */
fun stampReadingDates(track: Track) {
    val now = Date().time
    if (track.started_reading_date <= 0L) {
        track.started_reading_date = now
    }
    val isFinished = track.total_chapters > 0 && track.last_chapter_read >= track.total_chapters
    if (isFinished && track.finished_reading_date <= 0L) {
        track.finished_reading_date = now
    }
}

private fun delayTrackingUpdate(
    preferences: PreferencesHelper,
    mangaId: Long?,
    newChapterRead: Float,
    track: Track,
) {
    mangaId ?: return
    val queue = preferences.trackingsToAddOnline()
    queue.set(queue.get().withDelayedTracking(DelayedTracking(mangaId, track.sync_id, newChapterRead)))
    DelayedTrackingUpdateJob.setupTask(preferences.context)
}
