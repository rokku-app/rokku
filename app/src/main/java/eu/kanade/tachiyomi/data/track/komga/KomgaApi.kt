package eu.kanade.tachiyomi.data.track.komga

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.TrackManager
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import eu.kanade.tachiyomi.source.online.HttpSource
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uy.kohesive.injekt.injectLazy

const val READLIST_API = "/api/v1/readlists"

class KomgaApi {

    private val json: Json by injectLazy()

    suspend fun getTrackSearch(source: HttpSource, storedUrl: String): TrackSearch =
        withIOContext {
            val client = source.client
            try {
                val url = source.komgaUrl(storedUrl)
                val track =
                    if (url.contains(READLIST_API)) {
                        client.newCall(GET(url, source.headers))
                            .awaitSuccess()
                            .parseAs<ReadListDto>()
                            .toTrack()
                    } else {
                        client.newCall(GET(url, source.headers))
                            .awaitSuccess()
                            .parseAs<SeriesDto>()
                            .toTrack()
                    }

                val progress =
                    client
                        .newCall(
                            GET(
                                "${
                                    url.replace(
                                        "/api/v1/series/",
                                        "/api/v2/series/",
                                    )
                                }/read-progress/tachiyomi",
                                source.headers,
                            ),
                        )
                        .awaitSuccess().let {
                            if (url.contains("/api/v1/series/")) {
                                it.parseAs<ReadProgressV2Dto>()
                            } else {
                                it.parseAs<ReadProgressDto>().toV2()
                            }
                        }
                track.apply {
                    cover_url = "$url/thumbnail"
                    tracking_url = url
                    total_chapters = progress.maxNumberSort.toLong()
                    status = when (progress.booksCount) {
                        progress.booksUnreadCount -> Komga.UNREAD
                        progress.booksReadCount -> Komga.COMPLETED
                        else -> Komga.READING
                    }
                    last_chapter_read = progress.lastReadContinuousNumberSort
                }
            } catch (e: Exception) {
                Logger.w(e) { "Could not get item: ${storedUrl.toHttpUrlOrNull()?.encodedPath}" }
                throw e
            }
        }

    suspend fun updateProgress(source: HttpSource, track: Track): Track {
        val url = source.komgaUrl(track.tracking_url)
        val payload = if (url.contains("/api/v1/series/")) {
            json.encodeToString(ReadProgressUpdateV2Dto(track.last_chapter_read))
        } else {
            json.encodeToString(ReadProgressUpdateDto(track.last_chapter_read.toInt()))
        }
        withIOContext {
            source.client.newCall(
                Request.Builder()
                    .url("${url.replace("/api/v1/series/", "/api/v2/series/")}/read-progress/tachiyomi")
                    .headers(source.headers)
                    .put(payload.toRequestBody("application/json".toMediaType()))
                    .build(),
            )
                .awaitSuccess()
                .close()
        }
        return getTrackSearch(source, url).apply {
            id = track.id
            manga_id = track.manga_id
        }
    }

    private fun SeriesDto.toTrack(): TrackSearch = TrackSearch.create(TrackManager.KOMGA).also {
        it.title = metadata.title
        it.summary = metadata.summary
        it.publishing_status = metadata.status
    }

    private fun ReadListDto.toTrack(): TrackSearch = TrackSearch.create(TrackManager.KOMGA).also {
        it.title = name
    }
}

/**
 * Stored URLs are absolute, but the server address can change: keep the path from `/api/` and
 * take the host from the source's current address.
 */
internal fun HttpSource.komgaUrl(url: String): String {
    val path = url.komgaPath() ?: throw IllegalArgumentException("Not a Komga API URL: $url")
    return baseUrl.trimEnd('/') + path
}

internal fun String.komgaPath(): String? = lastIndexOf("/api/").takeIf { it >= 0 }?.let { substring(it) }
