package xyz.swoopads.sdk

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * The offers screen: the Offers frame in a hardened WebView, opened only by the viewer's tap. No JavaScript bridge, no file or
 * content access, no mixed content, no third-party cookies, Safe Browsing on, navigation kept to the Offers host (any other link
 * opens in the browser). One tap closes it.
 */
class SwoopOffersActivity : Activity() {
    private var web: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val host = Uri.parse(Swoop.options.baseUrl).host
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE) }
        val close = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "Close"; isAllCaps = false; minHeight = (48 * resources.displayMetrics.density).toInt()
            setOnClickListener { finish() }
        }
        root.addView(close, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.END })
        val w = WebView(this)
        w.settings.apply {
            javaScriptEnabled = true // the offers screen needs it
            domStorageEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            @Suppress("DEPRECATION") allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION") allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            setGeolocationEnabled(false)
            if (Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
            userAgentString = "$userAgentString ${Swoop.userAgent}"
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, false)
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                if (u.scheme == "https" && u.host == host) return false
                if (u.scheme == "https" || u.scheme == "http") Swoop.openExternal(this@SwoopOffersActivity, u.toString())
                return true // any other scheme (intent:, file:, javascript:) is refused
            }
        }
        root.addView(w, LinearLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        web = w
        w.loadUrl(Swoop.offersUrl())
    }

    @Deprecated("Back closes the offers screen") override fun onBackPressed() {
        val w = web
        if (w != null && w.canGoBack()) w.goBack() else super.onBackPressed()
    }

    override fun onDestroy() {
        web?.apply { clearHistory(); destroy() }
        web = null
        super.onDestroy()
    }
}
