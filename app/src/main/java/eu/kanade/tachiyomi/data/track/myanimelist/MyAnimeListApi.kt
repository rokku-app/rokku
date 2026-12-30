package eu.kanade.tachiyomi.data.track.myanimelist

import android.net.Uri
import androidx.core.net.toUri
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.data.database.models.Track
import eu.kanade.tachiyomi.data.track.TrackManager
import eu.kanade.tachiyomi.data.track.TrackPreferences
import eu.kanade.tachiyomi.data.track.model.TrackSearch
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALListItem
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALListItemStatus
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALManga
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALOAuth
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALSearchResult
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALUser
import eu.kanade.tachiyomi.data.track.myanimelist.dto.MALUserSearchResult
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.POST
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import eu.kanade.tachiyomi.util.PkceUtil
import eu.kanade.tachiyomi.util.system.w
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.serialization.json.Json
import okhttp3.FormBody
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import uy.kohesive.injekt.injectLazy
import java.text.SimpleDateFormat
import java.util.Locale

class MyAnimeListApi(private val client: OkHttpClient, interceptor: MyAnimeListInterceptor) {

    private val authClient = client.newBuilder().addInterceptor(interceptor).build()
    private val json: Json by injectLazy()

    suspend fun getAccessToken(authCode: String): MALOAuth {
        return withIOContext {
            val codeVerifier = trackPreferences.malOAuthVerifier().get()
            val formBody: RequestBody = FormBody.Builder()
                .add("client_id", CLIENT_ID)
                .add("code", authCode)
                .add("code_verifier", codeVerifier)
                .add("grant_type", "authorization_code")
                .build()
            val oauth = try {
                client.newCall(POST("$BASE_OAUTH_URL/token", body = formBody))
                    .awaitSuccess()
                    .parseAs<MALOAuth>()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                trackPreferences.malOAuthVerifier().delete()
                throw e
            }
            trackPreferences.malOAuthVerifier().delete()
            oauth
        }
    }

    suspend fun getCurrentUser(): String {
        return withIOContext {
            val request = Request.Builder()
                .url("$BASE_API_URL/users/@me")
                .get()
                .build()
            authClient.newCall(request)
                .awaitSuccess()
                .parseAs<MALUser>()
                .name
        }
    }

    suspend fun search(query: String): List<TrackSearch> {
        return withIOContext {
            val url = "$BASE_API_URL/manga".toUri().buildUpon()
                // MAL API throws a 400 when the query is over 64 characters...
                .appendQueryParameter("q", query.take(64))
                .appendQueryParameter("nsfw", "true")
                .build()
            authClient.newCall(GET(url.toString()))
                .awaitSuccess()
                .parseAs<MALSearchResult>()
                .data
                .map { async { getMangaDetails(it.node.id) } }
                .awaitAll()
                .filter { !it.publishing_type.contains("novel") }
        }
    }

    suspend fun getMangaDetails(id: Int): TrackSearch {
        return withIOContext {
            val url = "$BASE_API_URL/manga".toUri().buildUpon()
                .appendPath(id.toString())
                .appendQueryParameter(
                    "fields",
                    "id,title,synopsis,num_chapters,mean,main_picture,status,media_type,start_date",
                )
                .build()
            authClient.newCall(GET(url.toString()))
                .awaitSuccess()
                .parseAs<MALManga>()
                .let {
                    TrackSearch.create(TrackManager.MYANIMELIST).apply {
                        media_id = it.id
                        title = it.title
                        summary = it.synopsis
                        total_chapters = it.numChapters
                        score = it.mean.toFloat()
                        cover_url = (it.covers?.large ?: it.covers?.medium).orEmpty()
                        tracking_url = "https://myanimelist.net/manga/$media_id"
                        publishing_status = it.status.replace("_", " ")
                        publishing_type = it.mediaType.replace("_", " ")
                        start_date = it.startDate ?: ""
                    }
                }
        }
    }

    suspend fun updateItem(track: Track): Track {
        return withIOContext {
            val formBodyBuilder = FormBody.Builder()
                .add("status", track.toApiStatus() ?: "reading")
                .add("is_rereading", (track.status == MyAnimeList.REREADING).toString())
                .add("score", track.score.toString())
                .add("num_chapters_read", track.last_chapter_read.toInt().toString())
            convertToIsoDate(track.started_reading_date)?.let {
                formBodyBuilder.add("start_date", it)
            }
            convertToIsoDate(track.finished_reading_date)?.let {
                formBodyBuilder.add("finish_date", it)
            }

            val request = Request.Builder()
                .url(mangaUrl(track.media_id).toString())
                .put(formBodyBuilder.build())
                .build()
            authClient.newCall(request)
                .awaitSuccess()
                .parseAs<MALListItemStatus>()
                .let { parseMangaItem(it, track) }
        }
    }

    suspend fun findListItem(track: Track): Track? {
        return withIOContext {
            val uri = "$BASE_API_URL/manga".toUri().buildUpon()
                .appendPath(track.media_id.toString())
                .appendQueryParameter("fields", "num_chapters,my_list_status{start_date,finish_date}")
                .build()
            authClient.newCall(GET(uri.toString()))
                .awaitSuccess()
                .parseAs<MALListItem>()
                .let { item ->
                    track.total_chapters = item.numChapters
                    item.myListStatus?.let {
                        // MyAnimeList leaves out a date that isn't set, and these were asked for
                        track.started_reading_date = 0L
                        track.finished_reading_date = 0L
                        parseMangaItem(it, track)
                    }
                }
        }
    }

    suspend fun findListItems(query: String, offset: Int = 0): List<TrackSearch> {
        return withIOContext {
            val myListSearchResult = getListPage(offset)

            val matches = myListSearchResult.data
                .filter { it.node.title.contains(query, ignoreCase = true) }
                .map { async { getMangaDetails(it.node.id) } }
                .awaitAll()

            // Check next page if there's more
            if (!myListSearchResult.paging.next.isNullOrBlank()) {
                matches + findListItems(query, offset + LIST_PAGINATION_AMOUNT)
            } else {
                matches
            }
        }
    }

    private suspend fun getListPage(offset: Int): MALUserSearchResult {
        return withIOContext {
            val urlBuilder = "$BASE_API_URL/users/@me/mangalist".toUri().buildUpon()
                .appendQueryParameter("fields", "list_status{start_date,finish_date}")
                .appendQueryParameter("limit", LIST_PAGINATION_AMOUNT.toString())
            if (offset > 0) {
                urlBuilder.appendQueryParameter("offset", offset.toString())
            }

            val request = Request.Builder()
                .url(urlBuilder.build().toString())
                .get()
                .build()
            authClient.newCall(request)
                .awaitSuccess()
                .parseAs()
        }
    }

    private fun parseMangaItem(listStatus: MALListItemStatus, track: Track): Track {
        return track.apply {
            val isRereading = listStatus.isRereading
            status = if (isRereading) MyAnimeList.REREADING else getStatus(listStatus.status)
            last_chapter_read = listStatus.numChaptersRead.toFloat()
            score = listStatus.score.toFloat()
            listStatus.startDate?.let { started_reading_date = parseDate(it) }
            listStatus.finishDate?.let { finished_reading_date = parseDate(it) }
        }
    }

    private fun parseDate(isoDate: String): Long {
        return try {
            val pattern = when (isoDate.length) {
                10 -> "yyyy-MM-dd"
                7 -> "yyyy-MM"
                4 -> "yyyy"
                else -> return 0L
            }
            SimpleDateFormat(pattern, Locale.US).parse(isoDate)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun convertToIsoDate(epochTime: Long): String? {
        if (epochTime <= 0L) {
            return ""
        }
        return try {
            val outputDf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            outputDf.format(epochTime)
        } catch (e: Exception) {
            null
        }
    }

    suspend fun remove(track: Track): Boolean {
        return withIOContext {
            try {
                val request = Request.Builder()
                    .url(mangaUrl(track.media_id).toString())
                    .delete()
                    .build()
                authClient.newCall(request).awaitSuccess()
                true
            } catch (e: Exception) {
                Logger.w(e)
                false
            }
        }
    }

    companion object {
        private const val CLIENT_ID = "89043a03a6516db2f9fae38edc2941a6"

        private const val BASE_OAUTH_URL = "https://myanimelist.net/v1/oauth2"
        private const val BASE_API_URL = "https://api.myanimelist.net/v2"

        private const val LIST_PAGINATION_AMOUNT = 250

        private val trackPreferences: TrackPreferences by injectLazy()

        fun authUrl(): Uri = "$BASE_OAUTH_URL/authorize".toUri().buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("code_challenge", getPkceChallengeCode())
            .appendQueryParameter("response_type", "code")
            .build()

        fun mangaUrl(id: Long): Uri = "$BASE_API_URL/manga".toUri().buildUpon()
            .appendPath(id.toString())
            .appendPath("my_list_status")
            .build()

        fun refreshTokenRequest(oauth: MALOAuth): Request {
            val formBody: RequestBody = FormBody.Builder()
                .add("client_id", CLIENT_ID)
                .add("refresh_token", oauth.refreshToken)
                .add("grant_type", "refresh_token")
                .build()

            // Add the Authorization header manually as this particular
            // request is called by the interceptor itself so it doesn't reach
            // the part where the token is added automatically.
            val headers = Headers.Builder()
                .add("Authorization", "Bearer ${oauth.accessToken}")
                .build()

            return POST("$BASE_OAUTH_URL/token", body = formBody, headers = headers)
        }

        // The verifier must survive process death while the user is in the browser.
        private fun getPkceChallengeCode(): String {
            val codeVerifier = PkceUtil.generateCodeVerifier()
            trackPreferences.malOAuthVerifier().set(codeVerifier)
            return codeVerifier
        }
    }
}
