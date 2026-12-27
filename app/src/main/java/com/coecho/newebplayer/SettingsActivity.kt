package com.coecho.newebplayer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.content.ContextCompat
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Preferences screen exposed to the system Settings app through
 * ACTION_APPLICATION_PREFERENCES, so the player itself stays free of an
 * overlaid settings button.
 */
class SettingsActivity : AppCompatActivity() {

    private lateinit var loginStatus: TextView
    private lateinit var webViewProviderStatus: TextView
    private lateinit var webViewVersionStatus: TextView
    private var pendingCookieExport: String? = null

    private val createCookieDocument = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val content = pendingCookieExport
        pendingCookieExport = null
        if (uri != null && content != null) {
            writeCookieFile(uri, content)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        val root = findViewById<View>(R.id.settings_root)
        UiModeUtils.applyEdgeToEdge(this, root)

        val toolbar = findViewById<Toolbar>(R.id.settings_toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.apply {
            title = getString(R.string.settings_title)
            setDisplayHomeAsUpEnabled(true)
        }
        toolbar.setNavigationOnClickListener { finish() }

        loginStatus = findViewById(R.id.login_status)
        webViewProviderStatus = findViewById(R.id.webview_provider_status)
        webViewVersionStatus = findViewById(R.id.webview_version_status)

        setupThemeGroup()

        findViewById<Button>(R.id.webview_provider_button).setOnClickListener {
            chooseWebViewProvider()
        }
        findViewById<Button>(R.id.export_cookies_button).setOnClickListener { exportCookies() }
        findViewById<Button>(R.id.copy_cookies_button).setOnClickListener { copyCookies() }
        findViewById<Button>(R.id.clear_cookies_button).setOnClickListener { confirmClearCookies() }
        findViewById<Button>(R.id.open_player_button).setOnClickListener {
            startActivity(Intent(this, MainActivity::class.java))
        }
    }

    override fun onResume() {
        super.onResume()
        updateLoginStatus()
        updateWebViewStatus()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun setupThemeGroup() {
        val group = findViewById<RadioGroup>(R.id.theme_group)
        val checkedId = when (AppPrefs.getThemeMode(this)) {
            AppPrefs.THEME_LIGHT -> R.id.theme_light
            AppPrefs.THEME_DARK -> R.id.theme_dark
            else -> R.id.theme_system
        }
        group.check(checkedId)
        group.setOnCheckedChangeListener { _, id ->
            val mode = when (id) {
                R.id.theme_light -> AppPrefs.THEME_LIGHT
                R.id.theme_dark -> AppPrefs.THEME_DARK
                else -> AppPrefs.THEME_SYSTEM
            }
            if (mode != AppPrefs.getThemeMode(this)) {
                AppPrefs.setThemeMode(this, mode)
                AppPrefs.applyTheme(this)
            }
        }
    }

    private fun updateLoginStatus() {
        loginStatus.text = getString(
            if (CookieStore.isLoggedIn()) {
                R.string.settings_status_logged_in
            } else {
                R.string.settings_status_logged_out
            }
        )
    }

    private fun updateWebViewStatus() {
        val details = WebViewSupport.detect(this)
        val kindLabel = when (details.providerKind) {
            WebViewVersionPolicy.ProviderKind.SYSTEM ->
                getString(R.string.settings_webview_provider_system)
            WebViewVersionPolicy.ProviderKind.OTHER ->
                getString(R.string.settings_webview_provider_other)
            WebViewVersionPolicy.ProviderKind.UNKNOWN ->
                getString(R.string.settings_webview_provider_unknown)
        }
        val providerPackage = details.providerPackage
        webViewProviderStatus.text = if (providerPackage == null) {
            getString(R.string.settings_webview_provider_none)
        } else {
            getString(
                R.string.settings_webview_provider_status,
                kindLabel,
                details.providerLabel ?: providerPackage,
                providerPackage
            )
        }

        val chromiumVersion = details.chromiumVersion
        webViewVersionStatus.text = when {
            chromiumVersion == null -> getString(
                R.string.settings_webview_version_unknown,
                details.providerVersionName ?: "-"
            )
            details.isVersionLow -> getString(
                R.string.settings_webview_version_low,
                chromiumVersion,
                WebViewVersionPolicy.MIN_CHROMIUM_MAJOR
            )
            else -> getString(R.string.settings_webview_version_ok, chromiumVersion)
        }
        webViewVersionStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (details.isVersionLow) R.color.netease_red else R.color.text_secondary
            )
        )
    }

    private fun chooseWebViewProvider() {
        when (WebViewSupport.openProviderPicker(this)) {
            WebViewSupport.ProviderPickerResult.OPENED_PICKER ->
                Toast.makeText(this, R.string.settings_webview_restart_hint, Toast.LENGTH_LONG).show()
            WebViewSupport.ProviderPickerResult.OPENED_DEVELOPER_SETTINGS ->
                Toast.makeText(this, R.string.settings_webview_picker_fallback, Toast.LENGTH_LONG).show()
            WebViewSupport.ProviderPickerResult.UNAVAILABLE ->
                Toast.makeText(this, R.string.settings_webview_picker_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun exportCookies() {
        val snapshot = CookieStore.collect()
        if (snapshot.isEmpty()) {
            Toast.makeText(this, R.string.settings_cookie_empty, Toast.LENGTH_SHORT).show()
            return
        }
        pendingCookieExport = CookieStore.exportText(snapshot)
        createCookieDocument.launch(defaultCookieFileName())
    }

    private fun copyCookies() {
        val snapshot = CookieStore.collect()
        if (snapshot.isEmpty()) {
            Toast.makeText(this, R.string.settings_cookie_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(
            ClipData.newPlainText("NE-Webplayer-Browser cookies", CookieStore.exportText(snapshot))
        )
        Toast.makeText(this, R.string.settings_cookie_copied, Toast.LENGTH_SHORT).show()
    }

    private fun confirmClearCookies() {
        AlertDialog.Builder(this)
            .setTitle(R.string.settings_clear_cookie_confirm_title)
            .setMessage(R.string.settings_clear_cookie_confirm_message)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.settings_clear) { _, _ -> clearCookies() }
            .show()
    }

    private fun clearCookies() {
        CookieStore.clearAll { success ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                updateLoginStatus()
                val message = if (success) {
                    R.string.settings_cookie_cleared
                } else {
                    R.string.settings_cookie_clear_failed
                }
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun writeCookieFile(uri: Uri, content: String) {
        try {
            val stream = contentResolver.openOutputStream(uri, "wt")
                ?: throw IOException("Unable to open output stream")
            stream.bufferedWriter(Charsets.UTF_8).use { writer -> writer.write(content) }
            Toast.makeText(this, R.string.settings_cookie_exported, Toast.LENGTH_SHORT).show()
        } catch (_: IOException) {
            Toast.makeText(this, R.string.settings_cookie_export_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun defaultCookieFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        return "ne-webplayer-cookies-$stamp.txt"
    }
}
