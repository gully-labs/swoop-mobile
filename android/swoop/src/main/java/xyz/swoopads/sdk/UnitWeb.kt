package xyz.swoopads.sdk

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Build
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONObject
import java.net.URLEncoder

/**
 * Phase 1 renderer: the hosted unit page (`{base}/widget/unit`, the same page the web tag uses) inside a hardened WebView.
 * The unit page draws the card, its label, Why / Hide / Report, picks the exact size and posts the views; this side keeps the
 * native rules: no-ads screens are refused before anything loads, the view stays at height 0 until the page says it fits, it
 * opens only while below the screen, and the page is told the unit is in view only while half of it is on screen with the app
 * in front (the page counts a view only after that, for the card's minimum time).
 *
 * Wrapper: a tiny local page (base https://swoopads.xyz/, always allowed to frame units) holds the unit page in an iframe,
 * forwards its swoop:* messages to the app and passes swoop:visible back, exactly like the web tag does.
 */
object UnitPage {
    const val WRAPPER_BASE = "https://swoopads.xyz/"

    fun unitUrl(base: String, siteKey: String, unit: String, availDp: Int, size: AdSize?, screen: String, slot: String, theme: String = "auto"): String {
        fun e(s: String) = URLEncoder.encode(s, "UTF-8")
        val q = StringBuilder("id=app&aw=$availDp&unit=${e(unit)}&theme=${e(theme)}&slot=${e(slot)}&page=${e(screen)}&spot=${e(siteKey)}")
        if (size != null) q.append("&size=$size")
        return base.trimEnd('/') + "/widget/unit?" + q + "#loc=" + e("/$screen")
    }

    /**
     * The wrapper's own policy: it may frame the unit page's origin and run its one inline script, nothing else. No remote
     * script is ever loaded into the wrapper, so there is nothing to pin with a hash; an origin that is not plain https frames nothing.
     */
    fun csp(origin: String): String {
        val o = if (Regex("^https://[A-Za-z0-9.-]+(:[0-9]{1,5})?$").matches(origin)) origin else "'none'"
        return "default-src 'none'; frame-src $o; script-src 'unsafe-inline'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'"
    }

    /** The local wrapper page. Only the unit page's origin is listened to; only swoop:* messages pass. */
    fun wrapper(unitUrl: String, origin: String, widthDp: Int): String = """<!doctype html><html><head><meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="${csp(origin)}">
<meta name="viewport" content="width=device-width,initial-scale=1"><style>html,body{margin:0;padding:0;background:transparent;overflow:hidden}
iframe{border:0;display:block;width:${widthDp}px;height:0}</style></head><body>
<iframe id="u" title="Sponsored" referrerpolicy="no-referrer" sandbox="allow-scripts allow-same-origin allow-popups allow-popups-to-escape-sandbox" src="${unitUrl.replace("\"", "%22")}"></iframe>
<script>(function(){var O=${JSONObject.quote(origin)},f=document.getElementById('u');
function send(m){try{SwoopNative.post(JSON.stringify(m))}catch(e){}}
window.addEventListener('message',function(e){var m=e.data;if(e.origin!==O||e.source!==f.contentWindow||!m||typeof m.type!=='string'||m.type.indexOf('swoop:')!==0)return;
if(m.type==='swoop:fit'){f.style.height=Math.max(0,Math.min(Number(m.h)||0,600))+'px'}
send({type:m.type,w:Number(m.w)||0,h:Number(m.h)||0,state:m.state?String(m.state).slice(0,12):null,reason:m.reason?String(m.reason).slice(0,40):null})});
window.swoopVisible=function(v){try{f.contentWindow.postMessage({type:'swoop:visible',v:v===true},O)}catch(e){}};})();</script></body></html>"""

    /** A message from the wrapper, parsed and bounded. */
    data class Msg(val type: String, val w: Int, val h: Int, val state: String?, val reason: String?)

    fun parse(json: String): Msg? = try {
        val o = JSONObject(json)
        val t = o.optString("type")
        if (!t.startsWith("swoop:")) null
        else Msg(t, o.optInt("w").coerceIn(0, 1200), o.optInt("h").coerceIn(0, 600), o.optString("state").takeIf { it.isNotEmpty() && it != "null" }, o.optString("reason").takeIf { it.isNotEmpty() && it != "null" })
    } catch (e: Exception) {
        null
    }
}

/** The hardened WebView that hosts the wrapper. No file/content access, no storage, no third-party cookies, links go out. */
@SuppressLint("SetJavaScriptEnabled", "ViewConstructor")
internal class UnitWebView(context: Context, private val onMsg: (UnitPage.Msg) -> Unit) : WebView(context) {
    init {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = false
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            setGeolocationEnabled(false)
            mediaPlaybackRequiresUserGesture = true
            if (Build.VERSION.SDK_INT >= 26) safeBrowsingEnabled = true
        }
        android.webkit.CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        setBackgroundColor(0)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        addJavascriptInterface(object {
            @JavascriptInterface
            fun post(json: String) {
                val m = UnitPage.parse(json) ?: return
                Swoop.ui { onMsg(m) }
            }
        }, "SwoopNative")
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                // the ad's click (counted by the server) and the report page open in the browser, never in this view
                val u: Uri = request.url
                if (u.scheme == "https") Swoop.openExternal(context, u.toString())
                return true
            }
        }
    }

    fun load(unitUrl: String, widthDp: Int) {
        val origin = Uri.parse(unitUrl).let { "${it.scheme}://${it.host}" }
        loadDataWithBaseURL(UnitPage.WRAPPER_BASE, UnitPage.wrapper(unitUrl, origin, widthDp), "text/html", "utf-8", null)
    }

    fun setVisible(v: Boolean) = evaluateJavascript("window.swoopVisible&&window.swoopVisible($v)", null)
}
