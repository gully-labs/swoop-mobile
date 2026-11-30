package xyz.swoopads.sdk

/**
 * Impression rule: at least half of the unit's area on screen for [minMs] without a break, app in the foreground.
 * Feed it samples; it answers true exactly once. Pure, so it is tested on the JVM with a fake clock.
 */
class Viewability(private val minMs: Long, private val threshold: Double = 0.5) {
    private var since: Long = -1
    var fired = false
        private set

    /** @return true when this sample completes the impression (once). */
    fun sample(visibleFraction: Double, foreground: Boolean, nowMs: Long): Boolean {
        if (fired) return false
        val on = foreground && visibleFraction >= threshold
        if (!on) {
            since = -1
            return false
        }
        if (since < 0) since = nowMs
        if (nowMs - since >= minMs) {
            fired = true
            return true
        }
        return false
    }

    companion object {
        /** Visible share of a w x h box whose on-screen clipped part is visW x visH. */
        fun fraction(w: Int, h: Int, visW: Int, visH: Int): Double {
            if (w <= 0 || h <= 0 || visW <= 0 || visH <= 0) return 0.0
            return (visW.toDouble() * visH) / (w.toDouble() * h)
        }
    }
}

/** Frequency rules (docs/mobile-serve.md section 6). One instance per app process. */
class FrequencyCap(private val minReloadMs: Long = 60_000) {
    private val lastLoad = HashMap<String, Long>()
    private val seen = HashSet<String>()

    /** May the view [key] ask again now? Records the ask when it may. */
    fun mayLoad(key: String, nowMs: Long): Boolean {
        synchronized(this) {
            val t = lastLoad[key]
            if (t != null && nowMs - t < minReloadMs) return false
            lastLoad[key] = nowMs
            return true
        }
    }

    /** A serve id is shown once per app run. */
    fun firstTime(serve: String): Boolean = synchronized(this) { seen.add(serve) }

    companion object {
        /** Phones: another open unit closer than one screen height (rects are top..bottom in screen px). */
        fun crowded(top: Int, height: Int, others: List<IntArray>, screenH: Int): Boolean {
            for (o in others) {
                val gap = if (top >= o[1]) top - o[1] else o[0] - (top + height)
                if (gap < screenH) return true
            }
            return false
        }
    }
}
