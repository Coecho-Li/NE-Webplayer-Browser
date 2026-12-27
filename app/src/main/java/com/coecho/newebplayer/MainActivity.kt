package com.coecho.newebplayer

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * Single WebView container for https://music.163.com/st/webplayer.
 *
 * The native layer only provides the container, loading/error experience and
 * cookie persistence. All NetEase requests and session handling stay inside
 * the WebView so UA, cookies and device fingerprint remain consistent.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var loadingOverlay: View
    private lateinit var errorOverlay: View
    private lateinit var errorMessage: TextView
    private lateinit var retryButton: Button
    private lateinit var loadProgress: ProgressBar
    private lateinit var compatOverlay: View
    private lateinit var compatMessage: TextView

    private val mainHandler = Handler(Looper.getMainLooper())

    private var isResumed = false
    private var hasErrorForCurrentLoad = false
    private var loadingHideStarted = false
    private var playHintShown = false

    private var loginPollActive = false
    private var reportedLogin = false

    private val hideLoadingTimeout = Runnable {
        hideLoadingWithFade()
        hideProgressWithFade()
    }

    private val hideProgressRunnable = Runnable { hideProgressWithFade() }

    private val loginPollRunnable = object : Runnable {
        override fun run() {
            if (!isResumed || !loginPollActive) return

            val cookie = CookieManager.getInstance().getCookie(PlayerPolicy.COOKIE_URL)
            if (PlayerPolicy.hasLoginCookie(cookie)) {
                loginPollActive = false
                CookieManager.getInstance().flush()
                if (!reportedLogin) {
                    reportedLogin = true
                    Log.i(TAG, "MUSIC_U cookie detected; login state persisted")
                }
            } else {
                reportedLogin = false
                mainHandler.postDelayed(this, PlayerPolicy.LOGIN_POLL_INTERVAL_MS)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val root = findViewById<View>(R.id.root)
        UiModeUtils.applyEdgeToEdge(this, root)

        webView = findViewById(R.id.web_view)
        loadingOverlay = findViewById(R.id.loading_overlay)
        errorOverlay = findViewById(R.id.error_overlay)
        errorMessage = findViewById(R.id.error_message)
        retryButton = findViewById(R.id.retry_button)
        loadProgress = findViewById(R.id.load_progress)
        compatOverlay = findViewById(R.id.compat_overlay)
        compatMessage = findViewById(R.id.compat_message)

        retryButton.setOnClickListener { retryLoading() }
        findViewById<Button>(R.id.compat_settings_button).setOnClickListener {
            requestProviderChange()
        }
        findViewById<Button>(R.id.compat_continue_button).setOnClickListener {
            continueAfterCompatibilityWarning()
        }

        val webViewDetails = WebViewSupport.detect(this)
        Log.i(
            TAG,
            "WebView provider=${webViewDetails.providerPackage} " +
                "providerVersion=${webViewDetails.providerVersionName} " +
                "chromium=${webViewDetails.chromiumVersion} " +
                "kind=${webViewDetails.providerKind} low=${webViewDetails.isVersionLow}"
        )

        configureWebView()
        configureBackNavigation()

        if (webViewDetails.isVersionLow) {
            showCompatibilityWarning(webViewDetails)
        } else {
            showLoading()
            webView.loadUrl(PlayerPolicy.PLAYER_URL)
        }
    }

    private fun showCompatibilityWarning(details: WebViewSupport.Details) {
        hideLoadingImmediately()
        hideProgressImmediately()
        compatMessage.text = getString(
            R.string.compat_message,
            details.chromiumMajor ?: 0,
            details.providerLabel ?: details.providerPackage
                ?: getString(R.string.settings_webview_provider_unknown),
            WebViewVersionPolicy.MIN_CHROMIUM_MAJOR
        )
        compatOverlay.alpha = 0f
        compatOverlay.visibility = View.VISIBLE
        compatOverlay.animate().alpha(1f).setDuration(ERROR_FADE_MS).start()
    }

    private fun continueAfterCompatibilityWarning() {
        compatOverlay.visibility = View.GONE
        hasErrorForCurrentLoad = false
        showLoading()
        webView.loadUrl(PlayerPolicy.PLAYER_URL)
    }

    private fun requestProviderChange() {
        when (WebViewSupport.openProviderPicker(this)) {
            WebViewSupport.ProviderPickerResult.OPENED_PICKER ->
                Toast.makeText(this, R.string.settings_webview_restart_hint, Toast.LENGTH_LONG).show()
            WebViewSupport.ProviderPickerResult.OPENED_DEVELOPER_SETTINGS ->
                Toast.makeText(this, R.string.settings_webview_picker_fallback, Toast.LENGTH_LONG).show()
            WebViewSupport.ProviderPickerResult.UNAVAILABLE ->
                Toast.makeText(this, R.string.settings_webview_picker_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.setBackgroundColor(ContextCompat.getColor(this, R.color.player_background))
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            @Suppress("DEPRECATION")
            databaseEnabled = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            userAgentString = PlayerPolicy.DESKTOP_USER_AGENT
            cacheMode = WebSettings.LOAD_DEFAULT
            // Respect the browser autoplay policy: playback needs a user gesture.
            mediaPlaybackRequiresUserGesture = true
            allowFileAccess = false
            allowContentAccess = false
        }

        webView.addJavascriptInterface(PageBridge(), BRIDGE_NAME)
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                updateLoadingProgress(newProgress)
            }
        }
        webView.webViewClient = PlayerWebViewClient()
    }

    private fun configureBackNavigation() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        )
    }

    private fun showLoading() {
        mainHandler.removeCallbacks(hideLoadingTimeout)
        loadingOverlay.animate().cancel()
        loadingOverlay.alpha = 1f
        loadingOverlay.visibility = View.VISIBLE
        loadingHideStarted = false
        mainHandler.postDelayed(hideLoadingTimeout, PlayerPolicy.LOADING_TIMEOUT_MS)

        mainHandler.removeCallbacks(hideProgressRunnable)
        loadProgress.animate().cancel()
        loadProgress.alpha = 1f
        loadProgress.progress = 0
        loadProgress.visibility = View.VISIBLE
    }

    private fun updateLoadingProgress(progress: Int) {
        mainHandler.removeCallbacks(hideProgressRunnable)
        if (progress >= MAX_PROGRESS) {
            loadProgress.progress = MAX_PROGRESS
            mainHandler.postDelayed(hideProgressRunnable, PROGRESS_HIDE_DELAY_MS)
        } else {
            loadProgress.animate().cancel()
            loadProgress.alpha = 1f
            loadProgress.progress = progress
            loadProgress.visibility = View.VISIBLE
        }
    }

    private fun hideProgressWithFade() {
        if (loadProgress.visibility != View.VISIBLE) return
        loadProgress.animate().cancel()
        loadProgress.animate()
            .alpha(0f)
            .setDuration(PROGRESS_FADE_MS)
            .withEndAction {
                loadProgress.visibility = View.GONE
                loadProgress.alpha = 1f
            }
            .start()
    }

    private fun hideProgressImmediately() {
        mainHandler.removeCallbacks(hideProgressRunnable)
        loadProgress.animate().cancel()
        loadProgress.visibility = View.GONE
        loadProgress.alpha = 1f
    }

    private fun hideLoadingWithFade() {
        mainHandler.removeCallbacks(hideLoadingTimeout)
        if (loadingOverlay.visibility != View.VISIBLE || loadingHideStarted) return

        loadingHideStarted = true
        loadingOverlay.animate()
            .alpha(0f)
            .setDuration(LOADING_FADE_MS)
            .withEndAction {
                loadingOverlay.visibility = View.GONE
                loadingOverlay.alpha = 1f
                loadingHideStarted = false
                maybeShowPlayHint()
            }
            .start()
    }

    private fun hideLoadingImmediately() {
        mainHandler.removeCallbacks(hideLoadingTimeout)
        loadingOverlay.animate().cancel()
        loadingOverlay.visibility = View.GONE
        loadingOverlay.alpha = 1f
        loadingHideStarted = false
    }

    private fun showError(message: String) {
        hasErrorForCurrentLoad = true
        hideLoadingImmediately()
        hideProgressImmediately()
        errorMessage.text = message
        errorOverlay.alpha = 0f
        errorOverlay.visibility = View.VISIBLE
        errorOverlay.animate().alpha(1f).setDuration(ERROR_FADE_MS).start()
    }

    private fun retryLoading() {
        hasErrorForCurrentLoad = false
        errorOverlay.visibility = View.GONE
        showLoading()

        val currentUrl = webView.url
        if (currentUrl.isNullOrBlank() || currentUrl == "about:blank") {
            webView.loadUrl(PlayerPolicy.PLAYER_URL)
        } else {
            webView.reload()
        }
    }

    private fun maybeShowPlayHint() {
        if (playHintShown || isFinishing || isDestroyed) return
        if (!PlayerPolicy.isPlayerUrl(webView.url)) return

        playHintShown = true
        Toast.makeText(this, R.string.play_hint_toast, Toast.LENGTH_LONG).show()
    }

    private fun startLoginPolling() {
        if (loginPollActive) return
        loginPollActive = true
        mainHandler.removeCallbacks(loginPollRunnable)
        mainHandler.post(loginPollRunnable)
    }

    private fun stopLoginPolling() {
        loginPollActive = false
        mainHandler.removeCallbacks(loginPollRunnable)
    }

    override fun onResume() {
        super.onResume()
        isResumed = true
        webView.onResume()
        CookieManager.getInstance().flush()
        startLoginPolling()
    }

    override fun onPause() {
        isResumed = false
        stopLoginPolling()
        CookieManager.getInstance().flush()
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        loginPollActive = false
        CookieManager.getInstance().flush()

        loadProgress.animate().cancel()
        webView.removeJavascriptInterface(BRIDGE_NAME)
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()

        super.onDestroy()
    }

    private inner class PageBridge {
        @JavascriptInterface
        fun onPageReady() {
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                hideLoadingWithFade()
            }
        }
    }

    private inner class PlayerWebViewClient : WebViewClient() {
        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            hasErrorForCurrentLoad = false
            errorOverlay.visibility = View.GONE
            if (!url.isNullOrBlank() && url != "about:blank") {
                showLoading()
            }
        }

        override fun onPageCommitVisible(view: WebView?, url: String?) {
            super.onPageCommitVisible(view, url)
            // The player is an SPA: wait for the JS-ready bridge instead of
            // revealing an empty shell. Ordinary pages can fade in directly.
            if (!PlayerPolicy.isPlayerUrl(url)) {
                hideLoadingWithFade()
            }
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            CookieManager.getInstance().flush()

            if (hasErrorForCurrentLoad) return

            if (PlayerPolicy.isPlayerUrl(url)) {
                view?.evaluateJavascript(PlayerPolicy.SPA_READY_SCRIPT, null)
            } else {
                hideLoadingWithFade()
            }
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?
        ) {
            if (request?.isForMainFrame != true) return
            showError(getString(R.string.error_message))
        }

        override fun onReceivedHttpError(
            view: WebView?,
            request: WebResourceRequest?,
            errorResponse: WebResourceResponse?
        ) {
            if (request?.isForMainFrame != true) return
            val statusCode = errorResponse?.statusCode ?: return
            if (statusCode >= HTTP_ERROR_THRESHOLD) {
                showError(getString(R.string.error_http, statusCode))
            }
        }

        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: SslError?
        ) {
            // Never proceed through certificate errors; let the user retry.
            handler?.cancel()
            showError(getString(R.string.error_ssl))
        }

        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?
        ): Boolean {
            val uri = request?.url ?: return false
            val scheme = uri.scheme?.lowercase()
            if (scheme == "http" || scheme == "https") {
                // Keep navigation inside the WebView so the WebView cookie jar
                // stays the single session store.
                return false
            }
            return openExternal(uri)
        }
    }

    private fun openExternal(uri: Uri): Boolean =
        try {
            startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }

    private companion object {
        const val TAG = "NEWebplayer"
        const val BRIDGE_NAME = "AndroidBridge"
        const val LOADING_FADE_MS = 250L
        const val ERROR_FADE_MS = 150L
        const val PROGRESS_FADE_MS = 200L
        const val PROGRESS_HIDE_DELAY_MS = 250L
        const val MAX_PROGRESS = 100
        const val HTTP_ERROR_THRESHOLD = 400
    }
}
