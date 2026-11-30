package xyz.swoopads.sample

import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import xyz.swoopads.sdk.AdSize
import xyz.swoopads.sdk.Swoop
import xyz.swoopads.sdk.SwoopBanner
import xyz.swoopads.sdk.SwoopChoicesView
import xyz.swoopads.sdk.SwoopNative
import xyz.swoopads.sdk.SwoopOptions

/**
 * Sample: test mode by default (no network). Put your app Spot key in SITE_KEY and set TEST = false to see real units.
 * The banner sits below the first screen on purpose: units open only while off screen, so nothing you see ever moves.
 */
class MainActivity : Activity() {
    private val SITE_KEY = "pk_sample_test"
    private val TEST = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Swoop.init(this, SITE_KEY, SwoopOptions(testMode = TEST, logging = true))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 32) }
        val status = TextView(this).apply { text = "Swoop ${Swoop.VERSION} sample. Test mode: $TEST. Scroll down for the banner." }
        col.addView(status)
        col.addView(Button(this).apply { text = "Earn rewards (offers screen)"; setOnClickListener { Swoop.openOffers(this@MainActivity) } })
        col.addView(TextView(this).apply { text = "Screen content.\n".repeat(60) })
        val banner = SwoopBanner(this).apply {
            size = AdSize.BANNER_320x50
            listener = { state, reason -> status.text = "Banner: $state ${reason ?: ""}" }
        }
        col.addView(banner)
        val nativeBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(nativeBox)
        col.addView(TextView(this).apply { text = "More content.\n".repeat(30) })
        setContentView(ScrollView(this).apply { addView(col) })
        banner.load(screen = "feed")
        SwoopNative.load(screen = "feed") { ad ->
            if (ad == null) return@load
            val title = TextView(this).apply { text = "${ad.title}: ${ad.body}" }
            val choices = SwoopChoicesView(this)
            nativeBox.addView(title); nativeBox.addView(choices)
            ad.bind(nativeBox, choices) { nativeBox.removeAllViews() }
        }
    }
}
