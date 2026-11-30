package xyz.swoopads.rn

import com.facebook.react.ReactPackage
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.facebook.react.uimanager.ViewManager
import xyz.swoopads.sdk.Contract
import xyz.swoopads.sdk.SwoopBridge

/** NativeModules.SwoopAds: offers screen and rewarded video through the native SDK. NOT BUILT here. */
class SwoopAdsModule(private val ctx: ReactApplicationContext) : ReactContextBaseJavaModule(ctx) {
    override fun getName() = "SwoopAds"

    @ReactMethod
    fun openOffers(siteKey: String) {
        val a = ctx.currentActivity ?: return
        SwoopBridge.openOffers(a, siteKey, Contract.DEFAULT_BASE)
    }

    @ReactMethod
    fun showRewarded(token: String, offerId: String, p: Promise) {
        val a = ctx.currentActivity ?: return p.resolve(result(null, "No screen to show the clip on."))
        SwoopBridge.showRewarded(a, token, offerId, 15, SwoopBridge.Callback { points, message -> p.resolve(result(if (points < 0) null else points, message)) })
    }

    private fun result(points: Int?, message: String) = Arguments.createMap().apply {
        if (points == null) putNull("points") else putInt("points", points)
        putString("message", message)
    }
}

class SwoopAdsPackage : ReactPackage {
    override fun createNativeModules(c: ReactApplicationContext) = listOf(SwoopAdsModule(c))
    override fun createViewManagers(c: ReactApplicationContext): List<ViewManager<*, *>> = emptyList()
}
