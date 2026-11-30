import XCTest
@testable import SwoopAds

final class RulesTests: XCTestCase {
    func testScreens() {
        for s in ["checkout", "wallet", "swap", "buy-coin", "claim_reward", "send"] { XCTAssertEqual(Rules.refusal(screen: s, noAds: false), "money_page", s) }
        for s in ["login", "sign-in", "settings", "onboard", "verify"] { XCTAssertEqual(Rules.refusal(screen: s, noAds: false), "sign_in_page", s) }
        XCTAssertEqual(Rules.refusal(screen: "feed", noAds: true), "no_ads_screen")
        XCTAssertEqual(Rules.refusal(screen: "Feed Screen!", noAds: false), "bad_screen")
        XCTAssertNil(Rules.refusal(screen: "feed", noAds: false))
        XCTAssertNil(Rules.refusal(screen: "swapmeet", noAds: false))
    }

    func testSizes() {
        XCTAssertEqual(Rules.sizes(.banner, available: 360), [AdSize(320, 100), AdSize(320, 50), AdSize(300, 250)])
        XCTAssertEqual(Rules.sizes(.banner, available: 400, want: .banner320x50), [.banner320x50])
        XCTAssertTrue(Rules.sizes(.banner, available: 290).isEmpty)
    }

    func testExactFit() {
        XCTAssertTrue(Rules.fitsExactly(pixelWidth: 960, pixelHeight: 150, size: .banner320x50, scale: 3))
        XCTAssertFalse(Rules.fitsExactly(pixelWidth: 320, pixelHeight: 50, size: .banner320x50, scale: 3))
        XCTAssertFalse(Rules.fitsExactly(pixelWidth: 960, pixelHeight: 200, size: .banner320x50, scale: 3))
    }

    func testKeysAndLabels() {
        XCTAssertTrue(Rules.isSiteKey("pk_abc123xyz"))
        XCTAssertTrue(Rules.looksSecret("sk_live_0123456789abcdef"))
        XCTAssertEqual(Rules.label(house: true), "From Gully Labs")
        XCTAssertThrowsError(try Swoop.start(siteKey: "sk_live_0123456789abcdef")) { XCTAssertEqual($0 as? SwoopError, .secretKey) }
    }
}

final class ContractTests: XCTestCase {
    let base = URL(string: "https://offers.kre8.fun")!
    func feed(house: Bool = false, events: String = "https://offers.kre8.fun/v1/ads/events") -> Data {
        Data("""
        {"placement":"home_feed","reason":null,"items":[{"kind":"ad","id":"srv_abcdef12","label":"Sponsored","badge":null,"title":"Hello","body":"World",
        "cta":"Open","imageUrl":"https://cdn.example/a.png","href":"https://offers.kre8.fun/v1/ads/click/srv_abcdef12","advertiser":"Acme","why":"It matches.",
        "beacons":{"events":"\(events)","hide":"https://offers.kre8.fun/v1/ads/hide","report":"https://offers.kre8.fun/v1/ads/report","minVisibleMs":500},
        "raw":{"house":\(house)}}]}
        """.utf8)
    }

    func testFeedURL() {
        let u = Contract.feedURL(base: base, siteKey: "pk_test123", slot: "home_feed", screen: "feed", extra: ["topic": "music"])
        XCTAssertEqual(u.absoluteString, "https://offers.kre8.fun/v1/ads/feed?placement=home_feed&page=feed&offers=0&n=1&spot=pk_test123&topic=music")
    }

    func testParse() {
        let (c, r) = Contract.parseFeed(feed(), base: base)
        XCTAssertNil(r)
        XCTAssertEqual(c?.id, "srv_abcdef12")
        XCTAssertEqual(c?.minVisibleMs, 1000)
        XCTAssertEqual(Contract.parseFeed(feed(house: true), base: base).0?.label, "From Gully Labs")
        XCTAssertNil(Contract.parseFeed(feed(events: "https://evil.example/x"), base: base).0)
        XCTAssertEqual(Contract.parseFeed(Data("<html>".utf8), base: base).1, "bad_body")
        XCTAssertEqual(Contract.parseFeed(Data(#"{"items":[],"reason":"no_ads_page"}"#.utf8), base: base).1, "no_ads_page")
    }

    func testBodiesAndUA() {
        XCTAssertEqual(String(data: Contract.impressionBody(serve: "srv_x", visibleMs: 1000), encoding: .utf8), #"{"kind":"impression","serve":"srv_x","visibleMs":1000}"#)
        let ua = Contract.userAgent(sdk: "0.1.0", os: "18.1", appId: "com.example.app")
        XCTAssertNil(ua.range(of: "bot|crawl|spider|headless|curl|wget|httpclient", options: [.regularExpression, .caseInsensitive]))
    }

    func testViewabilityAndCaps() {
        let v = Viewability(minMs: 1000)
        XCTAssertFalse(v.sample(visibleFraction: 0.6, foreground: true, nowMs: 0))
        XCTAssertFalse(v.sample(visibleFraction: 0.4, foreground: true, nowMs: 600))
        XCTAssertFalse(v.sample(visibleFraction: 0.6, foreground: true, nowMs: 700))
        XCTAssertTrue(v.sample(visibleFraction: 0.6, foreground: true, nowMs: 1700))
        XCTAssertFalse(v.sample(visibleFraction: 0.6, foreground: true, nowMs: 3000))
        let f = FrequencyCap(minReloadMs: 60_000)
        XCTAssertTrue(f.mayLoad("a", nowMs: 0)); XCTAssertFalse(f.mayLoad("a", nowMs: 1)); XCTAssertTrue(f.mayLoad("a", nowMs: 60_000))
        XCTAssertTrue(f.firstTime("srv_1")); XCTAssertFalse(f.firstTime("srv_1"))
        XCTAssertTrue(FrequencyCap.crowded(top: 2500, height: 300, others: [(1000, 1300)], screenHeight: 2000))
    }

    func testVastAndRewarded() {
        let xml = #"<MediaFile type="video/webm"><![CDATA[https://cdn.example/a.webm]]></MediaFile><MediaFile type="video/mp4"><![CDATA[https://cdn.example/a.mp4]]></MediaFile>"#
        XCTAssertEqual(Vast.mediaURL(xml)?.absoluteString, "https://cdn.example/a.mp4")
        XCTAssertNil(Vast.mediaURL("<VAST/>"))
        let offers = RewardedContract.parseOffers(Data(#"{"offers":[{"id":"rwo_0123456789ab","sponsor":{"name":"Acme"},"seconds":15,"points":20},{"id":"x"}]}"#.utf8))
        XCTAssertEqual(offers, [RewardedOffer(id: "rwo_0123456789ab", sponsor: "Acme", seconds: 15, points: 20)])
        XCTAssertEqual(RewardedContract.parseStart(Data(#"{"serve":"rws_abcdefgh12","vastUrl":"https://offers.kre8.fun/v1/rewarded/serve/rws_abcdefgh12/vast"}"#.utf8), base: base)?.serve, "rws_abcdefgh12")
        XCTAssertNil(RewardedContract.parseStart(Data(#"{"serve":"rws_abcdefgh12","vastUrl":"https://evil.example/v"}"#.utf8), base: base))
    }
}

final class UnitPageTests: XCTestCase {
    func testUnitURL() {
        let u = UnitPage.unitURL(base: URL(string: "https://offers.kre8.fun")!, siteKey: "pk_test123", unit: "native", availablePoints: 360, size: nil, screen: "feed", slot: "home_feed")
        XCTAssertEqual(u.absoluteString, "https://offers.kre8.fun/widget/unit?id=app&aw=360&unit=native&theme=auto&slot=home_feed&page=feed&spot=pk_test123#loc=/feed")
    }
    func testWrapperAndMessages() {
        let h = UnitPage.wrapper(unitURL: URL(string: "https://offers.kre8.fun/widget/unit?id=app")!, widthPoints: 360)
        XCTAssertTrue(h.contains("e.origin!==O"))
        // JSONSerialization writes "/" as "\/" inside the script (same string to JavaScript, and it cannot close the script tag)
        XCTAssertTrue(h.replacingOccurrences(of: "\\/", with: "/").contains("\"https://offers.kre8.fun\""))
        XCTAssertTrue(h.contains("default-src 'none'; frame-src https://offers.kre8.fun; script-src 'unsafe-inline'"))
        XCTAssertNil(h.range(of: "<script[^>]+src=", options: .regularExpression))
        XCTAssertTrue(UnitPage.csp(origin: "http://offers.kre8.fun").contains("frame-src 'none'"))
        XCTAssertEqual(UnitPage.parse(#"{"type":"swoop:fit","w":99999,"h":250}"#)?.w, 1200)
        XCTAssertNil(UnitPage.parse(#"{"type":"other"}"#))
        XCTAssertEqual(SwoopOptions().render, .web)
    }
}
