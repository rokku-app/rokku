package eu.kanade.tachiyomi.network.interceptor

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.widget.Toast
import androidx.core.content.ContextCompat
import co.touchlab.kermit.Logger
import eu.kanade.tachiyomi.network.AndroidCookieJar
import eu.kanade.tachiyomi.util.system.WebViewClientCompat
import eu.kanade.tachiyomi.util.system.isOutdated
import eu.kanade.tachiyomi.util.system.toWebViewHeaders
import eu.kanade.tachiyomi.util.system.toast
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import yokai.i18n.MR
import yokai.util.lang.getString
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

class CloudflareInterceptor(
    private val context: Context,
    private val cookieManager: AndroidCookieJar,
    defaultUserAgentProvider: () -> String,
) : WebViewInterceptor(context, defaultUserAgentProvider) {

    private val executor = ContextCompat.getMainExecutor(context)

    // Requests to a host share its lock while a challenge is solved under it alone, so concurrent requests wait for
    // one WebView instead of each opening their own
    private val hostLocks = ConcurrentHashMap<String, ReentrantReadWriteLock>()

    override fun shouldIntercept(response: Response): Boolean {
        // Checking the cf-mitigated header is the official way to detect a Cloudflare challenge:
        // https://developers.cloudflare.com/cloudflare-challenges/challenge-types/challenge-pages/detect-response/
        return response.header("cf-mitigated") == "challenge" && response.header("Server") in SERVER_CHECK
    }

    override fun intercept(chain: Interceptor.Chain): Response = intercept(chain, isRetry = false)

    private fun intercept(chain: Interceptor.Chain, isRetry: Boolean): Response {
        val request = chain.request()
        val lock = hostLocks.computeIfAbsent(request.url.host) { ReentrantReadWriteLock() }

        // Only wait for a running solve, and send the request without the lock: an extension's interceptor can wait
        // for its own request to the same host on another thread, which would never get the write lock otherwise
        val clearanceBefore = lock.read { clearance(request.url) }
        val response = chain.proceed(request)
        if (!shouldIntercept(response)) return response

        // The request may have been redirected and challenged on another site, which is where it has to be solved
        val challenged = response.request
        val clearance = if (challenged.url.isSameSiteAs(request.url)) clearanceBefore else response.sentClearance()

        var isClearedMeanwhile = false
        lock.write {
            if (chain.call().isCanceled()) {
                response.close()
                throw IOException("Canceled")
            }
            // Another request may have solved the challenge since this one was sent
            if (isCleared(challenged.url, clearance)) {
                response.close()
                isClearedMeanwhile = true
            } else {
                if (!prepareWebView()) return response
                solve(challenged, response, clearance)
            }
        }

        // Solve the challenge after all if the new clearance doesn't work either
        if (isClearedMeanwhile && !isRetry) return intercept(chain, isRetry = true)

        return chain.proceed(request)
    }

    override fun intercept(chain: Interceptor.Chain, request: Request, response: Response): Response {
        solve(response.request, response, clearance(response.request.url))
        return chain.proceed(request)
    }

    private fun HttpUrl.isSameSiteAs(other: HttpUrl): Boolean {
        return scheme == other.scheme && host == other.host && port == other.port
    }

    private fun Response.sentClearance(): String? {
        return networkResponse?.request?.header("Cookie").orEmpty()
            .split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("cf_clearance=") }
            ?.substringAfter("=")
    }

    private fun clearance(url: HttpUrl): String? {
        return cookieManager.get(url).firstOrNull { it.name == "cf_clearance" }?.value
    }

    private fun isCleared(url: HttpUrl, previousClearance: String?): Boolean {
        val clearance = clearance(url)
        return !clearance.isNullOrBlank() && clearance != previousClearance
    }

    private fun solve(request: Request, response: Response, clearance: String?) {
        try {
            response.close()
            cookieManager.remove(request.url, COOKIE_NAMES, 0)
            resolveWithWebView(request, clearance)
        }
        // Because OkHttp's enqueue only handles IOExceptions, wrap the exception so that
        // we don't crash the entire app
        catch (e: CloudflareBypassException) {
            throw IOException(context.getString(MR.strings.failed_to_bypass_cloudflare), e)
        } catch (e: Exception) {
            // Throwing it cleared the flag, which the owner of this thread may still check
            if (e is InterruptedException) Thread.currentThread().interrupt()
            throw IOException(e)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun resolveWithWebView(originalRequest: Request, originalClearance: String?) {
        // We need to lock this thread until the WebView finds the challenge solution url, because
        // OkHttp doesn't support asynchronous interceptors.
        val latch = CountDownLatch(1)

        var webview: WebView? = null

        var challengeFound = false
        var cloudflareBypassed = false
        var isRenderProcessGone = false

        val origRequestUrl = originalRequest.url.toString()
        // A WebView can only load a page with GET, and loading the url of another method usually reaches an
        // endpoint that answers GET without a challenge to solve. The clearance covers the whole site, so it's
        // earned on the site's root page instead.
        val challengeUrl = if (originalRequest.method == "GET") {
            origRequestUrl
        } else {
            originalRequest.url.newBuilder().encodedPath("/").query(null).fragment(null).build().toString()
        }
        val headers = originalRequest.headers.toWebViewHeaders()

        var hasWebViewFailed = false

        // Anything the WebView throws on the main thread, like while it is being updated, would kill the app
        fun executeCatching(block: () -> Unit) = executor.execute {
            try {
                block()
            } catch (e: Throwable) {
                Logger.e(e) { "WebView failed during Cloudflare bypass: host=${originalRequest.url.host}" }
                hasWebViewFailed = true
                latch.countDown()
            }
        }

        executeCatching {
            webview = createWebView(originalRequest)

            webview.webViewClient = object : WebViewClientCompat() {
                override fun onPageFinished(view: WebView, url: String) {
                    if (isCleared(originalRequest.url, originalClearance)) {
                        cloudflareBypassed = true
                        latch.countDown()
                    }

                    if (url == challengeUrl && !challengeFound) {
                        // The first request didn't return the challenge, abort.
                        latch.countDown()
                    }
                }

                override fun onReceivedErrorCompat(
                    view: WebView,
                    errorCode: Int,
                    description: String?,
                    failingUrl: String,
                    isMainFrame: Boolean,
                ) {
                    if (isMainFrame) {
                        if (errorCode in ERROR_CODES) {
                            // Found the Cloudflare challenge page.
                            challengeFound = true
                        } else {
                            // Unlock thread, the challenge wasn't found.
                            latch.countDown()
                        }
                    }
                }

                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    // Not handling it kills the app, failing the bypass is enough
                    Logger.e {
                        "WebView renderer gone during Cloudflare bypass: crashed=${detail.didCrash()}, " +
                            "priority=${detail.rendererPriorityAtExit()}, url=$origRequestUrl"
                    }
                    isRenderProcessGone = true
                    latch.countDown()
                    return true
                }
            }

            webview.loadUrl(challengeUrl, headers)
        }

        try {
            latch.awaitFor30Seconds()
        } finally {
            executeCatching {
                // Only destroy can be called on a WebView whose renderer is gone, and after a failed setup, what threw
                // there may throw here too
                if (isRenderProcessGone || hasWebViewFailed) return@executeCatching
                if (!cloudflareBypassed && webview?.isOutdated() == true) {
                    context.toast(MR.strings.please_update_webview, Toast.LENGTH_LONG)
                }
                webview?.stopLoading()
            }
            // Apart from the block above, so it runs even if that one throws
            executeCatching { webview?.destroy() }
        }

        // Throw exception if we failed to bypass Cloudflare
        if (!cloudflareBypassed) {
            throw CloudflareBypassException()
        }
    }
}

private val ERROR_CODES = listOf(403, 503)
private val SERVER_CHECK = arrayOf("cloudflare-nginx", "cloudflare")
private val COOKIE_NAMES = listOf("cf_clearance")

private class CloudflareBypassException : Exception()
