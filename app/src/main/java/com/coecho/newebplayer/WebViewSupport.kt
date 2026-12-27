package com.coecho.newebplayer

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Settings
import android.webkit.WebSettings
import android.webkit.WebView

/**
 * Detects the active WebView provider/version and opens the system WebView
 * provider picker. Switching providers is owned by Android; this app only
 * launches the official picker and asks the user to reopen the app afterwards.
 */
object WebViewSupport {

    data class Details(
        val providerPackage: String?,
        val providerLabel: String?,
        val providerVersionName: String?,
        val providerKind: WebViewVersionPolicy.ProviderKind,
        val chromiumVersion: String?,
        val chromiumMajor: Int?
    ) {
        val isVersionLow: Boolean
            get() = WebViewVersionPolicy.isVersionLow(chromiumMajor)
    }

    enum class ProviderPickerResult {
        OPENED_PICKER,
        OPENED_DEVELOPER_SETTINGS,
        UNAVAILABLE
    }

    fun detect(context: Context): Details {
        val packageInfo = runCatching { WebView.getCurrentWebViewPackage() }.getOrNull()
        val appInfo = packageInfo?.applicationInfo
        val label = appInfo?.let { info ->
            runCatching { context.packageManager.getApplicationLabel(info).toString() }.getOrNull()
        }
        val isSystemApp = appInfo != null &&
            (appInfo.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
        val defaultUserAgent = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
        val chromiumVersion = WebViewVersionPolicy.parseChromiumVersion(defaultUserAgent)

        return Details(
            providerPackage = packageInfo?.packageName,
            providerLabel = label,
            providerVersionName = packageInfo?.versionName,
            providerKind = WebViewVersionPolicy.classifyProvider(packageInfo?.packageName, isSystemApp),
            chromiumVersion = chromiumVersion,
            chromiumMajor = WebViewVersionPolicy.chromiumMajor(chromiumVersion)
        )
    }

    fun openProviderPicker(activity: Activity): ProviderPickerResult {
        if (startSafely(activity, Intent(Settings.ACTION_WEBVIEW_SETTINGS))) {
            return ProviderPickerResult.OPENED_PICKER
        }
        if (startSafely(activity, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))) {
            return ProviderPickerResult.OPENED_DEVELOPER_SETTINGS
        }
        return ProviderPickerResult.UNAVAILABLE
    }

    private fun startSafely(activity: Activity, intent: Intent): Boolean =
        try {
            activity.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
}
