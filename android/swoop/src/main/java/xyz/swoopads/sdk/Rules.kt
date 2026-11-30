package xyz.swoopads.sdk

/**
 * The ad rules (docs/mobile-serve.md section 3 and 6): listed sizes only, exact fit or nothing, never on money or sign-in screens.
 * Pure Kotlin, unit-tested on the JVM.
 */
object Rules {
    /** Listed sizes in dp, biggest width first (the same list as the web tag). */
    val BANNER_SIZES: List<AdSize> = listOf(
        AdSize(1200, 400), AdSize(970, 250), AdSize(728, 90), AdSize(600, 200),
        AdSize(468, 60), AdSize(320, 100), AdSize(320, 50), AdSize(300, 250),
    )
    val NATIVE_SIZES: List<AdSize> = listOf(AdSize(480, 160), AdSize(320, 140))

    private fun words(w: String) = Regex("(^|[/#_.-])($w)($|[/?_.-])", RegexOption.IGNORE_CASE)
    val MONEY = words("checkout|cart|pay|payment|payments|buy|sell|swap|trade|claim|claims|mint|bridge|withdraw|deposit|send|wallet|launch|lock|stake|confirm|approve")
    val SIGN_IN = words("login|log-in|signin|sign-in|signup|sign-up|register|auth|oauth|password|reset|2fa|mfa|verify|connect|consent|recover|settings|onboard|welcome")
    private val SCREEN = Regex("^[a-z0-9][a-z0-9_-]{0,31}$")
    private val SLOT = Regex("^[a-z0-9_]{2,32}$")
    private val SITE_KEY = Regex("^pk_[A-Za-z0-9_-]{6,80}$")
    private val SECRET = Regex("sk_[A-Za-z0-9_-]{10,}")

    fun isSiteKey(s: String) = SITE_KEY.matches(s)
    fun looksSecret(s: String) = SECRET.containsMatchIn(s)
    fun isSlot(s: String) = SLOT.matches(s)

    /** The screen name as the server wants it, or null when it is not usable (then no unit). */
    fun screenSlug(screen: String): String? = screen.trim().lowercase().takeIf { SCREEN.matches(it) }

    /** Why this screen may not carry an ad, or null when it may. */
    fun refusal(screen: String, noAds: Boolean): String? {
        if (noAds) return "no_ads_screen"
        val s = screenSlug(screen) ?: return "bad_screen"
        if (MONEY.containsMatchIn("/$s")) return "money_page"
        if (SIGN_IN.containsMatchIn("/$s")) return "sign_in_page"
        return null
    }

    /** Sizes this kind may take in [availDp] (and only [want] if set), biggest first. */
    fun sizesFor(kind: UnitKind, availDp: Int, want: AdSize? = null): List<AdSize> =
        (if (kind == UnitKind.BANNER) BANNER_SIZES else NATIVE_SIZES)
            .filter { want == null || it == want }
            .filter { it.width <= availDp }

    /** The image fits [size] exactly: same shape (within 1 %) and at least [density] pixels per dp. */
    fun fitsExactly(imgW: Int, imgH: Int, size: AdSize, density: Float = 1f): Boolean {
        if (imgW <= 0 || imgH <= 0) return false
        val want = size.width.toDouble() / size.height
        val got = imgW.toDouble() / imgH
        return imgW >= size.width * density - 0.5 && kotlin.math.abs(got - want) <= 0.01 * want
    }

    /** Label shown on every unit. */
    fun label(house: Boolean) = if (house) "From Gully Labs" else "Sponsored"

    val REPORT_REASONS = listOf(
        "misleading" to "Misleading", "scam" to "Looks like a scam", "offensive" to "Offensive", "sexual" to "Sexual",
        "illegal" to "Illegal", "wrong_label" to "Wrong label", "too_loud" to "Too loud", "other" to "Something else",
    )
}

enum class UnitKind { BANNER, NATIVE }

data class AdSize(val width: Int, val height: Int) {
    override fun toString() = "${width}x$height"
    companion object {
        val BANNER_320x50 = AdSize(320, 50)
        val BANNER_320x100 = AdSize(320, 100)
        val MEDIUM_300x250 = AdSize(300, 250)
        val LEADERBOARD_728x90 = AdSize(728, 90)
        fun parse(s: String?): AdSize? {
            val m = Regex("^(\\d{2,4})x(\\d{2,4})$").find(s ?: "") ?: return null
            return AdSize(m.groupValues[1].toInt(), m.groupValues[2].toInt())
        }
    }
}
