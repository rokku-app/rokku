package eu.kanade.tachiyomi.network

import android.content.Context
import android.webkit.CookieManager
import androidx.core.content.ContextCompat
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

class CloudflareInterceptorTest {

    private val manager = mockk<CookieManager>(relaxed = true)
    private val cookies = ConcurrentHashMap<String, String>()

    @BeforeEach
    fun setUp() {
        mockkStatic(CookieManager::class, ContextCompat::class)
        every { CookieManager.getInstance() } returns manager
        every { ContextCompat.getMainExecutor(any()) } returns mockk(relaxed = true)
        every { manager.getCookie(any()) } answers { cookies[firstArg<String>().toHttpUrl().host] }
    }

    @AfterEach
    fun tearDown() = unmockkAll()

    @Test
    fun `Removing a cookie expires it wherever the site may have set it`() {
        val url = "https://www.example.org/a"
        // The public suffix list behind topPrivateDomain only loads on a device
        val httpUrl = mockk<HttpUrl> {
            every { this@mockk.toString() } returns url
            every { isHttps } returns true
            every { host } returns "www.example.org"
            every { topPrivateDomain() } returns "example.org"
        }
        every { manager.getCookie(url) } returns "session=1; cf_clearance=2"

        AndroidCookieJar().remove(httpUrl, listOf("cf_clearance"), 0) shouldBe 1

        val expired = "cf_clearance=;Max-Age=0;Path=/;Secure;Domain=example.org"
        verify { manager.setCookie(url, expired) }
        verify { manager.setCookie(url, "$expired;SameSite=None;Partitioned") }
    }

    @Test
    @Timeout(10)
    fun `A request waiting for another to the same host doesn't hang on a challenge`() {
        lateinit var client: OkHttpClient
        var nestedCode = 0
        client = client { request ->
            when (request.url.encodedPath) {
                "/page" -> {
                    thread { nestedCode = client.get("https://example.org/token") }.join()
                    200
                }

                // The clearance shows up while the request is in flight, so no WebView is needed
                else -> if (cookies.put(request.url.host, "cf_clearance=new") == null) 403 else 200
            }
        }

        client.get("https://example.org/page") shouldBe 200
        nestedCode shouldBe 200
    }

    @Test
    fun `A challenge after a redirect is checked against the site that asked`() {
        var challenges = 1
        val client = OkHttpClient.Builder()
            .addInterceptor(interceptor())
            .addInterceptor { chain ->
                val redirected = chain.request().newBuilder().url("https://new.example.org/").build()
                cookies["new.example.org"] = "cf_clearance=new"
                respond(redirected, if (challenges-- > 0) 403 else 200)
            }
            .build()

        client.get("https://old.example.org/") shouldBe 200
    }

    private fun interceptor() = CloudflareInterceptor(mockk<Context>(), AndroidCookieJar()) { "agent" }

    private fun client(site: (Request) -> Int) = OkHttpClient.Builder()
        .addInterceptor(interceptor())
        .addInterceptor { respond(it.request(), site(it.request())) }
        .build()

    private fun respond(request: Request, code: Int) = Response.Builder()
        .request(request)
        .protocol(Protocol.HTTP_2)
        .code(code)
        .message("")
        .apply { if (code == 403) header("cf-mitigated", "challenge").header("Server", "cloudflare") }
        .body("".toResponseBody())
        .build()

    private fun OkHttpClient.get(url: String) = newCall(Request.Builder().url(url).build()).execute().use { it.code }
}
