package com.coecho.newebplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerPolicyTest {

    @Test
    fun recognizesMusicUCookie() {
        assertTrue(PlayerPolicy.hasLoginCookie("MUSIC_U=abc123"))
        assertTrue(PlayerPolicy.hasLoginCookie("__csrf=x; MUSIC_U=abc123; NMTID=y"))
        assertTrue(PlayerPolicy.hasLoginCookie("foo=1;  MUSIC_U=abc123"))
    }

    @Test
    fun rejectsMissingOrEmptyMusicUCookie() {
        assertFalse(PlayerPolicy.hasLoginCookie(null))
        assertFalse(PlayerPolicy.hasLoginCookie(""))
        assertFalse(PlayerPolicy.hasLoginCookie("foo=1; bar=2"))
        assertFalse(PlayerPolicy.hasLoginCookie("MUSIC_U="))
        assertFalse(PlayerPolicy.hasLoginCookie("OTHER_MUSIC_U=abc"))
    }

    @Test
    fun recognizesPlayerUrl() {
        assertTrue(PlayerPolicy.isPlayerUrl("https://music.163.com/st/webplayer"))
        assertTrue(PlayerPolicy.isPlayerUrl("https://music.163.com/st/webplayer/"))
        assertTrue(PlayerPolicy.isPlayerUrl("https://music.163.com/st/webplayer?from=app"))
    }

    @Test
    fun rejectsOtherUrls() {
        assertFalse(PlayerPolicy.isPlayerUrl(null))
        assertFalse(PlayerPolicy.isPlayerUrl(""))
        assertFalse(PlayerPolicy.isPlayerUrl("about:blank"))
        assertFalse(PlayerPolicy.isPlayerUrl("https://music.163.com/"))
        assertFalse(PlayerPolicy.isPlayerUrl("http://music.163.com/st/webplayer"))
        assertFalse(PlayerPolicy.isPlayerUrl("https://music.163.com/st/webplayer/other"))
        assertFalse(PlayerPolicy.isPlayerUrl("https://evil.example/st/webplayer"))
        assertFalse(PlayerPolicy.isPlayerUrl("not a url"))
    }

    @Test
    fun exposesFixedDesktopUserAgent() {
        assertTrue(PlayerPolicy.DESKTOP_USER_AGENT.contains("Chrome/120.0.0.0"))
        assertTrue(PlayerPolicy.DESKTOP_USER_AGENT.contains("Windows NT 10.0"))
        assertEquals(false, PlayerPolicy.DESKTOP_USER_AGENT.contains("Android"))
    }

    @Test
    fun spaScriptReferencesAndroidBridge() {
        assertTrue(PlayerPolicy.SPA_READY_SCRIPT.contains("AndroidBridge.onPageReady"))
        assertTrue(PlayerPolicy.SPA_READY_SCRIPT.contains("#app"))
    }
}
