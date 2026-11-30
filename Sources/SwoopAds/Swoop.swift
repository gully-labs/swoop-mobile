// Entry point + networking. Foundation only.
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public struct SwoopOptions {
    /// Phase 1 default: the hosted unit page in a hardened web view. `.native` draws units in the SDK. Same API either way.
    public var render: Render
    public var baseURL: URL
    public var testMode: Bool
    public var slot: String
    public var logging: Bool
    public init(render: Render = .web, baseURL: URL = Contract.defaultBase, testMode: Bool = false, slot: String = "home_feed", logging: Bool = false) {
        self.render = render; self.baseURL = baseURL; self.testMode = testMode; self.slot = slot; self.logging = logging
    }
}

public enum SwoopError: Error, Equatable { case secretKey, badSiteKey, badSlot, httpsOnly }

/// `try Swoop.start(siteKey: "pk_…")` once at launch. No IDFA, no ATT prompt, nothing stored on the device.
public enum Swoop {
    public static let version = "0.1.0"
    public private(set) static var siteKey = ""
    public private(set) static var options = SwoopOptions()
    static let cap = FrequencyCap()
    static var userAgent = "SwoopSDK/\(version) (iOS)"
    static let session: URLSession = {
        let c = URLSessionConfiguration.ephemeral // no cookies, no cache on disk
        c.httpCookieAcceptPolicy = .never
        c.httpShouldSetCookies = false
        c.urlCache = nil
        c.timeoutIntervalForRequest = 4
        return URLSession(configuration: c)
    }()

    public static var isReady: Bool { !siteKey.isEmpty }

    public static func start(siteKey: String, options: SwoopOptions = SwoopOptions(), appId: String = Bundle.main.bundleIdentifier ?? "app") throws {
        if Rules.looksSecret(siteKey) { throw SwoopError.secretKey }
        if !Rules.isSiteKey(siteKey) && !options.testMode { throw SwoopError.badSiteKey }
        if !Rules.isSlot(options.slot) { throw SwoopError.badSlot }
        if options.baseURL.scheme != "https" { throw SwoopError.httpsOnly }
        self.siteKey = siteKey
        self.options = options
        userAgent = Contract.userAgent(sdk: version, os: { let v = ProcessInfo.processInfo.operatingSystemVersion; return "\(v.majorVersion).\(v.minorVersion)" }(), appId: appId)
        log("ready, test mode \(options.testMode)")
    }

    static func log(_ m: String) { if options.logging || options.testMode { print("[Swoop] \(m)") } }
    static var nowMs: Double { Date().timeIntervalSince1970 * 1000 } // Date only: no system-boot-time API

    static func request(_ url: URL, method: String = "GET", body: Data? = nil, token: String? = nil) -> URLRequest {
        var r = URLRequest(url: url)
        r.httpMethod = method
        r.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        r.setValue("application/json", forHTTPHeaderField: "Accept")
        if let body = body { r.httpBody = body; r.setValue("application/json", forHTTPHeaderField: "Content-Type") }
        if let t = token { r.setValue("Bearer \(t)", forHTTPHeaderField: "Authorization") }
        return r
    }

    /// GET; calls back with nil on any error or non-200. Redirects are not followed for API calls.
    static func get(_ url: URL, token: String? = nil, maxBytes: Int = 256 * 1024, done: @escaping (Data?) -> Void) {
        session.dataTask(with: request(url, token: token)) { d, resp, _ in
            let ok = (resp as? HTTPURLResponse)?.statusCode == 200 && (d?.count ?? 0) <= maxBytes
            done(ok ? d : nil)
        }.resume()
    }

    static func post(_ url: URL, body: Data, token: String? = nil, done: ((Int, Data?) -> Void)? = nil) {
        session.dataTask(with: request(url, method: "POST", body: body, token: token)) { d, resp, _ in
            done?((resp as? HTTPURLResponse)?.statusCode ?? -1, d)
        }.resume()
    }

    /// Fire-and-forget beacon; a failure is dropped, never stored.
    static func beacon(_ url: URL, _ body: Data) {
        if options.testMode { return log("test beacon \(url.absoluteString)") }
        post(url, body: body)
    }

    /// Fetch one card for `screen` (nil = no unit and why).
    public static func loadCard(screen: String, noAds: Bool = false, extra: [String: String] = [:], done: @escaping (AdCard?, String?) -> Void) {
        guard isReady else { return done(nil, "not_initialised") }
        if let r = Rules.refusal(screen: screen, noAds: noAds) { return done(nil, r) }
        if options.testMode { return done(testCard(), nil) }
        let url = Contract.feedURL(base: options.baseURL, siteKey: siteKey, slot: options.slot, screen: Rules.screenSlug(screen)!, extra: extra)
        get(url) { d in
            guard let d = d else { return done(nil, "request_failed") }
            let (c, reason) = Contract.parseFeed(d, base: options.baseURL)
            guard let card = c else { return done(nil, reason) }
            if cap.firstTime(card.id) { done(card, nil) } else { done(nil, "seen") }
        }
    }

    static func testCard() -> AdCard {
        let b = URL(string: "https://offers.kre8.fun/v1/ads/")!
        return AdCard(id: "srv_test_\(Int(nowMs))", label: "Sponsored", promoted: false, title: "Test ad", body: "Swoop test mode: this is not a real ad.", cta: "Open",
                      imageUrl: nil, href: URL(string: "https://swoopads.xyz/")!, advertiser: "Swoop", why: "Test mode.", events: b.appendingPathComponent("events"),
                      hide: b.appendingPathComponent("hide"), report: b.appendingPathComponent("report"), minVisibleMs: 1000, house: false)
    }

    public static var offersURL: URL {
        var c = URLComponents(url: options.baseURL.appendingPathComponent("widget/frame"), resolvingAgainstBaseURL: false)!
        c.queryItems = [URLQueryItem(name: "placement", value: siteKey), URLQueryItem(name: "platform", value: "ios")]
        return c.url!
    }
}

/// Rewarded video calls (needs the viewer's Gully ID token). Playback lives in SwoopRewardedViewController (UIKit).
public enum SwoopRewarded {
    public static func offers(gullyIdToken: String, done: @escaping ([RewardedOffer]) -> Void) {
        guard Swoop.isReady, !Swoop.options.testMode else { return done([]) }
        var c = URLComponents(url: Swoop.options.baseURL.appendingPathComponent("v1/rewarded/offers"), resolvingAgainstBaseURL: false)!
        c.queryItems = [URLQueryItem(name: "surface", value: "apps")]
        Swoop.get(c.url!, token: gullyIdToken) { d in done(d.map(RewardedContract.parseOffers) ?? []) }
    }

    static func start(token: String, offer: RewardedOffer, done: @escaping ((serve: String, vast: URL)?) -> Void) {
        Swoop.post(Swoop.options.baseURL.appendingPathComponent("v1/rewarded/\(offer.id)/start"), body: Data("{}".utf8), token: token) { code, d in
            done(code == 200 ? d.flatMap { RewardedContract.parseStart($0, base: Swoop.options.baseURL) } : nil)
        }
    }

    static func complete(token: String, serve: String, inViewMs: Int, done: @escaping (Int?, String) -> Void) {
        Swoop.post(Swoop.options.baseURL.appendingPathComponent("v1/rewarded/serve/\(serve)/complete"), body: Contract.json(["inViewMs": inViewMs]), token: token) { code, d in
            let o = d.flatMap { try? JSONSerialization.jsonObject(with: $0) as? [String: Any] } ?? [:]
            if code == 200, let p = o["points"] as? Int { return done(p, "You earned \(p) points.") }
            done(nil, String(((o["error"] as? String) ?? (o["message"] as? String) ?? "No points this time.").prefix(200)))
        }
    }
}
