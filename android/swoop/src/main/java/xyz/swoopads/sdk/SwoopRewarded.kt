package xyz.swoopads.sdk

import android.app.Activity
import android.content.Intent
import org.json.JSONObject

/** One opt-in rewarded clip ("Watch a 15 s clip for 20 points"). Points go to the viewer's Gully ID, never tokens or money. */
data class RewardedOffer(val id: String, val sponsor: String, val seconds: Int, val points: Int)

object Vast {
    private val MEDIA = Regex("<MediaFile\\b([^>]*)>\\s*(?:<!\\[CDATA\\[)?\\s*(https://[^<\\]\\s]+)\\s*(?:]]>)?\\s*</MediaFile>", RegexOption.IGNORE_CASE)

    /** The first https MediaFile, mp4 preferred. Null for an empty VAST. */
    fun mediaUrl(xml: String): String? {
        val all = MEDIA.findAll(xml).map { it.groupValues[1] to it.groupValues[2] }.toList()
        return (all.firstOrNull { it.first.contains("video/mp4", true) } ?: all.firstOrNull())?.second
    }
}

object RewardedContract {
    private val OFFER_ID = Regex("^rwo_[a-f0-9]{12}$")
    private val SERVE_ID = Regex("^rws_[\\w-]{8,24}$")

    fun parseOffers(json: String): List<RewardedOffer> = try {
        val a = JSONObject(json).optJSONArray("offers")
        (0 until (a?.length() ?: 0)).mapNotNull { i ->
            val o = a!!.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id")
            if (!OFFER_ID.matches(id)) null
            else RewardedOffer(id, o.optJSONObject("sponsor")?.optString("name")?.take(60) ?: "", o.optInt("seconds"), o.optInt("points"))
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun parseStart(json: String, base: String): Pair<String, String>? = try {
        val o = JSONObject(json)
        val serve = o.optString("serve")
        val vast = Contract.safeUrl(o.optString("vastUrl"), base, true)
        if (SERVE_ID.matches(serve) && vast != null) serve to vast else null
    } catch (e: Exception) {
        null
    }

    fun completeBody(inViewMs: Long) = JSONObject().put("inViewMs", inViewMs).toString()
}

/**
 * Rewarded video. Only for apps that sign their users in with Gully ID: pass the viewer's Gully ID token.
 *
 *   SwoopRewarded.offers(token) { list -> show a "Watch 15 s for 20 points" row per offer }
 *   // on the viewer's tap:
 *   SwoopRewarded.show(activity, token, offer) { points, message -> … }   // points null = no points (message says why)
 */
object SwoopRewarded {
    private fun auth(token: String) = Swoop.headers() + ("Authorization" to "Bearer $token")

    @JvmStatic
    fun offers(gullyIdToken: String, done: (List<RewardedOffer>) -> Unit) {
        if (!Swoop.isReady || Swoop.options.testMode) return Swoop.ui { done(emptyList()) }
        Swoop.io.execute {
            val (code, body) = Swoop.transport.get(Swoop.options.baseUrl.trimEnd('/') + "/v1/rewarded/offers?surface=apps", auth(gullyIdToken))
            val list = if (code == 200 && body != null) RewardedContract.parseOffers(String(body)) else emptyList()
            Swoop.ui { done(list) }
        }
    }

    internal var pending: ((Int?, String) -> Unit)? = null

    /** Starts the clip after the viewer tapped [offer]. Never call it without that tap. */
    @JvmStatic
    fun show(activity: Activity, gullyIdToken: String, offer: RewardedOffer, done: (points: Int?, message: String) -> Unit) {
        pending = done
        activity.startActivity(
            Intent(activity, SwoopRewardedActivity::class.java)
                .putExtra("offer", offer.id).putExtra("seconds", offer.seconds).putExtra("token", gullyIdToken),
        )
    }

    internal fun finish(points: Int?, message: String) {
        val p = pending
        pending = null
        Swoop.ui { p?.invoke(points, message) }
    }

    internal fun start(token: String, offerId: String): Pair<String, String>? {
        val (code, body) = Swoop.transport.post(Swoop.options.baseUrl.trimEnd('/') + "/v1/rewarded/$offerId/start", "{}", auth(token))
        return if (code == 200 && body != null) RewardedContract.parseStart(String(body), Swoop.options.baseUrl) else null
    }

    internal fun vast(url: String): String? {
        val (code, body) = Swoop.transport.get(url, Swoop.headers() + ("Accept" to "application/xml"))
        return if (code == 200 && body != null) String(body) else null
    }

    /** @return points, or null and the server's plain message. */
    internal fun complete(token: String, serve: String, inViewMs: Long): Pair<Int?, String> {
        val (code, body) = Swoop.transport.post(Swoop.options.baseUrl.trimEnd('/') + "/v1/rewarded/serve/$serve/complete", RewardedContract.completeBody(inViewMs), auth(token))
        val o = try { JSONObject(String(body ?: ByteArray(0))) } catch (e: Exception) { JSONObject() }
        return if (code == 200 && o.has("points")) o.optInt("points") to "You earned ${o.optInt("points")} points."
        else null to (o.optString("error").ifEmpty { o.optString("message") }.ifEmpty { "No points this time." }).take(200)
    }
}
