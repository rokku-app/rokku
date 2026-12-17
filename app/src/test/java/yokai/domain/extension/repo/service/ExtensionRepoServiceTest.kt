package yokai.domain.extension.repo.service

import co.touchlab.kermit.CommonWriter
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.extension.api.NetworkExtensionStore
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.encodeToByteArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import yokai.domain.extension.repo.model.ExtensionRepo

@OptIn(ExperimentalSerializationApi::class)
class ExtensionRepoServiceTest {

    private val base = "https://raw.githubusercontent.com/keiyoushi/extensions/repo"
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }
    private val requested = mutableListOf<String>()

    private val store = NetworkExtensionStore(
        name = "Keiyoushi",
        badgeLabel = "KEI",
        signingKey = "store-key",
        contact = NetworkExtensionStore.Contact(website = "https://keiyoushi.github.io", discord = "https://discord.gg/x"),
        iconUrl = "https://keiyoushi.github.io/icon.png",
        extensionList = NetworkExtensionStore.ExtensionList(emptyList()),
        extensionListUrl = null,
    )

    private val repoJson = """{"meta":{"name":"Legacy","shortName":"LEG","website":"https://legacy.example","signingKeyFingerprint":"legacy-key"}}"""

    @BeforeEach
    fun setUp() {
        Logger.setLogWriters(CommonWriter())
    }

    private fun service(routes: Map<String, ByteArray>): ExtensionRepoService {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                requested += url
                val body = routes[url]
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (body != null) 200 else 404)
                    .message(if (body != null) "OK" else "Not Found")
                    .body((body ?: ByteArray(0)).toResponseBody("application/octet-stream".toMediaType()))
                    .build()
            }
            .build()
        return ExtensionRepoService(client, json, ProtoBuf)
    }

    @Test
    fun `store without repo json resolves to its protobuf index`() = runTest {
        val repo = service(mapOf("$base/index.pb" to ProtoBuf.encodeToByteArray(store))).resolve(base)!!

        assertEquals(base, repo.baseUrl)
        assertEquals("$base/index.pb", repo.indexUrl)
        assertFalse(repo.isLegacy)
        assertEquals("store-key", repo.signingKeyFingerprint)
        assertEquals("KEI", repo.shortName)
        assertEquals("https://discord.gg/x", repo.contactDiscord)
        assertEquals("https://keiyoushi.github.io/icon.png", repo.iconUrl)
    }

    @Test
    fun `typed index url is tried first`() = runTest {
        val typed = "$base/custom-store.pb"
        val repo = service(mapOf(typed to ProtoBuf.encodeToByteArray(store))).resolve(base, typed)!!

        assertEquals(typed, repo.indexUrl)
        assertEquals(listOf(typed), requested)
    }

    @Test
    fun `repo json pointing to index_v2 resolves to the store`() = runTest {
        val pointer = """{"index_v2":"https://cdn.example/store.json","meta":{"name":"Legacy","website":"w","signingKeyFingerprint":"k"}}"""
        val repo = service(
            mapOf(
                "$base/repo.json" to pointer.toByteArray(),
                "https://cdn.example/store.json" to json.encodeToString(NetworkExtensionStore.serializer(), store).toByteArray(),
            ),
        ).resolve(base)!!

        assertEquals("https://cdn.example/store.json", repo.indexUrl)
        assertFalse(repo.isLegacy)
        assertEquals("store-key", repo.signingKeyFingerprint)
    }

    @Test
    fun `broken index_v2 falls back to the legacy repo`() = runTest {
        val pointer = """{"index_v2":"https://cdn.example/missing.pb","meta":{"name":"Legacy","website":"w","signingKeyFingerprint":"k"}}"""
        val repo = service(mapOf("$base/repo.json" to pointer.toByteArray())).resolve(base)!!

        assertEquals("$base/repo.json", repo.indexUrl)
        assertTrue(repo.isLegacy)
    }

    @Test
    fun `typed legacy index reads its sibling repo json`() = runTest {
        val repo = service(
            mapOf(
                "$base/index.min.json" to "[]".toByteArray(),
                "$base/repo.json" to repoJson.toByteArray(),
            ),
        ).resolve(base, "$base/index.min.json")!!

        assertEquals("$base/repo.json", repo.indexUrl)
        assertTrue(repo.isLegacy)
        assertEquals("legacy-key", repo.signingKeyFingerprint)
    }

    @Test
    fun `refresh resolves again when the saved index is gone`() = runTest {
        val saved = ExtensionRepo(base, "Keiyoushi", null, "w", "store-key", indexUrl = "$base/repo.json", isLegacy = true)
        val repo = service(mapOf("$base/index.pb" to ProtoBuf.encodeToByteArray(store))).refresh(saved)!!

        assertEquals("$base/index.pb", repo.indexUrl)
        assertFalse(repo.isLegacy)
    }

    @Test
    fun `refresh only fetches the saved index when it works`() = runTest {
        val saved = ExtensionRepo(base, "Keiyoushi", null, "w", "store-key", indexUrl = "$base/index.pb")
        service(mapOf("$base/index.pb" to ProtoBuf.encodeToByteArray(store))).refresh(saved)

        assertEquals(listOf("$base/index.pb"), requested)
    }

    @Test
    fun `unreachable store resolves to null`() = runTest {
        assertNull(service(emptyMap()).resolve(base))
    }
}
