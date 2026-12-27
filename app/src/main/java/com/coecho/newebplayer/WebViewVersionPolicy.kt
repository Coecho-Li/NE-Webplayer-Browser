package com.coecho.newebplayer

/**
 * Pure policy helpers for detecting the system WebView provider and its
 * Chromium version. Keep this file free of Android framework classes so it
 * can run as a plain JVM unit test.
 */
object WebViewVersionPolicy {
    /**
     * The player CSS uses flex gap and inset, which need Chromium 84/87+.
     * Require 90+ to leave a little headroom and flag clearly outdated WebView.
     */
    const val MIN_CHROMIUM_MAJOR = 90

    enum class ProviderKind {
        SYSTEM,
        OTHER,
        UNKNOWN
    }

    private val CHROME_VERSION_REGEX =
        Regex("""(?:Chrome|Chromium)/([0-9]+(?:\.[0-9]+)*)""")

    /** Extracts the full Chromium version, for example "120.0.6099.230". */
    fun parseChromiumVersion(userAgent: String?): String? =
        userAgent?.let { CHROME_VERSION_REGEX.find(it)?.groupValues?.getOrNull(1) }

    fun chromiumMajor(version: String?): Int? =
        version?.substringBefore('.')?.toIntOrNull()

    fun isVersionLow(major: Int?): Boolean =
        major != null && major < MIN_CHROMIUM_MAJOR

    fun classifyProvider(packageName: String?, isSystemApp: Boolean): ProviderKind {
        val pkg = packageName?.trim()?.lowercase().orEmpty()
        if (pkg.isEmpty()) return ProviderKind.UNKNOWN

        if (pkg == "com.google.android.webview" || pkg == "com.android.webview") {
            return ProviderKind.SYSTEM
        }
        if (pkg.contains("chrome")) {
            return ProviderKind.OTHER
        }
        if (pkg.contains("webview") && isSystemApp) {
            return ProviderKind.SYSTEM
        }
        return ProviderKind.OTHER
    }
}
