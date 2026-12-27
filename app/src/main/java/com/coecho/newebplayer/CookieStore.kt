package com.coecho.newebplayer

import android.webkit.CookieManager
import android.webkit.WebStorage

object CookieStore {
    private val exportUrls = listOf(PlayerPolicy.COOKIE_URL, PlayerPolicy.PLAYER_URL)

    fun isLoggedIn(): Boolean =
        PlayerPolicy.hasLoginCookie(CookieManager.getInstance().getCookie(PlayerPolicy.COOKIE_URL))

    fun collect(): Map<String, String> {
        val manager = CookieManager.getInstance()
        val result = LinkedHashMap<String, String>()
        for (url in exportUrls) {
            val cookie = manager.getCookie(url).orEmpty()
            if (cookie.isNotBlank()) {
                result[url] = cookie
            }
        }
        return result
    }

    fun exportText(snapshot: Map<String, String> = collect()): String = buildString {
        appendLine("# NE-Webplayer-Browser Cookie export")
        appendLine("# Warning: contains login credentials; keep it private.")
        if (snapshot.isEmpty()) {
            appendLine("(no cookies)")
        } else {
            for ((url, cookie) in snapshot) {
                append('[').append(url).append("]\n")
                append(cookie).append('\n')
            }
        }
    }.trimEnd() + "\n"

    fun clearAll(onResult: (Boolean) -> Unit) {
        val manager = CookieManager.getInstance()
        manager.removeAllCookies { success ->
            manager.flush()
            WebStorage.getInstance().deleteAllData()
            onResult(success)
        }
    }
}
