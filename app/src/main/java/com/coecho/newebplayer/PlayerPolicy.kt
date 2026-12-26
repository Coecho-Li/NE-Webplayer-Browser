package com.coecho.newebplayer

import java.net.URI
import java.net.URISyntaxException

/**
 * Pure policy constants and checks shared by the activity and unit tests.
 *
 * Keep this file free of Android framework classes so it can run as a plain JVM
 * unit test.
 */
object PlayerPolicy {
    const val PLAYER_URL = "https://music.163.com/st/webplayer"
    const val COOKIE_URL = "https://music.163.com"
    const val LOADING_TIMEOUT_MS = 8_000L
    const val LOGIN_POLL_INTERVAL_MS = 1_500L

    /** Fixed desktop Chrome UA. Never switch it per request or per launch. */
    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.0.0 Safari/537.36"

    private val MUSIC_U_REGEX = Regex("(?:^|;\\s*)MUSIC_U=[^;]+")

    /** Returns true when the Cookie header contains a non-empty MUSIC_U cookie. */
    fun hasLoginCookie(cookie: String?): Boolean =
        !cookie.isNullOrBlank() && MUSIC_U_REGEX.containsMatchIn(cookie)

    /**
     * True only for the SPA player page. Other NetEase pages (for example the
     * login page) use the ordinary onPageCommitVisible loading path.
     */
    fun isPlayerUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        return try {
            val uri = URI(url)
            uri.scheme.equals("https", ignoreCase = true) &&
                uri.host.equals("music.163.com", ignoreCase = true) &&
                (uri.path == "/st/webplayer" || uri.path == "/st/webplayer/")
        } catch (_: URISyntaxException) {
            false
        }
    }

    /**
     * Injected after onPageFinished for the SPA player. It polls for rendered
     * content and notifies the native side through the small AndroidBridge.
     * Native code still enforces the 8 second timeout fallback.
     */
    val SPA_READY_SCRIPT: String = """
        (function () {
          var attempts = 0;
          function hasRenderedContent() {
            var primary = document.querySelector('#app') || document.querySelector('#root');
            if (primary) {
              return primary.children.length > 0;
            }
            if (!document.body) {
              return false;
            }
            var children = document.body.children;
            for (var i = 0; i < children.length; i++) {
              var tag = children[i].tagName;
              if (tag !== 'SCRIPT' && tag !== 'STYLE' && tag !== 'NOSCRIPT') {
                return true;
              }
            }
            return false;
          }
          function check() {
            attempts += 1;
            if (hasRenderedContent()) {
              if (window.AndroidBridge && window.AndroidBridge.onPageReady) {
                window.AndroidBridge.onPageReady();
              }
              return;
            }
            if (attempts < 80) {
              setTimeout(check, 100);
            }
          }
          check();
        })();
    """.trimIndent()
}
