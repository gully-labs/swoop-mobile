package xyz.swoopads.sdk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import android.widget.ImageView
import android.widget.LinearLayout
import java.lang.ref.WeakReference

/**
 * One banner unit at a listed size. It takes no space (height 0) until an ad that fits its size exactly has loaded, opens only
 * while it is below the screen (nothing the viewer sees moves), and counts a view after half of it was on screen for the
 * card's minimum time. Its height when open is the banner plus its 48 dp label row.
 *
 *   val banner = SwoopBanner(context).apply { size = AdSize.BANNER_320x50 }
 *   container.addView(banner); banner.load(screen = "feed")
 */
class SwoopBanner @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    /** The one size to show, or null for the biggest listed size that fits the width. */
    var size: AdSize? = null
    /** Web renderer only: "banner", "native" (a native-style card) or "text". The native renderer draws banners. */
    var unit: String = "banner"
    /** Called with "filled", "viewed", "empty" and a reason. */
    var listener: ((state: String, reason: String?) -> Unit)? = null

    private val image = ImageView(context)
    private val choices = SwoopChoicesView(context)
    private var card: AdCard? = null
    private var chosen: AdSize? = null
    private var bitmap: Bitmap? = null
    private var open = false
    private var wantOpen = false
    private var view: Viewability? = null
    private val rect = Rect()
    private val loc = IntArray(2)
    private var web: UnitWebView? = null
    private var webVisible = false
    private var webViewed = false

    init {
        orientation = VERTICAL
        image.scaleType = ImageView.ScaleType.FIT_XY
        image.setOnClickListener { card?.let { Swoop.openExternal(context, it.href) } }
        addView(image)
        addView(choices)
        choices.onHide = { closeNow("hidden") }
        isFocusable = false
    }

    /** Ask for one unit for the screen [screen]. [noAds] = this screen must never carry ads (money, sign-in, forms). */
    @JvmOverloads
    fun load(screen: String, noAds: Boolean = false, extra: Map<String, String> = emptyMap()) {
        if (!Swoop.isReady) return empty("not_initialised")
        Rules.refusal(screen, noAds)?.let { return empty(it) }
        if (!Swoop.cap.mayLoad(System.identityHashCode(this).toString(), System.currentTimeMillis())) return
        val availDp = ((if (width > 0) width else resources.displayMetrics.widthPixels) / Swoop.density).toInt()
        val sizes = Rules.sizesFor(UnitKind.BANNER, availDp, size)
        if (sizes.isEmpty()) return empty("no_fit")
        val slug = Rules.screenSlug(screen)!!
        if (Swoop.options.render == Render.WEB && !Swoop.options.testMode) return loadWeb(slug, availDp)
        if (Swoop.options.testMode) return fill(testCard(), testBitmap(sizes[0]), sizes[0])
        val url = Contract.feedUrl(Swoop.options.baseUrl, Swoop.siteKey, Swoop.options.slot, slug, extra)
        Swoop.io.execute {
            val (code, body) = Swoop.transport.get(url, Swoop.headers())
            if (code != 200 || body == null) return@execute Swoop.ui { empty("status_$code") }
            val r = Contract.parseFeed(String(body), Swoop.options.baseUrl)
            val c = r.card ?: return@execute Swoop.ui { empty(r.reason) }
            if (!Swoop.cap.firstTime(c.id)) return@execute Swoop.ui { empty("seen") }
            val imgUrl = c.imageUrl ?: return@execute Swoop.ui { empty("no_image") }
            val (ic, bytes) = Swoop.transport.get(imgUrl, mapOf("User-Agent" to Swoop.userAgent), 2 * 1024 * 1024)
            if (ic != 200 || bytes == null) return@execute Swoop.ui { empty("image_failed") }
            val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, b)
            val fit = sizes.firstOrNull { Rules.fitsExactly(b.outWidth, b.outHeight, it, Swoop.density) } ?: return@execute Swoop.ui { empty("size_mismatch") }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@execute Swoop.ui { empty("image_failed") }
            Swoop.ui { fill(c, bmp, fit) }
        }
    }

    // ---- phase 1: the hosted unit page in a hardened WebView (UnitWeb.kt), same rules on this side
    private fun loadWeb(slug: String, availDp: Int) {
        if (unit !in setOf("banner", "native", "text")) return empty("format_not_allowed")
        val w = web ?: UnitWebView(context) { onWebMsg(it) }.also { web = it; addView(it, 0) }
        image.visibility = View.GONE; choices.visibility = View.GONE
        webViewed = false; webVisible = false
        w.load(UnitPage.unitUrl(Swoop.options.baseUrl, Swoop.siteKey, unit, availDp, size, slug, Swoop.options.slot), availDp)
    }

    private fun onWebMsg(m: UnitPage.Msg) {
        when (m.type) {
            "swoop:fit" -> if (m.w > 0 && m.h > 0) {
                chosen = AdSize(m.w, m.h)
                wantOpen = !open
                post(ticker)
            }
            "swoop:state" -> when (m.state) {
                "viewed" -> { webViewed = true; listener?.invoke("viewed", null) }
                "empty" -> { if (open) closeNow(m.reason ?: "empty") else { wantOpen = false; chosen = null }; listener?.invoke("empty", m.reason) }
            }
        }
    }

    private fun fill(c: AdCard, bmp: Bitmap, s: AdSize) {
        card = c
        bitmap = bmp
        chosen = s
        image.setImageBitmap(bmp)
        image.contentDescription = listOfNotNull(c.advertiser, c.title, c.cta).joinToString(". ")
        choices.bind(c)
        view = Viewability(c.minVisibleMs)
        wantOpen = true
        tick()
    }

    private fun empty(reason: String?) {
        Swoop.log("banner empty: $reason")
        listener?.invoke("empty", reason)
        if (open) closeNow(reason) // only reached from Hide/Report or a reload; Hide may close in view
    }

    private fun closeNow(reason: String?) {
        open = false
        wantOpen = false
        card = null
        chosen = null
        image.setImageDrawable(null)
        web?.setVisible(false)
        openUnits.removeAll { it.get() == null || it.get() === this }
        requestLayout()
        if (reason == "hidden") listener?.invoke("empty", reason)
    }

    // ---- open only while below the screen; at most one open unit within a screen on phones
    private val ticker = object : Runnable {
        override fun run() {
            tick()
            val webWaiting = web != null && open && !webViewed
            if (isAttachedToWindow && (wantOpen || webWaiting || (open && view?.fired == false))) postDelayed(this, 250)
        }
    }
    private val scroll = ViewTreeObserver.OnScrollChangedListener { tick() }

    private fun tick() {
        val s = chosen ?: return
        val screenH = resources.displayMetrics.heightPixels
        getLocationOnScreen(loc)
        if (wantOpen && !open) {
            val belowScreen = loc[1] >= screenH
            val others = openUnits.mapNotNull { it.get() }.filter { it !== this && it.open }.map { o ->
                val l = IntArray(2); o.getLocationOnScreen(l); intArrayOf(l[1], l[1] + o.height)
            }
            val phone = resources.configuration.smallestScreenWidthDp < 600
            if (isAttachedToWindow && belowScreen && !(phone && FrequencyCap.crowded(loc[1], heightWhenOpen(s), others, screenH))) {
                open = true
                wantOpen = false
                openUnits.add(WeakReference(this))
                requestLayout()
                listener?.invoke("filled", null)
            }
        }
        val w = web
        if (w != null && Swoop.options.render == Render.WEB) {
            if (!open || webViewed) return
            val shown = isShown && getGlobalVisibleRect(rect)
            val f = if (shown) Viewability.fraction(width, height, rect.width(), rect.height()) else 0.0
            val v = f >= 0.5 && hasWindowFocus()
            if (v != webVisible) { webVisible = v; w.setVisible(v) }
            return
        }
        val c = card ?: return
        val v = view ?: return
        if (open && !v.fired) {
            val visible = isShown && getGlobalVisibleRect(rect) && choices.isShown
            val f = if (visible) Viewability.fraction(width, height, rect.width(), rect.height()) else 0.0
            if (v.sample(f, hasWindowFocus(), System.currentTimeMillis())) {
                Swoop.beacon(c.events, Contract.impressionBody(c.id, c.minVisibleMs))
                listener?.invoke("viewed", null)
            }
        }
    }

    private fun heightWhenOpen(s: AdSize) = (((if (isWeb()) s.height else s.height + 48)) * Swoop.density).toInt()
    private fun isWeb() = web != null && Swoop.options.render == Render.WEB

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val s = chosen
        if (!open || s == null) {
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), 0)
            image.visibility = View.GONE; choices.visibility = View.GONE
            web?.let { it.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 1) } // laid out so its page runs, 0 tall to the user
            return
        }
        if (isWeb()) {
            web!!.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, heightWhenOpen(s))
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(heightWhenOpen(s), MeasureSpec.EXACTLY))
            return
        }
        image.visibility = View.VISIBLE; choices.visibility = View.VISIBLE
        image.layoutParams = LayoutParams((s.width * Swoop.density).toInt(), (s.height * Swoop.density).toInt())
        super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(heightWhenOpen(s), MeasureSpec.EXACTLY))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnScrollChangedListener(scroll)
        post(ticker)
    }

    /** Hide/Report of the native renderer. The web renderer's own buttons talk to the unit page. */
    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnScrollChangedListener(scroll)
        removeCallbacks(ticker)
        openUnits.removeAll { it.get() == null || it.get() === this }
        super.onDetachedFromWindow()
    }

    private fun testCard() = AdCard(
        id = "srv_test_" + System.nanoTime(), label = "Sponsored", promoted = false, title = "Test ad", body = "Swoop test mode", cta = "Open",
        imageUrl = null, href = "https://swoopads.xyz/", advertiser = "Swoop", why = "Test mode: this is not a real ad.",
        events = "https://offers.kre8.fun/v1/ads/events", hide = "https://offers.kre8.fun/v1/ads/hide", report = "https://offers.kre8.fun/v1/ads/report",
        minVisibleMs = 1000, house = false,
    )

    private fun testBitmap(s: AdSize): Bitmap {
        val w = (s.width * Swoop.density).toInt(); val h = (s.height * Swoop.density).toInt()
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.drawColor(Color.rgb(0xE8, 0xE8, 0xEC))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0x33, 0x33, 0x3A); textSize = 14 * Swoop.density }
        cv.drawText("Test ad · Swoop · $s", 12 * Swoop.density, h / 2f + 5 * Swoop.density, p)
        return b
    }

    companion object {
        private val openUnits = mutableListOf<WeakReference<SwoopBanner>>()
    }
}
