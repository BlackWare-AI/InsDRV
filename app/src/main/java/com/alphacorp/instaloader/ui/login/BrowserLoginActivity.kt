package com.alphacorp.instaloader.ui.login

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.alphacorp.instaloader.R
import com.alphacorp.instaloader.util.AppLanguage

/** Instagram login in a standalone WebView. */
class BrowserLoginActivity : ComponentActivity() {

    private lateinit var webView: WebView

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_browser_login)

        webView = findViewById(R.id.browser_login_webview)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.textZoom = 120
        webView.webViewClient = WebViewClient()

        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        findViewById<Button>(R.id.browser_login_use_account).setOnClickListener {
            returnCookies(cookieManager)
        }

        webView.loadUrl(INSTAGRAM_URL)
    }

    private fun returnCookies(cookieManager: CookieManager) {
        cookieManager.flush()
        val cookies = readInstagramCookies(cookieManager)
        val parsed = cookies.split(';')
            .mapNotNull { segment ->
                val separator = segment.indexOf('=')
                if (separator <= 0) null
                else segment.substring(0, separator).trim() to segment.substring(separator + 1).trim()
            }
            .toMap()

        if (parsed["sessionid"].isNullOrBlank() || parsed["csrftoken"].isNullOrBlank()) {
            Toast.makeText(this, R.string.login_cookie_missing, Toast.LENGTH_LONG).show()
            return
        }

        setResult(
            Activity.RESULT_OK,
            Intent()
                .putExtra(EXTRA_COOKIE_HEADER, cookies)
                .putExtra(EXTRA_USER_AGENT, webView.settings.userAgentString),
        )
        finish()
    }

    private fun readInstagramCookies(cookieManager: CookieManager): String {
        val cookies = linkedMapOf<String, String>()
        COOKIE_URLS.forEach { url ->
            cookieManager.getCookie(url)
                .orEmpty()
                .split(';')
                .forEach { segment ->
                    val separator = segment.indexOf('=')
                    if (separator > 0) {
                        val name = segment.substring(0, separator).trim()
                        val value = segment.substring(separator + 1).trim()
                        if (name.isNotEmpty()) cookies[name] = value
                    }
                }
        }
        return cookies.entries.joinToString("; ") { (name, value) -> "$name=$value" }
    }

    companion object {
        const val EXTRA_COOKIE_HEADER = "browser_login.cookie_header"
        const val EXTRA_USER_AGENT = "browser_login.user_agent"
        private const val INSTAGRAM_URL = "https://www.instagram.com/"
        private val COOKIE_URLS = listOf(
            "https://www.instagram.com/",
            "https://instagram.com/",
            "https://i.instagram.com/",
        )
    }
}
