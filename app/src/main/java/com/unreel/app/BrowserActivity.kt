package com.unreel.app

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/** Unreel's own Instagram and YouTube: the mobile website with the addictive parts filtered out. */
class BrowserActivity : Activity() {

    private lateinit var app: SocialApp
    private lateinit var root: FrameLayout
    private lateinit var webView: WebView
    private lateinit var timeView: TextView

    /** The filter switches the page was loaded with. */
    private var activeFilters: List<String> = emptyList()
    private var fullscreen: View? = null
    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private var fileCallback: ValueCallback<Array<Uri>>? = null

    private val handler = Handler(Looper.getMainLooper())
    private var counting = false
    private var countedUntil = 0L
    private val tick = object : Runnable {
        override fun run() {
            countTime()
            if (!closeWhenLocked()) handler.postDelayed(this, TICK_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = SocialApp.byId(intent.data?.schemeSpecificPart)?.takeIf { it.webUrl != null } ?: return finish()
        if (closeWhenLocked()) return

        Log.i("Unreel", "opening ${app.id}")
        webView = createWebView()
        root = FrameLayout(this)
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(topBar(), LinearLayout.LayoutParams(MATCH_PARENT, dp(48)))
            addView(webView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        })
        show(root)
        if (savedInstanceState == null || webView.restoreState(savedInstanceState) == null) {
            webView.loadUrl(app.webUrl!!)
        }
    }

    private fun topBar() = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(getColor(R.color.card))
        fun action(label: String, description: Int, onClick: () -> Unit) = text(label, 14f, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, MATCH_PARENT)
            gravity = Gravity.CENTER
            minWidth = dp(48)
            setPadding(dp(12), 0, dp(12), 0)
            contentDescription = getString(description)
            setOnClickListener { onClick() }
        }
        action("✕", R.string.close) { finish() }
        timeView = text("", 14f, muted = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)
            gravity = Gravity.CENTER
        }
        if (app == SocialApp.INSTAGRAM && WebAccounts.supported) {
            action("⇄", R.string.accounts) { pickAccount() }
        }
        action(getString(R.string.filters), R.string.filters) { startActivity(AppActivity.intent(context, app)) }
    }

    @SuppressLint("SetJavaScriptEnabled", "RequiresFeature")
    private fun createWebView(): WebView = WebView(this).apply {
        WebAccounts.apply(this, app)
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            // Without the WebView marks the sites serve the same page as they do to Chrome.
            userAgentString = userAgentString.replace("; wv", "").replace(Regex("Version/\\S+ "), "")
        }
        activeFilters = filters()
        val script = script(activeFilters)
        val atStart = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
        if (atStart) WebViewCompat.addDocumentStartJavaScript(this, script, FILTERED_ORIGINS)
        webViewClient = PageClient(if (atStart) null else script)
        webChromeClient = Chrome()
    }

    private fun filters() = app.webOptions.map { it.pref }.filter { Prefs.get(this, it) }

    private fun script(filters: List<String>): String {
        val source = assets.open("filter.js").bufferedReader().use { it.readText() }
        return "(\n$source)(${filters.joinToString(",", "[", "]") { "'$it'" }});"
    }

    /** [lateScript] is only for old WebViews that can't run a script before the page. */
    private inner class PageClient(private val lateScript: String?) : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            if (!request.isForMainFrame || WebHosts.staysInside(request.url.scheme, request.url.host)) return false
            // Links to other sites open in the browser; "open in the app" links are dropped.
            if (request.url.scheme == "https" || request.url.scheme == "http") {
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                } catch (e: ActivityNotFoundException) {
                    return false
                }
            }
            return true
        }

        override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
            lateScript?.let { view.evaluateJavascript(it, null) }
        }

        override fun onPageFinished(view: WebView, url: String?) {
            lateScript?.let { view.evaluateJavascript(it, null) }
        }
    }

    private inner class Chrome : WebChromeClient() {
        override fun onShowFileChooser(
            view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams,
        ): Boolean {
            fileCallback?.onReceiveValue(null)
            fileCallback = callback
            return try {
                @Suppress("DEPRECATION")
                startActivityForResult(params.createIntent(), PICK_FILE)
                true
            } catch (e: ActivityNotFoundException) {
                fileCallback = null
                false
            }
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            fullscreen = view
            fullscreenCallback = callback
            root.addView(view, MATCH_PARENT, MATCH_PARENT)
            setFullscreen(true)
        }

        override fun onHideCustomView() {
            root.removeView(fullscreen)
            fullscreen = null
            fullscreenCallback = null
            setFullscreen(false)
        }
    }

    private fun setFullscreen(on: Boolean) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            window.insetsController?.apply {
                systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (on) hide(WindowInsets.Type.systemBars()) else show(WindowInsets.Type.systemBars())
            }
        } else if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode != PICK_FILE) return
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data))
        fileCallback = null
    }

    private fun pickAccount() {
        val current = Prefs.account(this, app)
        val count = Prefs.accountCount(this, app)
        val names = (1..count).map { getString(if (it == current) R.string.account_current else R.string.account, it) }
        val all = if (count < WebAccounts.MAX) names + getString(R.string.account_add) else names
        AlertDialog.Builder(this)
            .setTitle(R.string.accounts)
            .setItems(all.toTypedArray()) { _, i ->
                if (i + 1 != current) {
                    Prefs.setAccount(this, app, i + 1)
                    reopen()
                }
            }
            .show()
    }

    /** A page keeps the account and filters it was created with, so changing them takes a new one. */
    private fun reopen() {
        finish()
        startActivity(intent(this, app))
    }

    // --- Time --------------------------------------------------------------------------------

    private fun countTime() {
        val now = SystemClock.uptimeMillis()
        Prefs.addUsage(this, app, now - countedUntil)
        countedUntil = now
        timeView.text = getString(R.string.time_today, duration(Prefs.usedToday(this, app)))
    }

    private fun closeWhenLocked(): Boolean {
        val lock = Locks.forWeb(this, app) ?: return false
        startActivity(BlockActivity.webIntent(this, lock, app))
        finish()
        return true
    }

    override fun onResume() {
        super.onResume()
        if (isFinishing) return
        if (filters() != activeFilters) return reopen()
        webView.onResume()
        counting = true
        countedUntil = SystemClock.uptimeMillis()
        handler.post(tick)
    }

    override fun onPause() {
        super.onPause()
        if (!::webView.isInitialized) return
        if (counting) countTime()
        counting = false
        handler.removeCallbacks(tick)
        webView.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::webView.isInitialized) webView.saveState(outState)
    }

    override fun onDestroy() {
        if (::webView.isInitialized) webView.destroy()
        super.onDestroy()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            fullscreen != null -> fullscreenCallback?.onCustomViewHidden()
            webView.canGoBack() -> webView.goBack()
            else -> finish()
        }
    }

    companion object {
        private const val PICK_FILE = 1
        private const val TICK_MS = 5_000L
        private val FILTERED_ORIGINS = setOf(
            "https://instagram.com", "https://*.instagram.com", "https://youtube.com", "https://*.youtube.com",
        )

        /** The data makes the intents differ, or Android would show an app that is already open instead. */
        fun intent(context: Context, app: SocialApp): Intent =
            Intent(context, BrowserActivity::class.java).setData(Uri.fromParts("unreel", app.id, null))
    }
}
