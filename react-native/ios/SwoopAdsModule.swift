// NativeModules.SwoopAds for React Native iOS. NOT COMPILED here. Needs the SwoopAds Swift package in the app.
import Foundation
import SwoopAds

@objc(SwoopAds)
final class SwoopAdsModule: NSObject {
    @objc static func requiresMainQueueSetup() -> Bool { true }

    @objc func openOffers(_ siteKey: String) {
        DispatchQueue.main.async { SwoopUnity.openOffers(siteKey: siteKey, baseUrl: Contract.defaultBase.absoluteString) }
    }

    @objc func showRewarded(_ token: String, offerId: String, resolve: @escaping RCTPromiseResolveBlock, reject: @escaping RCTPromiseRejectBlock) {
        DispatchQueue.main.async {
            SwoopUnity.showRewarded(token: token, offerId: offerId, seconds: 15) { p, m in resolve(["points": p < 0 ? NSNull() : p, "message": m]) }
        }
    }
}
