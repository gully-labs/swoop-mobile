package xyz.swoopads.sdk

import android.content.Context
import android.graphics.Rect
import android.view.View

/**
 * A native ad: the data, drawn in your own layout. Put a [SwoopChoicesView] inside the ad's view and call [bind];
 * the view is counted only while that label row is attached and shown.
 *
 *   SwoopNative.load(screen = "feed") { ad -> if (ad != null) { title.text = ad.title; ad.bind(adRoot, choices) } }
 */
class SwoopNativeAd internal constructor(val card: AdCard) {
    val label get() = if (card.promoted) "${card.label} · Promoted" else card.label
    val title get() = card.title
    val body get() = card.body
    val cta get() = card.cta
    val advertiser get() = card.advertiser
    val imageUrl get() = card.imageUrl
    val why get() = card.why

    private var root: View? = null
    private val view = Viewability(card.minVisibleMs)
    private val rect = Rect()

    /** Taps on [root] open the ad (the server counts the click). [onHidden] runs after Hide or Report: remove the ad then. */
    fun bind(root: View, choices: SwoopChoicesView, onHidden: () -> Unit = {}) {
        this.root = root
        choices.bind(card)
        choices.onHide = { this.root = null; onHidden() }
        root.setOnClickListener { click(it.context) }
        val tick = object : Runnable {
            override fun run() {
                val r = this@SwoopNativeAd.root ?: return
                if (!r.isAttachedToWindow || view.fired) return
                val shown = r.isShown && choices.isShown && choices.isAttachedToWindow && r.getGlobalVisibleRect(rect)
                val f = if (shown) Viewability.fraction(r.width, r.height, rect.width(), rect.height()) else 0.0
                if (view.sample(f, r.hasWindowFocus(), System.currentTimeMillis())) Swoop.beacon(card.events, Contract.impressionBody(card.id, card.minVisibleMs))
                else r.postDelayed(this, 250)
            }
        }
        root.post(tick)
    }

    fun click(context: Context) = Swoop.openExternal(context, card.href)
}

object SwoopNative {
    /** Calls back on the main thread with an ad, or null (no fill, refused screen, error). */
    @JvmStatic
    @JvmOverloads
    fun load(screen: String, noAds: Boolean = false, extra: Map<String, String> = emptyMap(), done: (SwoopNativeAd?) -> Unit) {
        if (!Swoop.isReady || Rules.refusal(screen, noAds) != null) return Swoop.ui { done(null) }
        if (Swoop.options.testMode) {
            return Swoop.ui {
                done(SwoopNativeAd(AdCard("srv_test_" + System.nanoTime(), "Sponsored", false, "Test ad", "Swoop test mode: this is not a real ad.", "Open", null,
                    "https://swoopads.xyz/", "Swoop", "Test mode.", "https://offers.kre8.fun/v1/ads/events", "https://offers.kre8.fun/v1/ads/hide",
                    "https://offers.kre8.fun/v1/ads/report", 1000, false)))
            }
        }
        val url = Contract.feedUrl(Swoop.options.baseUrl, Swoop.siteKey, Swoop.options.slot, Rules.screenSlug(screen)!!, extra)
        Swoop.io.execute {
            val (code, body) = Swoop.transport.get(url, Swoop.headers())
            val c = if (code == 200 && body != null) Contract.parseFeed(String(body), Swoop.options.baseUrl).card else null
            val ok = c != null && Swoop.cap.firstTime(c.id)
            Swoop.ui { done(if (ok) SwoopNativeAd(c!!) else null) }
        }
    }
}
