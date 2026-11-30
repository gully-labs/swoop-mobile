// @objc entry points for engines (Unity's Plugins/iOS/SwoopUnityBridge.mm) and React Native modules. NOT COMPILED here.
#if canImport(UIKit) && !os(watchOS)
import UIKit

@objc public final class SwoopUnity: NSObject {
    private static var top: UIViewController? {
        var vc = UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first?.rootViewController
        while let p = vc?.presentedViewController { vc = p }
        return vc
    }

    @objc public static func openOffers(siteKey: String, baseUrl: String) {
        if !Swoop.isReady, let u = URL(string: baseUrl) { try? Swoop.start(siteKey: siteKey, options: SwoopOptions(baseURL: u)) }
        guard let vc = top else { return }
        SwoopOffersViewController.present(from: vc)
    }

    @objc public static func showRewarded(token: String, offerId: String, seconds: Int, done: @escaping (Int, String) -> Void) {
        guard let vc = top else { return done(-1, "No screen to show the clip on.") }
        SwoopRewardedViewController.present(from: vc, gullyIdToken: token, offer: RewardedOffer(id: offerId, sponsor: "", seconds: seconds, points: 0)) { p, m in done(p ?? -1, m) }
    }
}
#endif
