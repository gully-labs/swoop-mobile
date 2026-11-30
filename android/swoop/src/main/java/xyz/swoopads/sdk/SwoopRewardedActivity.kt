package xyz.swoopads.sdk

import android.app.Activity
import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.VideoView

/**
 * Plays one opt-in rewarded clip full screen: starts muted, Close is shown from the first second, and only time the clip plays on
 * screen with the app in front counts. Closing early = no points, no penalty.
 */
class SwoopRewardedActivity : Activity() {
    private lateinit var video: VideoView
    private var player: MediaPlayer? = null
    private var inViewMs = 0L
    private var lastTick = 0L
    private var serve: String? = null
    private var done = false
    private val ticker = object : Runnable {
        override fun run() {
            val now = SystemClock.elapsedRealtime()
            if (lastTick > 0 && video.isPlaying && hasWindowFocus()) inViewMs += now - lastTick
            lastTick = now
            if (!done) video.postDelayed(this, 200)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getStringExtra("token") ?: return close(null, "No Gully ID sign-in.")
        val offer = intent.getStringExtra("offer") ?: return close(null, "No clip.")
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        video = VideoView(this)
        root.addView(video, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        val dp = resources.displayMetrics.density
        val bar = TextView(this).apply { text = "Sponsored clip"; setTextColor(Color.WHITE); setPadding((16 * dp).toInt(), (16 * dp).toInt(), 0, 0) }
        root.addView(bar, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START))
        val closeBtn = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "Close"; isAllCaps = false; setTextColor(Color.WHITE); minHeight = (48 * dp).toInt()
            setOnClickListener { close(null, "Closed early: no points this time. That is fine.") }
        }
        root.addView(closeBtn, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END))
        val sound = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
            text = "Sound on"; isAllCaps = false; setTextColor(Color.WHITE); minHeight = (48 * dp).toInt()
            setOnClickListener { player?.setVolume(1f, 1f); text = "Sound is on" }
        }
        root.addView(sound, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END))
        setContentView(root)
        Swoop.io.execute {
            val s = SwoopRewarded.start(token, offer) ?: return@execute Swoop.ui { close(null, "This clip is not available right now.") }
            val xml = SwoopRewarded.vast(s.second)
            val media = xml?.let { Vast.mediaUrl(it) } ?: return@execute Swoop.ui { close(null, "This clip is not available right now.") }
            Swoop.ui {
                serve = s.first
                video.setOnPreparedListener { mp -> player = mp; mp.setVolume(0f, 0f); mp.isLooping = false; video.start(); video.post(ticker) }
                video.setOnCompletionListener { finishClip(token) }
                video.setOnErrorListener { _, _, _ -> close(null, "The clip could not play."); true }
                video.setVideoURI(Uri.parse(media))
            }
        }
    }

    private fun finishClip(token: String) {
        val sv = serve ?: return close(null, "No clip.")
        done = true
        val ms = inViewMs
        Swoop.io.execute {
            val (points, message) = SwoopRewarded.complete(token, sv, ms)
            Swoop.ui { close(points, message) }
        }
    }

    private fun close(points: Int?, message: String) {
        if (!isFinishing) {
            done = true
            SwoopRewarded.finish(points, message)
            finish()
        }
    }

    override fun onPause() {
        super.onPause()
        lastTick = 0 // time in the background never counts
        if (::video.isInitialized && video.isPlaying) video.pause()
    }

    override fun onResume() {
        super.onResume()
        if (::video.isInitialized && player != null && !done) video.start()
    }

    @Deprecated("Back = Close (no points)") override fun onBackPressed() = close(null, "Closed early: no points this time. That is fine.")
}
