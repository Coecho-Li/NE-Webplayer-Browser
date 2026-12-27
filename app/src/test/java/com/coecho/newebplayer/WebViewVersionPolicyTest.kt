package com.coecho.newebplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebViewVersionPolicyTest {

    @Test
    fun parsesAndroidWebViewUserAgent() {
        val ua = "Mozilla/5.0 (Linux; Android 9; Pixel 2 Build/PQ3A.190801.002; wv) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 " +
            "Chrome/70.0.3538.110 Mobile Safari/537.36"
        assertEquals("70.0.3538.110", WebViewVersionPolicy.parseChromiumVersion(ua))
    }

    @Test
    fun parsesChromeAndChromiumTokens() {
        val desktop = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        assertEquals("120.0.0.0", WebViewVersionPolicy.parseChromiumVersion(desktop))
        assertEquals("90.0.4430.212", WebViewVersionPolicy.parseChromiumVersion("Chromium/90.0.4430.212"))
    }

    @Test
    fun returnsNullWhenVersionIsMissing() {
        assertNull(WebViewVersionPolicy.parseChromiumVersion(null))
        assertNull(WebViewVersionPolicy.parseChromiumVersion(""))
        assertNull(WebViewVersionPolicy.parseChromiumVersion("Mozilla/5.0 Safari/537.36"))
        assertNull(WebViewVersionPolicy.chromiumMajor(null))
    }

    @Test
    fun detectsVersionsBelowMinimum() {
        assertTrue(WebViewVersionPolicy.isVersionLow(70))
        assertTrue(WebViewVersionPolicy.isVersionLow(89))
        assertFalse(WebViewVersionPolicy.isVersionLow(90))
        assertFalse(WebViewVersionPolicy.isVersionLow(120))
        assertFalse(WebViewVersionPolicy.isVersionLow(null))
        assertEquals(90, WebViewVersionPolicy.MIN_CHROMIUM_MAJOR)
    }

    @Test
    fun classifiesSystemAndOtherProviders() {
        assertEquals(
            WebViewVersionPolicy.ProviderKind.SYSTEM,
            WebViewVersionPolicy.classifyProvider("com.google.android.webview", isSystemApp = true)
        )
        assertEquals(
            WebViewVersionPolicy.ProviderKind.SYSTEM,
            WebViewVersionPolicy.classifyProvider("com.android.webview", isSystemApp = true)
        )
        assertEquals(
            WebViewVersionPolicy.ProviderKind.SYSTEM,
            WebViewVersionPolicy.classifyProvider("com.huawei.webview", isSystemApp = true)
        )
        assertEquals(
            WebViewVersionPolicy.ProviderKind.OTHER,
            WebViewVersionPolicy.classifyProvider("com.android.chrome", isSystemApp = true)
        )
        assertEquals(
            WebViewVersionPolicy.ProviderKind.OTHER,
            WebViewVersionPolicy.classifyProvider("org.example.webview", isSystemApp = false)
        )
        assertEquals(
            WebViewVersionPolicy.ProviderKind.UNKNOWN,
            WebViewVersionPolicy.classifyProvider(null, isSystemApp = false)
        )
    }
}
