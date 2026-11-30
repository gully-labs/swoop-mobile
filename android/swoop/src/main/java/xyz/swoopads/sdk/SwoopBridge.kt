package xyz.swoopads.sdk

import android.app.Activity

/**
 * Plain static calls for engines and cross-platform wrappers (Unity's AndroidJavaClass, React Native modules) that cannot pass
 * Kotlin lambdas. Results go back through UnitySendMessage (found by reflection, so this AAR has no Unity dependency) or a
 * [Callback].
 */
object SwoopBridge {
    fun interface Callback { fun done(points: Int, message: String) }

    @JvmStatic
    fun openOffers(activity: Activity, siteKey: String, baseUrl: String) {
        if (!Swoop.isReady) Swoop.init(activity, siteKey, SwoopOptions(baseUrl = baseUrl))
        Swoop.openOffers(activity)
    }

    @JvmStatic
    fun showRewarded(activity: Activity, token: String, offerId: String, seconds: Int, callback: Callback) {
        activity.runOnUiThread {
            SwoopRewarded.show(activity, token, RewardedOffer(offerId, "", seconds, 0)) { points, message -> callback.done(points ?: -1, message) }
        }
    }

    /** Unity: answers "points|message" to [receiver].[method] (points -1 = none). */
    @JvmStatic
    fun showRewarded(activity: Activity, token: String, offerId: String, seconds: Int, receiver: String, method: String) =
        showRewarded(activity, token, offerId, seconds, Callback { p, m -> unitySend(receiver, method, "$p|$m") })

    private fun unitySend(obj: String, method: String, msg: String) {
        try {
            Class.forName("com.unity3d.player.UnityPlayer").getMethod("UnitySendMessage", String::class.java, String::class.java, String::class.java).invoke(null, obj, method, msg)
        } catch (e: Exception) {
            Swoop.log("UnitySendMessage not available: $msg")
        }
    }
}
