package eu.kanade.tachiyomi.data.track

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.util.chapter.stampReadingDates
import kotlinx.coroutines.CancellationException
import yokai.domain.track.interactor.GetTrack
import yokai.domain.track.interactor.InsertTrack

/**
 * Progress waiting to be sent to a tracker, saved in the queue as "mangaId:trackerId:chapterNumber".
 */
internal data class DelayedTracking(
    val mangaId: Long,
    val trackerId: Long,
    val chapterNumber: Float,
) {
    override fun toString() = "$mangaId:$trackerId:$chapterNumber"

    companion object {
        fun parse(entry: String): DelayedTracking? {
            val items = entry.split(":").takeIf { it.size == 3 } ?: return null
            return DelayedTracking(
                mangaId = items[0].toLongOrNull() ?: return null,
                trackerId = items[1].toLongOrNull() ?: return null,
                chapterNumber = items[2].toFloatOrNull() ?: return null,
            )
        }
    }
}

/**
 * Adds [item] to the queue, keeping one entry per tracker of each manga: the one furthest ahead.
 */
internal fun Set<String>.withDelayedTracking(item: DelayedTracking): Set<String> {
    val (queued, others) = partition {
        val entry = DelayedTracking.parse(it)
        entry?.mangaId == item.mangaId && entry.trackerId == item.trackerId
    }
    val furthest = queued.mapNotNull(DelayedTracking::parse).plus(item).maxBy { it.chapterNumber }
    return others.toSet() + furthest.toString()
}

/**
 * Sends [item] to its tracker.
 *
 * @return whether it's done with, which includes an entry or tracker that no longer exists.
 */
internal suspend fun sendDelayedTracking(
    item: DelayedTracking,
    trackManager: TrackManager,
    getTrack: GetTrack,
    insertTrack: InsertTrack,
): Boolean {
    val service = trackManager.getService(item.trackerId) ?: return true
    val track = getTrack.awaitAllByMangaId(item.mangaId).find { it.sync_id == item.trackerId } ?: return true
    if (item.chapterNumber <= track.last_chapter_read) return true
    return try {
        track.last_chapter_read = item.chapterNumber
        stampReadingDates(track)
        service.update(track, true)
        insertTrack.await(track)
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Logger.e(e) { "Unable to update tracker [tracker id ${track.sync_id}]" }
        false
    }
}
