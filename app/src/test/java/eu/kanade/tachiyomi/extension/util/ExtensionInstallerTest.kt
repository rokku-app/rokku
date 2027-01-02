package eu.kanade.tachiyomi.extension.util

import eu.kanade.tachiyomi.network.HttpException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ExtensionInstallerTest {
    @TempDir
    lateinit var dir: File

    private fun clientReturning(code: Int, body: String) = OkHttpClient.Builder()
        .addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("")
                .body(body.toResponseBody())
                .build()
        }
        .build()

    @Test
    fun `downloaded apk is written to the file`() = runBlocking {
        val file = File(dir, "extension.apk")

        clientReturning(200, "apk").downloadApk("https://example.com/extension.apk", file)

        assertEquals("apk", file.readText())
    }

    @Test
    fun `http error fails the download`() {
        val file = File(dir, "extension.apk")

        assertThrows(HttpException::class.java) {
            runBlocking { clientReturning(404, "").downloadApk("https://example.com/extension.apk", file) }
        }
    }
}
