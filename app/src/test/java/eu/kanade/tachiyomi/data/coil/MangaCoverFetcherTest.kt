package eu.kanade.tachiyomi.data.coil

import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.Options
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.IOException
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/** Covers a refresh, which skips reading the cached cover and downloads into the same file. */
class MangaCoverFetcherTest {
    @TempDir
    lateinit var directory: File

    private val coverFile by lazy { File(directory, "cover") }
    private val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(64)

    @BeforeEach
    fun setUp() = coverFile.writeText("current cover")

    private fun refreshCover(body: ByteArray, contentType: String) = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            Response.Builder()
                .request(chain.request())
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody(contentType.toMediaType()))
                .build()
        }.build()

        MangaCoverFetcher(
            mangaId = 1L,
            url = "https://example.org/cover.jpg",
            isInLibrary = false,
            sourceLazy = lazy { null },
            options = Options(context = mockk(relaxed = true), diskCachePolicy = CachePolicy.WRITE_ONLY),
            callFactoryLazy = lazy { client },
            diskCacheKeyLazy = lazy { "cover" },
            coverFileLazy = lazy { coverFile },
            imageLoader = mockk<ImageLoader> { every { diskCache } returns null },
        ).fetch()
    }

    @Test
    fun `web page sent instead of a cover keeps the current cover`() {
        assertThrows(IOException::class.java) {
            refreshCover("<!DOCTYPE html><title>System halted</title>".toByteArray(), "text/html; charset=utf-8")
        }
        assertArrayEquals("current cover".toByteArray(), coverFile.readBytes())
    }

    @Test
    fun `new cover replaces the current one`() {
        refreshCover(png, "image/png")
        assertArrayEquals(png, coverFile.readBytes())
    }

    @Test
    fun `cover sent as html still replaces the current one`() {
        refreshCover(png, "text/html")
        assertArrayEquals(png, coverFile.readBytes())
    }
}
