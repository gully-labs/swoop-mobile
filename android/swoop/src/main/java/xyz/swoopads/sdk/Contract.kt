package xyz.swoopads.sdk

import org.json.JSONObject
import java.net.URLEncoder

/** One sponsored card from GET /v1/ads/feed (docs/mobile-serve.md section 2). Field names are the server's. */
data class AdCard(
    val id: String,
    val label: String,
    val promoted: Boolean,
    val title: String,
    val body: String,
    val cta: String,
    val imageUrl: String?,
    val href: String,
    val advertiser: String?,
    val why: String,
    val events: String,
    val hide: String,
    val report: String,
    val minVisibleMs: Long,
    val house: Boolean,
)

data class FeedResult(val card: AdCard?, val reason: String?)

object Contract {
    const val DEFAULT_BASE = "https://offers.kre8.fun"
    private val SERVE_ID = Regex("^srv_[A-Za-z0-9_-]{6,64}$")

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun feedUrl(base: String, siteKey: String, slot: String, screen: String, extra: Map<String, String> = emptyMap()): String {
        val q = linkedMapOf("placement" to slot, "page" to screen, "offers" to "0", "n" to "1", "spot" to siteKey)
        for (k in listOf("creator", "content", "topic")) extra[k]?.take(128)?.let { q[k] = it }
        return base.trimEnd('/') + "/v1/ads/feed?" + q.entries.joinToString("&") { "${it.key}=${enc(it.value)}" }
    }

    /** https only, and only on the same host as [base] for beacons (a malformed or foreign address is never called). */
    fun safeUrl(u: String?, base: String, sameHost: Boolean): String? {
        if (u.isNullOrBlank()) return null
        return try {
            val url = java.net.URI(u)
            if (url.scheme != "https") return null
            if (sameHost && url.host != java.net.URI(base).host) return null
            u
        } catch (e: Exception) {
            null
        }
    }

    fun parseFeed(json: String, base: String): FeedResult {
        val o = try { JSONObject(json) } catch (e: Exception) { return FeedResult(null, "bad_body") }
        val reason = o.optString("reason").takeIf { it.isNotEmpty() && it != "null" }
        val items = o.optJSONArray("items") ?: return FeedResult(null, reason ?: "no_fill")
        for (i in 0 until items.length()) {
            val c = items.optJSONObject(i) ?: continue
            if (c.optString("kind") != "ad") continue // offers have their own screen
            val id = c.optString("id")
            if (!SERVE_ID.matches(id)) continue
            val b = c.optJSONObject("beacons") ?: continue
            val events = safeUrl(b.optString("events"), base, true) ?: continue
            val hide = safeUrl(b.optString("hide"), base, true) ?: continue
            val report = safeUrl(b.optString("report"), base, true) ?: continue
            val href = safeUrl(c.optString("href"), base, false) ?: continue
            val raw = c.optJSONObject("raw")
            val house = raw?.optBoolean("house", false) ?: false
            return FeedResult(
                AdCard(
                    id = id,
                    label = Rules.label(house),
                    promoted = c.optString("badge") == "Promoted",
                    title = c.optString("title").take(120),
                    body = c.optString("body").take(300),
                    cta = c.optString("cta").take(40),
                    imageUrl = safeUrl(c.optString("imageUrl"), base, false),
                    href = href,
                    advertiser = c.optString("advertiser").takeIf { it.isNotEmpty() && it != "null" }?.take(80),
                    why = c.optString("why").ifEmpty { "It matches this screen." }.take(300),
                    events = events,
                    hide = hide,
                    report = report,
                    minVisibleMs = maxOf(1000L, b.optLong("minVisibleMs", 1000L)),
                    house = house,
                ),
                null,
            )
        }
        return FeedResult(null, reason ?: "no_fill")
    }

    fun impressionBody(serve: String, visibleMs: Long) = JSONObject().put("serve", serve).put("kind", "impression").put("visibleMs", visibleMs).toString()
    fun hideBody(serve: String) = JSONObject().put("serve", serve).toString()
    fun reportBody(serve: String, reason: String, details: String = "") = JSONObject().put("serve", serve).put("reason", reason).put("details", details.take(1000)).toString()
    fun reportPage(serve: String) = "https://swoopads.xyz/report/?serve=" + enc(serve)

    fun userAgent(sdk: String, os: String, appId: String) = "SwoopSDK/$sdk (Android $os; ${appId.filter { it.isLetterOrDigit() || it == '.' || it == '_' }.take(80)})"
}
