package eu.kanade.tachiyomi.util.system

import androidx.webkit.UserAgentMetadata
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WebViewUtilTest {

    // As Chrome 158 and WebView 157 send them
    @Test
    fun `brands follow the claimed version`() {
        assertEquals(
            listOf(
                Triple("Chromium", "158", "158.0.8127.42"),
                Triple("Not.A/Brand", "24", "24.0.0.0"),
                Triple("Google Chrome", "158", "158.0.8127.42"),
            ),
            chromeBrandVersions(158, "158.0.8127.42"),
        )
        assertEquals(
            listOf("Not-A.Brand", "Google Chrome", "Chromium"),
            chromeBrandVersions(157, "157.0.8103.50").map { it.first },
        )
    }

    @Test
    fun `a phone user agent keeps the hints of the device`() {
        val hints = deviceHints("Linux; Android 10; K", "Mobile Safari/537.36")
        assertEquals("Android", hints.platform)
        assertEquals("16.0.0", hints.platformVersion)
        assertEquals("Pixel 9", hints.model)
        assertEquals("", hints.architecture)
        assertEquals(UserAgentMetadata.BITNESS_DEFAULT, hints.bitness)
        assertEquals(true, hints.isMobile)
    }

    @Test
    fun `a tablet user agent isn't mobile`() {
        val hints = deviceHints("Linux; Android 10; K", "Safari/537.36")
        assertEquals("Android", hints.platform)
        assertEquals("Pixel 9", hints.model)
        assertEquals(false, hints.isMobile)
    }

    @Test
    fun `a desktop user agent drops the hints of the device`() {
        val windows = deviceHints("Windows NT 10.0; Win64; x64", "Safari/537.36")
        assertEquals("Windows", windows.platform)
        assertEquals("19.0.0", windows.platformVersion)
        assertEquals("", windows.model)
        assertEquals("x86", windows.architecture)
        assertEquals(64, windows.bitness)
        assertEquals(false, windows.isMobile)

        val mac = deviceHints("Macintosh; Intel Mac OS X 10_15_7", "Safari/537.36")
        assertEquals("macOS", mac.platform)
        assertEquals("arm", mac.architecture)
        assertEquals("", mac.model)

        val linux = deviceHints("X11; Linux x86_64", "Safari/537.36")
        assertEquals("Linux", linux.platform)
        assertEquals("", linux.platformVersion)
        assertEquals("x86", linux.architecture)
    }

    private fun deviceHints(system: String, suffix: String): UserAgentMetadata {
        val userAgent = "Mozilla/5.0 ($system) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 $suffix"
        return UserAgentMetadata.Builder()
            .setPlatform("Android")
            .setPlatformVersion("16.0.0")
            .setModel("Pixel 9")
            .setArchitecture("")
            .setMobile(true)
            .setDevice(userAgent)
            .build()
    }
}
