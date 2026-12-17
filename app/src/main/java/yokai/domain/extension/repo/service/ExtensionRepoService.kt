package yokai.domain.extension.repo.service

import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.extension.api.LEGACY_INDEX_FILE
import eu.kanade.tachiyomi.extension.api.REPO_JSON_FILE
import eu.kanade.tachiyomi.extension.api.STORE_INDEX_FILE
import eu.kanade.tachiyomi.extension.api.decodeExtensionStore
import eu.kanade.tachiyomi.extension.api.decompressIfGzipped
import eu.kanade.tachiyomi.extension.api.toExtensionRepo
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.system.withIOContext
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.okio.decodeFromBufferedSource
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.OkHttpClient
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import yokai.domain.extension.repo.model.ExtensionRepo

class ExtensionRepoService(
    private val client: OkHttpClient,
    private val json: Json = Injekt.get(),
    private val protoBuf: ProtoBuf = Injekt.get(),
) {

    /**
     * Finds the store behind [baseUrl], trying [preferredUrl] (what the user typed) before the files
     * a store is known to publish. Only used when no index URL is saved yet, or the saved one stopped working.
     */
    suspend fun resolve(baseUrl: String, preferredUrl: String? = null): ExtensionRepo? {
        val candidates = listOfNotNull(
            preferredUrl?.takeIf { it != baseUrl },
            "$baseUrl/$REPO_JSON_FILE",
            "$baseUrl/$STORE_INDEX_FILE",
            "$baseUrl/$LEGACY_INDEX_FILE",
        ).distinct()
        for (url in candidates) {
            fetchOrNull(url, baseUrl)?.let { return it }
        }
        return null
    }

    suspend fun refresh(repo: ExtensionRepo): ExtensionRepo? {
        return repo.indexUrl?.let { fetchOrNull(it, repo.baseUrl) } ?: resolve(repo.baseUrl)
    }

    private suspend fun fetchOrNull(url: String, baseUrl: String): ExtensionRepo? {
        return try {
            withIOContext { fetch(url, baseUrl, hops = 0) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A dead or misconfigured store (404, HTML, timeout) is not a Rokku bug: log, don't report
            Logger.w(e) { "Failed to fetch extension store $url" }
            null
        }
    }

    @OptIn(ExperimentalSerializationApi::class)
    private suspend fun fetch(url: String, baseUrl: String, hops: Int): ExtensionRepo {
        val source = client.newCall(GET(url)).awaitSuccess().body.source().decompressIfGzipped()
        return source.use {
            when (it.peek().readByte()) {
                '['.code.toByte() -> {
                    require(url.endsWith("/$LEGACY_INDEX_FILE")) { "Legacy index must be served as $LEGACY_INDEX_FILE" }
                    val repoJsonUrl = url.removeSuffix(LEGACY_INDEX_FILE) + REPO_JSON_FILE
                    val meta = client.newCall(GET(repoJsonUrl)).awaitSuccess().body.source().use { repoJson ->
                        json.decodeFromBufferedSource<ExtensionRepoMetaDto>(repoJson)
                    }
                    fromRepoJson(meta, repoJsonUrl, baseUrl, hops)
                }

                '{'.code.toByte() -> {
                    val meta = try {
                        json.decodeFromBufferedSource<ExtensionRepoMetaDto>(it.peek())
                    } catch (_: IllegalArgumentException) {
                        null
                    }
                    meta?.let { fromRepoJson(it, url, baseUrl, hops) }
                        ?: it.decodeExtensionStore(json, protoBuf)!!.toExtensionRepo(baseUrl, url)
                }

                else -> it.decodeExtensionStore(json, protoBuf)!!.toExtensionRepo(baseUrl, url)
            }
        }
    }

    private suspend fun fromRepoJson(
        meta: ExtensionRepoMetaDto,
        repoJsonUrl: String,
        baseUrl: String,
        hops: Int,
    ): ExtensionRepo {
        val legacy = meta.toExtensionRepo(baseUrl, repoJsonUrl)
        val indexV2 = meta.indexV2?.takeIf { hops < MAX_INDEX_HOPS } ?: return legacy
        // Keep the legacy index usable when the store it points to is broken
        return try {
            fetch(indexV2, baseUrl, hops + 1)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w(e) { "Failed to follow index_v2 of $repoJsonUrl" }
            legacy
        }
    }

    private companion object {
        const val MAX_INDEX_HOPS = 3
    }
}
