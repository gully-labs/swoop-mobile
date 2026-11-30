package xyz.swoopads.sdk

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** HTTP seam, so the core is testable without a network. Every call runs off the main thread. */
interface Transport {
    /** @return status and body (null body on a network error, status -1). */
    fun get(url: String, headers: Map<String, String>, maxBytes: Int = 256 * 1024): Pair<Int, ByteArray?>
    /** @return status and body (body capped at 64 KB, null on error). */
    fun post(url: String, json: String, headers: Map<String, String>): Pair<Int, ByteArray?>
}

internal class UrlConnectionTransport : Transport {
    private fun open(url: String, headers: Map<String, String>): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 4000
        c.readTimeout = 4000
        c.instanceFollowRedirects = false
        c.useCaches = false
        c.setRequestProperty("Cookie", "") // never cookies
        for ((k, v) in headers) c.setRequestProperty(k, v)
        return c
    }

    override fun get(url: String, headers: Map<String, String>, maxBytes: Int): Pair<Int, ByteArray?> = try {
        val c = open(url, headers)
        val code = c.responseCode
        if (code != 200) {
            c.disconnect(); code to null
        } else {
            val out = ByteArrayOutputStream()
            c.inputStream.use { s ->
                val buf = ByteArray(8192)
                while (true) {
                    val n = s.read(buf); if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) return@use
                }
            }
            c.disconnect()
            if (out.size() > maxBytes) code to null else code to out.toByteArray()
        }
    } catch (e: Exception) {
        -1 to null
    }

    override fun post(url: String, json: String, headers: Map<String, String>): Pair<Int, ByteArray?> = try {
        val c = open(url, headers + ("Content-Type" to "application/json"))
        c.requestMethod = "POST"
        c.doOutput = true
        c.outputStream.use { it.write(json.toByteArray()) }
        val code = c.responseCode
        val s = if (code < 400) c.inputStream else c.errorStream
        val body = s?.use { it.readBytes().takeIf { b -> b.size <= 64 * 1024 } }
        c.disconnect()
        code to body
    } catch (e: Exception) {
        -1 to null
    }
}

/** How units are drawn. WEB = the hosted unit page in a hardened WebView (phase 1, default); NATIVE = drawn by the SDK. Same API. */
enum class Render { WEB, NATIVE }

class SwoopOptions(
    /** Phase 1 default: the hosted unit page. Switch to NATIVE when it ships; apps change nothing else. */
    val render: Render = Render.WEB,
    /** Offers host. Change only in test builds. */
    val baseUrl: String = Contract.DEFAULT_BASE,
    /** No network: built-in test units, beacons logged only. */
    val testMode: Boolean = false,
    /** Slot the units ask for (an on-site slot of the Spot). */
    val slot: String = "home_feed",
    val logging: Boolean = false,
)

/**
 * Entry point. `Swoop.init(context, "pk_…")` once (Application.onCreate). No ad id, no storage, no extra permissions.
 */
object Swoop {
    const val VERSION = BuildConfig.SDK_VERSION
    internal var siteKey: String = ""
        private set
    internal var options = SwoopOptions()
        private set
    internal var transport: Transport = UrlConnectionTransport()
    internal val cap = FrequencyCap()
    internal val io = Executors.newSingleThreadExecutor { r -> Thread(r, "swoop-io").apply { isDaemon = true } }
    internal val main = Handler(Looper.getMainLooper())
    /** Runs on the main thread (returns Unit, so worker lambdas can `return@execute ui { … }`). */
    internal fun ui(f: () -> Unit) { main.post(f) }
    internal var userAgent = "SwoopSDK/$VERSION (Android)"
        private set
    internal var density = 1f
        private set

    val isReady get() = siteKey.isNotEmpty()

    @JvmStatic
    @JvmOverloads
    fun init(context: Context, siteKey: String, options: SwoopOptions = SwoopOptions()) {
        require(!Rules.looksSecret(siteKey)) { "Swoop: that is a secret key (sk_…). Apps ship only the public site key (pk_…)." }
        require(Rules.isSiteKey(siteKey) || options.testMode) { "Swoop: the site key must look like pk_… (app.swoopads.xyz > Install > App)." }
        require(Rules.isSlot(options.slot)) { "Swoop: bad slot name" }
        require(options.baseUrl.startsWith("https://") || options.testMode) { "Swoop: https only" }
        this.siteKey = siteKey
        this.options = options
        this.density = context.resources.displayMetrics.density
        userAgent = Contract.userAgent(VERSION, Build.VERSION.RELEASE ?: "?", context.packageName)
        log("ready, test mode ${options.testMode}")
    }

    internal fun headers() = mapOf("User-Agent" to userAgent, "Accept" to "application/json")

    internal fun log(m: String) {
        if (options.logging || options.testMode) Log.d("Swoop", m)
    }

    /** Fire-and-forget beacon. A failure is dropped, never stored. */
    internal fun beacon(url: String, body: String) {
        if (options.testMode) return log("test beacon $url $body")
        io.execute { transport.post(url, body, headers()) }
    }

    /** Opens an address in the system browser (clicks, the public report page). Never inside the app. */
    internal fun openExternal(context: Context, url: String) {
        if (options.testMode) return log("test open $url")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            log("no browser for $url")
        }
    }

    /** Opens the offers screen. Call it only from the viewer's own tap on a button that says what it opens. */
    @JvmStatic
    fun openOffers(context: Context) {
        check(isReady) { "Swoop.init first" }
        context.startActivity(Intent(context, SwoopOffersActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    internal fun offersUrl() = options.baseUrl.trimEnd('/') + "/widget/frame?placement=" + java.net.URLEncoder.encode(siteKey, "UTF-8") + "&platform=android"
}
