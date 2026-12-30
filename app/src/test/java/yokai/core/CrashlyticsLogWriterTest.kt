package yokai.core

import eu.kanade.tachiyomi.data.backup.create.BackupCreateException
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.source.LocalChapterNotFoundException
import eu.kanade.tachiyomi.source.SourceNotFoundException
import eu.kanade.tachiyomi.ui.source.browse.NoResultsException
import io.kotest.matchers.shouldBe
import kotlinx.serialization.SerializationException
import nl.adaptivity.xmlutil.serialization.XmlParsingException
import org.junit.jupiter.api.Test
import java.io.EOFException
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ProtocolException
import java.net.SocketTimeoutException

class CrashlyticsLogWriterTest {

    private val writer = CrashlyticsLogWriter()

    private fun ignored(t: Throwable) = with(writer) { t.isIgnoredForCrashlytics() }

    @Test
    fun `cover fetcher HTTP status wrapped as a plain IOException is ignored`() {
        ignored(IOException("HTTP 404 Not Found (url=https://example.org/cover.jpg)")) shouldBe true
        ignored(IOException("HTTP 503  (url=https://example.org/cover.jpg)")) shouldBe true
    }

    @Test
    fun `transient network conditions surfaced as IOException messages are ignored`() {
        ignored(IOException("stream was reset: PROTOCOL_ERROR")) shouldBe true
        ignored(IOException("stream was reset: CANCEL")) shouldBe true
        ignored(IOException("unexpected end of stream on https://example.org/...")) shouldBe true
        ignored(ProtocolException("Too many follow-up requests: 21")) shouldBe true
        ignored(IOException("Failed to bypass Cloudflare")) shouldBe true
        ignored(IOException("Chapter locked")) shouldBe true
    }

    @Test
    fun `missing or invalid cover metadata is ignored`() {
        ignored(IllegalStateException("Invalid image")) shouldBe true
        ignored(IllegalStateException("No cover specified")) shouldBe true
    }

    @Test
    fun `an evicted online-reader disk cache entry is ignored`() {
        val path = "/data/user/0/app.rokku/cache/chapter_disk_cache/9e90b9fb.0"
        ignored(FileNotFoundException("$path: open failed: ENOENT (No such file or directory)")) shouldBe true
    }

    @Test
    fun `expected source and browse outcomes are ignored by type`() {
        ignored(NoResultsException()) shouldBe true
        ignored(SourceNotFoundException("Source not installed", 123L)) shouldBe true
        ignored(BackupCreateException("Backup location is no longer accessible")) shouldBe true
    }

    @Test
    fun `HttpException is ignored only for auth, server, and not-found codes`() {
        ignored(HttpException(404)) shouldBe true
        ignored(HttpException(403)) shouldBe true
        ignored(HttpException(500)) shouldBe true
        ignored(HttpException(418)) shouldBe false
    }

    @Test
    fun `call timeouts and cancellations are ignored`() {
        ignored(SocketTimeoutException("timeout")) shouldBe true
        ignored(InterruptedIOException("timeout")) shouldBe true
        ignored(IOException("Canceled")) shouldBe true
    }

    @Test
    fun `source, cover file and local library conditions are ignored`() {
        ignored(IOException("Can't open InputStream")) shouldBe true
        ignored(Exception("Timed out waiting for WebView after 30s")) shouldBe true
        ignored(Exception("The Amazing Spider-Man (1962 - 1995) is not a valid directory")) shouldBe true
        ignored(Exception("Unrecognized archive format")) shouldBe true
    }

    @Test
    fun `a source returning HTML where JSON was expected is ignored`() {
        ignored(
            SerializationException(
                "Unexpected JSON token at offset 11: Expected EOF after parsing, but had h instead\n" +
                    "JSON input: <!DOCTYPE html><html lang=\"en\"><head>....",
            ),
        ) shouldBe true
    }

    @Test
    fun `a source extension's own login and token validation is ignored`() {
        ignored(IOException("Missing username or password")) shouldBe true
        ignored(IOException("Open webview to refresh token")) shouldBe true
    }

    @Test
    fun `an extension's encrypted preference failing to decrypt before JSON parsing is ignored`() {
        ignored(
            SerializationException(
                "Unexpected JSON token at offset 0: Expected start of the object '{', but had 'e' instead at path: \$\n" +
                    "JSON input: enc:v1:abafd3384362e833:jMmsq9.....",
            ),
        ) shouldBe true
    }

    @Test
    fun `a source rejecting a chapter or page request for reasons outside app control is ignored`() {
        ignored(IOException("Premium chapter. Not available.")) shouldBe true
        ignored(Exception("Chapter encryption unavailable")) shouldBe true
        ignored(RuntimeException("Set Tachidesk server url in extension settings")) shouldBe true
    }

    @Test
    fun `HttpException is ignored for malformed queries too`() {
        ignored(HttpException(400)) shouldBe true
    }

    @Test
    fun `an extension's bundled database missing an index is ignored`() {
        ignored(
            Exception(
                "m0: select `s`.`mangaID` ... from `mh01` as `s` - Can't find FULLTEXT index matching the column list",
            ),
        ) shouldBe true
    }

    @Test
    fun `a multisrc theme DTO missing fields is ignored`() {
        ignored(
            SerializationException(
                "Fields [value, data] are required for type with serial name " +
                    "'eu.kanade.tachiyomi.multisrc.mmrcms.SuggestionDto', but they were missing at path: \$[0]",
            ),
        ) shouldBe true
    }

    @Test
    fun `an extension failing to find its reader signer bindings is ignored`() {
        ignored(IOException("Reader signer bindings not found")) shouldBe true
    }

    @Test
    fun `an extension's own DTO missing a field is ignored`() {
        ignored(
            SerializationException(
                "Field 'baseUrl' is required for type with serial name " +
                    "'eu.kanade.tachiyomi.extension.en.comix.ChapterResponse.Pages', but it was missing at path: \$.result.pages",
            ),
        ) shouldBe true
    }

    @Test
    fun `Hikka's OAuth preference saved as the literal text null is ignored`() {
        ignored(
            SerializationException(
                "Unexpected JSON token at offset 0: Expected start of the object '{', but had 'n' instead at path: \$\n" +
                    "JSON input: null",
            ),
        ) shouldBe true
    }

    @Test
    fun `an extension's own source class missing from its installed APK is ignored`() {
        ignored(ClassNotFoundException("eu.kanade.tachiyomi.extension.ar.mangapro.ProComic")) shouldBe true
    }

    @Test
    fun `stale chapter metadata is ignored regardless of exact wording`() {
        ignored(IllegalStateException("Refresh Chapter List")) shouldBe true
        ignored(IllegalStateException("Refresh the chapter list.")) shouldBe true
        ignored(IllegalStateException("Could not find manga")) shouldBe true
        ignored(IllegalStateException("Refresh manga")) shouldBe true
    }

    @Test
    fun `extension-raised plain exceptions and corrupted CBZ reads are ignored`() {
        ignored(Exception("Nothing read from 2 site requests")) shouldBe true
        ignored(Exception("Chapter pages failed: HTTP 503")) shouldBe true
        ignored(
            Exception("Open in WebView to solve the captcha, or turn on \"Solve captchas\" in extension settings"),
        ) shouldBe true
        ignored(IllegalStateException("Reader pages HTTP 403: FORBIDDEN_EXCLUSIVE")) shouldBe true
        ignored(IllegalStateException("Locked chapter, unlock in WebView.")) shouldBe true
        ignored(HttpException(410)) shouldBe true
        ignored(IOException("Open in WebView to pass the site's verification")) shouldBe true
        ignored(Exception("Couldn't solve the site's captcha (HTTP error 500), open in WebView to solve it")) shouldBe true
        ignored(Exception("Chapter page 2 failed: HTTP 521")) shouldBe true
        ignored(Exception("Chapter page 2 failed: timeout")) shouldBe false
        ignored(IOException("User does not have the license of requested content")) shouldBe true
        ignored(
            IOException("Username or password cannot be empty.\nGo to Extensions > Details to input your credentials."),
        ) shouldBe true
        ignored(IOException("Open in WebView to set necessary cookies.")) shouldBe true
        ignored(Exception("WebView render process was killed")) shouldBe true
        ignored(ArchiveException("ZIP bad CRC: 0x7b114351 should be 0x3f25e0b2")) shouldBe true
        ignored(ArchiveException("Truncated ZIP file data")) shouldBe false
        ignored(ArchiveException("Damaged Zip archive")) shouldBe true
    }

    @Test
    fun `expired tracker sessions and a missing extension page list are ignored`() {
        ignored(IOException("java.lang.Exception: MangaBaka: The token is expired", Exception("MangaBaka: The token is expired"))) shouldBe true
        ignored(Exception("Hikka: The token is expired")) shouldBe true
        ignored(Exception("Page list not found")) shouldBe true
        ignored(Exception("Page list not found in chapter 12")) shouldBe false
        ignored(Exception("MangaBaka: Not authenticated")) shouldBe false
    }

    @Test
    fun `extension server errors, WebView prompts and logged-out Hikka are ignored`() {
        ignored(Exception("HTTP error 503")) shouldBe true
        ignored(Exception("HTTP error 521")) shouldBe true
        ignored(Exception("HTTP error 418")) shouldBe false
        ignored(Exception("HTTP error 5000")) shouldBe false
        ignored(IllegalStateException("Could not load images. Open in WebView and try again.")) shouldBe true
        ignored(IllegalStateException("Could not load images")) shouldBe false
        ignored(IOException("Manga catalog not found")) shouldBe true
        ignored(IOException("Manga catalog not found in cache dir")) shouldBe false
        ignored(IOException("java.lang.Exception: Hikka: You are not authorized", Exception("Hikka: You are not authorized"))) shouldBe true
        ignored(Exception("Hikka: Auth token info failed")) shouldBe false
    }

    @Test
    fun `extension captcha failures are ignored`() {
        ignored(Exception("Captcha Failed! Challenge failed in this browser (code: 300010)")) shouldBe true
        ignored(IllegalStateException("Captcha needs interaction, but the app isn't in the foreground")) shouldBe true
        ignored(IllegalStateException("Captcha needs interaction")) shouldBe false
        ignored(Exception("Captcha Failed! Unexpected response")) shouldBe false
    }

    @Test
    fun `legal blocks, localized extension HTTP hints and unconfigured extensions are ignored`() {
        ignored(HttpException(451)) shouldBe true
        ignored(HttpException(418)) shouldBe false
        ignored(
            IOException("HTTP error 404. Проверьте сайт. Попробуйте авторизоваться через WebView и обновите список."),
        ) shouldBe true
        ignored(IOException("HTTP error 404. Something else")) shouldBe false
        ignored(Exception("Set Address in Settings")) shouldBe true
        ignored(Exception("Set Address in Settings, then restart")) shouldBe false
        ignored(Exception("Log in via WebView and subscribe to the website's service.")) shouldBe true
        ignored(Exception("Log in via WebView")) shouldBe false
    }

    @Test
    fun `an image format the platform cannot region-decode is ignored`() {
        ignored(IOException("Image format not supported")) shouldBe true
        ignored(IOException("Image format not supported by the codec")) shouldBe false
    }

    @Test
    fun `a localized Cloudflare bypass failure is ignored through its cause`() {
        ignored(IOException("Fallo al evitar Cloudflare", CloudflareBypassException())) shouldBe true
        ignored(IOException("Fallo al evitar Cloudflare")) shouldBe false
    }

    // Same simple name as libarchive's exception, which the filter matches by name.
    private class ArchiveException(message: String) : Exception(message)

    // Same simple name as the private exception thrown by CloudflareInterceptor.
    private class CloudflareBypassException : Exception()

    @Test
    fun `the whole cause chain is walked`() {
        val wrapped = IOException("failed to load cover", IOException("stream was reset: INTERNAL_ERROR"))
        ignored(wrapped) shouldBe true
    }

    @Test
    fun `late foreground promotion and extension manifest failures are ignored`() {
        ignored(
            IllegalStateException(
                "Calls to setForegroundAsync() must complete before a ListenableWorker signals completion of work by returning an instance of Result.",
            ),
        ) shouldBe true
        ignored(IllegalStateException("Calls to setForegroundAsync() failed")) shouldBe false
        ignored(IOException("Error: manifest 428")) shouldBe true
        ignored(IOException("Error: manifest")) shouldBe false
        ignored(IOException("Error: manifest 428 in cache")) shouldBe false
    }

    @Test
    fun `extension page and migration failures and malformed comic info are ignored`() {
        ignored(IOException("Error: Reader module not found")) shouldBe true
        ignored(IOException("Reader module not found")) shouldBe false
        ignored(IllegalStateException("Failed to read the page list")) shouldBe true
        ignored(IllegalStateException("Failed to read the page list: boom")) shouldBe false
        ignored(IllegalStateException("getMangaUpdate must not be called concurrently for same manga")) shouldBe true
        ignored(Exception("Migrate this entry from \"Mangabat\" to \"Mangabat\" to continue reading")) shouldBe true
        ignored(Exception("Migrate the library")) shouldBe false
        ignored(HttpException(405)) shouldBe true
        ignored(HttpException(418)) shouldBe false
    }

    @Test
    fun `extension and storage failures seen in the November batch are ignored`() {
        ignored(IOException("Failed to pass browser check")) shouldBe true
        ignored(IOException("HTTP error 403")) shouldBe true
        ignored(IOException("HTTP error 418")) shouldBe false
        ignored(IllegalStateException("Missing Madara post ID from redirection")) shouldBe true
        ignored(Exception("The reader didn't load any pages")) shouldBe true
        ignored(Exception("Could not create split image file")) shouldBe true
        ignored(Exception("Could not create split image file for page 3")) shouldBe false
        ignored(java.net.ProtocolException("unexpected end of stream")) shouldBe true
        ignored(
            IOException(
                "java.lang.IllegalStateException: cannot make a new request because the previous response is still open: please call response.close()",
            ),
        ) shouldBe true
        ignored(FileNotFoundException("open failed: ENOENT (No such file or directory)")) shouldBe true
        ignored(FileNotFoundException("/data/user/0/app.rokku/files/x.db: open failed: ENOENT (No such file or directory)")) shouldBe false
        ignored(IllegalStateException("Requested chapter of id 337121 not found in chapter list")) shouldBe true
        ignored(IllegalStateException("Requested chapter of id abc not found in chapter list")) shouldBe false
    }

    @Test
    fun `unconfigured Drive extension and rejected request signing are ignored`() {
        ignored(Exception("Add Google Drive folder links in the extension settings")) shouldBe true
        ignored(IOException("Não foi possível assinar a requisição (HTTP 403)")) shouldBe true
        ignored(IOException("Não foi possível assinar a requisição")) shouldBe false
    }

    @Test
    fun `extension, cronet and brotli failures seen in the December batch are ignored`() {
        ignored(Exception("Chapter list is incomplete")) shouldBe true
        ignored(IOException("No pages found, open the chapter in WebView")) shouldBe true
        ignored(IOException("java.lang.Exception: CSRF token not found", Exception("CSRF token not found"))) shouldBe true
        ignored(IOException("The site refused the last request, try again in a few minutes")) shouldBe true
        ignored(SecurityException("まず、WebViewでログインしてください")) shouldBe true
        ignored(Exception("没有更多结果了")) shouldBe true
        ignored(IOException("Error HTTP 404")) shouldBe true
        ignored(IOException("Error HTTP 404 on cover")) shouldBe false
        ignored(
            IOException(
                "Exception in CronetUrlRequest: net::ERR_CONNECTION_RESET, ErrorCode=8, InternalErrorCode=-101, Retryable=true",
            ),
        ) shouldBe true
        ignored(IOException("Exception in CronetUrlRequest")) shouldBe false
        ignored(IOException("Brotli stream decoding failed", BrotliRuntimeException("symbol + repeatDelta > numSymbols"))) shouldBe true
        ignored(IOException("Brotli stream decoding failed")) shouldBe false
    }

    @Test
    fun `extension webview prompts and parser failures are ignored`() {
        ignored(IOException("Open the chapter in WebView to pass the site's check")) shouldBe true
        ignored(IllegalStateException("Solve captcha in WebView and retry")) shouldBe true
        ignored(IOException("Inicia sesión en WebView para leer este capítulo")) shouldBe true
        ignored(
            IOException(
                "Atualize o Android System WebView para ler este site",
                UnsupportedOperationException("CUSTOM_REQUEST_HEADERS is not supported on this WebView (requires Chromium 142+)"),
            ),
        ) shouldBe true
        ignored(IllegalStateException("ToonDex buildId not found")) shouldBe true
        ignored(Exception("Image src not found at https://example.com/manga/x/chapter-1/?style=list")) shouldBe true
        ignored(Exception("Image src not found")) shouldBe false
    }

    @Test
    fun `extension search and site state failures are ignored`() {
        ignored(Exception("No category \"uncensored\" was found")) shouldBe true
        ignored(Exception("No category was found")) shouldBe false
        ignored(Exception("Unknown query: \"female:lolicon\"")) shouldBe true
        ignored(Exception("Unknown query")) shouldBe false
        ignored(
            SerializationException(
                "Unexpected JSON token at offset 0: Expected start of the object '{', but had 'U' instead at path: \$\n" +
                    "JSON input: Under maintenance!",
            ),
        ) shouldBe true
        ignored(
            Exception("URL серии изменился. Перенесите/мигрируйте с HentaiLib на HentaiLib, чтобы список глав обновился."),
        ) shouldBe true
        ignored(Exception("Couldn't read the site's key, try again later")) shouldBe true
        ignored(IllegalStateException("Failed to find payload seeds")) shouldBe true
        ignored(IOException("No se encontró la lista de páginas")) shouldBe true
        ignored(HttpException(419)) shouldBe true
    }

    private class BrotliRuntimeException(message: String) : RuntimeException(message)

    @Test
    fun `extension rate limits, paid chapters and webview net errors are ignored`() {
        ignored(Exception("Too many requests, please try again in 3 seconds.")) shouldBe true
        ignored(Exception("Too many requests")) shouldBe false
        ignored(Exception("Эта глава платная. Используйте сайт, чтобы купить и прочитать ее.")) shouldBe true
        ignored(IOException("net::ERR_NETWORK_CHANGED")) shouldBe true
        ignored(IOException("net::ERR_NETWORK_CHANGED: extra")) shouldBe false
        ignored(
            SerializationException(
                "Unexpected JSON token at offset 116: Expected start of the array '[', but had 'n' instead " +
                    "at path: \$.data.comicInfo.items",
            ),
        ) shouldBe true
        ignored(IllegalStateException("Could not decode split image region")) shouldBe true
        ignored(
            Exception(
                "Keiyoushi Runtime isn't installed or didn't load. Install it from https://keiyoushi.github.io/runtime",
            ),
        ) shouldBe true
    }

    @Test
    fun `dns over https and jmcomic server errors are ignored`() {
        ignored(IOException("response: 502 ", IOException("response: 502 "))) shouldBe true
        ignored(IOException("response: 503 Service Unavailable")) shouldBe true
        ignored(IOException("response: 404 ")) shouldBe false
        ignored(Exception("禁漫服务器异常，请稍后重试")) shouldBe true
    }

    @Test
    fun `real bugs are still reported`() {
        ignored(IOException("write failed: ENOSPC (No space left on device)")) shouldBe false
        ignored(IllegalStateException("ViewModel was cleared")) shouldBe false
        ignored(NullPointerException("Attempt to read from null array")) shouldBe false
        ignored(IndexOutOfBoundsException("Index -1 out of bounds for length 17")) shouldBe false
    }

    @Test
    fun `an HTTP2 stream closed by the server mid-body is ignored, other EOFs are not`() {
        val http2Eof = EOFException().apply {
            stackTrace = arrayOf(
                StackTraceElement("okhttp3.internal.http2.Http2Stream${'$'}FramingSource", "receive", "Http2Stream.kt", 494),
            )
        }
        ignored(http2Eof) shouldBe true
        ignored(EOFException()) shouldBe false
        ignored(EOFException("End of input")) shouldBe false
    }

    @Test
    fun `a missing local-library chapter file is ignored`() {
        ignored(LocalChapterNotFoundException("Chapter not found")) shouldBe true
        ignored(Exception("Chapter not found")) shouldBe false
    }

    @Test
    fun `more extension and device outcomes from the 1_9_1 batch are ignored`() {
        ignored(IOException("Глава платная. Расширение отправляет данные на удаленный сервер ExManga только при открытии глав покупаемой манги.")) shouldBe true
        ignored(IllegalStateException("No images found on the mobile reader page")) shouldBe true
        ignored(IllegalStateException("Failed to get external storage files directory")) shouldBe true
    }

    @Test
    fun `extension outcomes from the 2026-12-28 batch are ignored`() {
        ignored(IOException("今日圖片讀取次數已達上限，請在擴展設定中登入帳號，或明天再來！")) shouldBe true
        ignored(Exception("Log in via WebView to read this episode")) shouldBe true
        ignored(IOException("El lector del sitio cambió, actualiza la extensión")) shouldBe true
        ignored(IOException("Failed to fetch challenge token!")) shouldBe true
        ignored(IOException("Captcha cancelled")) shouldBe true
        ignored(Exception("Atualize a lista de capítulos")) shouldBe true
        ignored(IOException("No se encontraron páginas en el capítulo")) shouldBe true
        ignored(IOException(SerializationException("Unexpected JSON token\nJSON input: app conf not found"))) shouldBe true
    }

    @Test
    fun `an empty stack is ignored only when the 8Muses extension raised it`() {
        val fromExtension = NoSuchElementException("ArrayDeque is empty.").apply {
            stackTrace = arrayOf(
                StackTraceElement("eu.kanade.tachiyomi.extension.en.eightmuses.EightMuses", "u", null, 3),
            )
        }
        ignored(fromExtension) shouldBe true
        ignored(NoSuchElementException("ArrayDeque is empty.")) shouldBe false
    }
}
