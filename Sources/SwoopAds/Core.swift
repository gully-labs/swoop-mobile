// Swoop Ads iOS SDK core: the serve contract (docs/mobile-serve.md), rules, view timing. Foundation only, so it also builds and
// is tested on Linux. No IDFA, no ATT, no storage, no third-party code.
import Foundation
#if canImport(FoundationNetworking)
import FoundationNetworking
#endif

public struct AdSize: Equatable, CustomStringConvertible {
    public let width: Int
    public let height: Int
    public init(_ width: Int, _ height: Int) { self.width = width; self.height = height }
    public var description: String { "\(width)x\(height)" }
    public static let banner320x50 = AdSize(320, 50)
    public static let banner320x100 = AdSize(320, 100)
    public static let medium300x250 = AdSize(300, 250)
    public static let leaderboard728x90 = AdSize(728, 90)
}

public enum UnitKind { case banner, native }

public enum Rules {
    public static let bannerSizes = [AdSize(1200, 400), AdSize(970, 250), AdSize(728, 90), AdSize(600, 200), AdSize(468, 60), AdSize(320, 100), AdSize(320, 50), AdSize(300, 250)]
    public static let nativeSizes = [AdSize(480, 160), AdSize(320, 140)]
    static let money = "checkout|cart|pay|payment|payments|buy|sell|swap|trade|claim|claims|mint|bridge|withdraw|deposit|send|wallet|launch|lock|stake|confirm|approve"
    static let signIn = "login|log-in|signin|sign-in|signup|sign-up|register|auth|oauth|password|reset|2fa|mfa|verify|connect|consent|recover|settings|onboard|welcome"
    public static let reportReasons: [(String, String)] = [("misleading", "Misleading"), ("scam", "Looks like a scam"), ("offensive", "Offensive"), ("sexual", "Sexual"), ("illegal", "Illegal"), ("wrong_label", "Wrong label"), ("too_loud", "Too loud"), ("other", "Something else")]

    static func matches(_ s: String, _ pattern: String) -> Bool {
        s.range(of: pattern, options: [.regularExpression, .caseInsensitive]) != nil
    }
    static func words(_ w: String) -> String { "(^|[/#_.-])(\(w))($|[/?_.-])" }

    public static func isSiteKey(_ s: String) -> Bool { matches(s, "^pk_[A-Za-z0-9_-]{6,80}$") }
    public static func looksSecret(_ s: String) -> Bool { matches(s, "sk_[A-Za-z0-9_-]{10,}") }
    public static func isSlot(_ s: String) -> Bool { matches(s, "^[a-z0-9_]{2,32}$") }

    public static func screenSlug(_ screen: String) -> String? {
        let s = screen.trimmingCharacters(in: .whitespaces).lowercased()
        return matches(s, "^[a-z0-9][a-z0-9_-]{0,31}$") ? s : nil
    }

    /// Why this screen may not carry an ad, or nil when it may.
    public static func refusal(screen: String, noAds: Bool) -> String? {
        if noAds { return "no_ads_screen" }
        guard let s = screenSlug(screen) else { return "bad_screen" }
        if matches("/" + s, words(money)) { return "money_page" }
        if matches("/" + s, words(signIn)) { return "sign_in_page" }
        return nil
    }

    public static func sizes(_ kind: UnitKind, available: Int, want: AdSize? = nil) -> [AdSize] {
        (kind == .banner ? bannerSizes : nativeSizes).filter { (want == nil || $0 == want) && $0.width <= available }
    }

    /// Same shape (within 1 %) and at least `scale` pixels per point.
    public static func fitsExactly(pixelWidth: Int, pixelHeight: Int, size: AdSize, scale: Double = 1) -> Bool {
        guard pixelWidth > 0, pixelHeight > 0 else { return false }
        let want = Double(size.width) / Double(size.height)
        let got = Double(pixelWidth) / Double(pixelHeight)
        return Double(pixelWidth) >= Double(size.width) * scale - 0.5 && abs(got - want) <= 0.01 * want
    }

    public static func label(house: Bool) -> String { house ? "From Gully Labs" : "Sponsored" }
}

/// One sponsored card from GET /v1/ads/feed. Field names are the server's.
public struct AdCard: Equatable {
    public let id: String
    public let label: String
    public let promoted: Bool
    public let title: String
    public let body: String
    public let cta: String
    public let imageUrl: URL?
    public let href: URL
    public let advertiser: String?
    public let why: String
    public let events: URL
    public let hide: URL
    public let report: URL
    public let minVisibleMs: Int
    public let house: Bool
}

public enum Contract {
    public static let defaultBase = URL(string: "https://offers.kre8.fun")!

    public static func feedURL(base: URL, siteKey: String, slot: String, screen: String, extra: [String: String] = [:]) -> URL {
        var c = URLComponents(url: base.appendingPathComponent("v1/ads/feed"), resolvingAgainstBaseURL: false)!
        var items = [URLQueryItem(name: "placement", value: slot), URLQueryItem(name: "page", value: screen), URLQueryItem(name: "offers", value: "0"),
                     URLQueryItem(name: "n", value: "1"), URLQueryItem(name: "spot", value: siteKey)]
        for k in ["creator", "content", "topic"] { if let v = extra[k] { items.append(URLQueryItem(name: k, value: String(v.prefix(128)))) } }
        c.queryItems = items
        return c.url!
    }

    /// https only; beacons only on the base host.
    static func safe(_ s: Any?, base: URL, sameHost: Bool) -> URL? {
        guard let str = s as? String, let u = URL(string: str), u.scheme == "https", let h = u.host else { return nil }
        if sameHost && h != base.host { return nil }
        return u
    }

    /// The first usable ad card, or nil and the reason.
    public static func parseFeed(_ data: Data, base: URL) -> (AdCard?, String?) {
        guard let o = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] else { return (nil, "bad_body") }
        let reason = o["reason"] as? String
        for raw in (o["items"] as? [[String: Any]]) ?? [] {
            guard raw["kind"] as? String == "ad", let id = raw["id"] as? String, Rules.matches(id, "^srv_[A-Za-z0-9_-]{6,64}$"),
                  let b = raw["beacons"] as? [String: Any],
                  let events = safe(b["events"], base: base, sameHost: true), let hide = safe(b["hide"], base: base, sameHost: true),
                  let report = safe(b["report"], base: base, sameHost: true), let href = safe(raw["href"], base: base, sameHost: false) else { continue }
            let house = ((raw["raw"] as? [String: Any])?["house"] as? Bool) ?? false
            let s = { (k: String, n: Int) in String(((raw[k] as? String) ?? "").prefix(n)) }
            let adv = raw["advertiser"] as? String
            let why = s("why", 300)
            return (AdCard(id: id, label: Rules.label(house: house), promoted: raw["badge"] as? String == "Promoted", title: s("title", 120), body: s("body", 300),
                           cta: s("cta", 40), imageUrl: safe(raw["imageUrl"], base: base, sameHost: false), href: href,
                           advertiser: (adv?.isEmpty ?? true) ? nil : String(adv!.prefix(80)), why: why.isEmpty ? "It matches this screen." : why,
                           events: events, hide: hide, report: report, minVisibleMs: max(1000, (b["minVisibleMs"] as? Int) ?? 1000), house: house), nil)
        }
        return (nil, reason ?? "no_fill")
    }

    public static func impressionBody(serve: String, visibleMs: Int) -> Data { json(["serve": serve, "kind": "impression", "visibleMs": visibleMs]) }
    public static func hideBody(serve: String) -> Data { json(["serve": serve]) }
    public static func reportBody(serve: String, reason: String, details: String = "") -> Data { json(["serve": serve, "reason": reason, "details": String(details.prefix(1000))]) }
    public static func reportPage(serve: String) -> URL {
        var c = URLComponents(string: "https://swoopads.xyz/report/")!
        c.queryItems = [URLQueryItem(name: "serve", value: serve)]
        return c.url!
    }
    public static func userAgent(sdk: String, os: String, appId: String) -> String {
        "SwoopSDK/\(sdk) (iOS \(os); \(String(appId.filter { $0.isLetter || $0.isNumber || $0 == "." || $0 == "_" }.prefix(80))))"
    }
    static func json(_ o: [String: Any]) -> Data { (try? JSONSerialization.data(withJSONObject: o, options: [.sortedKeys])) ?? Data() }
}

/// Half on screen for the minimum time without a break, app in front. Answers true once.
public final class Viewability {
    private let minMs: Int
    private var since: Double = -1
    public private(set) var fired = false
    public init(minMs: Int) { self.minMs = minMs }
    public func sample(visibleFraction: Double, foreground: Bool, nowMs: Double) -> Bool {
        if fired { return false }
        guard foreground, visibleFraction >= 0.5 else { since = -1; return false }
        if since < 0 { since = nowMs }
        if nowMs - since >= Double(minMs) { fired = true; return true }
        return false
    }
    public static func fraction(width: Double, height: Double, visibleWidth: Double, visibleHeight: Double) -> Double {
        guard width > 0, height > 0, visibleWidth > 0, visibleHeight > 0 else { return 0 }
        return (visibleWidth * visibleHeight) / (width * height)
    }
}

public final class FrequencyCap {
    private let minReloadMs: Double
    private var last: [String: Double] = [:]
    private var seen = Set<String>()
    private let lock = NSLock()
    public init(minReloadMs: Double = 60_000) { self.minReloadMs = minReloadMs }
    public func mayLoad(_ key: String, nowMs: Double) -> Bool {
        lock.lock(); defer { lock.unlock() }
        if let t = last[key], nowMs - t < minReloadMs { return false }
        last[key] = nowMs
        return true
    }
    public func firstTime(_ serve: String) -> Bool { lock.lock(); defer { lock.unlock() }; return seen.insert(serve).inserted }
    /// Another open unit closer than one screen height (rects as [top, bottom]).
    public static func crowded(top: Double, height: Double, others: [(Double, Double)], screenHeight: Double) -> Bool {
        others.contains { o in (top >= o.1 ? top - o.1 : o.0 - (top + height)) < screenHeight }
    }
}

public enum Vast {
    /// First https MediaFile, mp4 preferred.
    public static func mediaURL(_ xml: String) -> URL? {
        let pattern = "<MediaFile\\b([^>]*)>\\s*(?:<!\\[CDATA\\[)?\\s*(https://[^<\\]\\s]+)\\s*(?:]]>)?\\s*</MediaFile>"
        guard let re = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else { return nil }
        let ns = xml as NSString
        let all = re.matches(in: xml, range: NSRange(location: 0, length: ns.length)).map { (ns.substring(with: $0.range(at: 1)), ns.substring(with: $0.range(at: 2))) }
        let pick = all.first { $0.0.lowercased().contains("video/mp4") } ?? all.first
        return pick.flatMap { URL(string: $0.1) }
    }
}

public struct RewardedOffer: Equatable {
    public let id: String
    public let sponsor: String
    public let seconds: Int
    public let points: Int
}

public enum RewardedContract {
    public static func parseOffers(_ data: Data) -> [RewardedOffer] {
        guard let o = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any], let a = o["offers"] as? [[String: Any]] else { return [] }
        return a.compactMap { r in
            guard let id = r["id"] as? String, Rules.matches(id, "^rwo_[a-f0-9]{12}$") else { return nil }
            return RewardedOffer(id: id, sponsor: String((((r["sponsor"] as? [String: Any])?["name"] as? String) ?? "").prefix(60)), seconds: (r["seconds"] as? Int) ?? 0, points: (r["points"] as? Int) ?? 0)
        }
    }
    public static func parseStart(_ data: Data, base: URL) -> (serve: String, vast: URL)? {
        guard let o = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any], let serve = o["serve"] as? String,
              Rules.matches(serve, "^rws_[A-Za-z0-9_-]{8,24}$"), let v = Contract.safe(o["vastUrl"], base: base, sameHost: true) else { return nil }
        return (serve, v)
    }
}
