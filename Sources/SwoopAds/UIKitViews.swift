// UIKit + SwiftUI surface. NOT COMPILED in this repository (no Mac/Xcode on the build machines): written against the public UIKit,
// WebKit, AVKit and SwiftUI APIs only; the macOS workflow in .github/workflows/ios.yml builds and tests it once the owner enables it.
#if canImport(UIKit) && !os(watchOS)
import UIKit
import SwiftUI
import WebKit
import AVFoundation

// MARK: - label row

/// "Sponsored" (or "From Gully Labs") + Why this ad? + Hide + Report, 44 pt targets. Native ads: put it inside your ad view.
public final class SwoopChoicesView: UIStackView {
    private let label = UILabel()
    var card: AdCard?
    var onHide: (() -> Void)?

    public override init(frame: CGRect) {
        super.init(frame: frame)
        axis = .horizontal; alignment = .center; spacing = 4
        label.font = .preferredFont(forTextStyle: .caption1).withTraits(.traitBold)
        label.adjustsFontForContentSizeCategory = true
        label.text = "Sponsored"
        addArrangedSubview(label)
        label.setContentHuggingPriority(.defaultLow, for: .horizontal)
        for (t, a) in [("Why this ad?", #selector(why)), ("Hide", #selector(hide)), ("Report", #selector(report))] {
            let b = UIButton(type: .system)
            b.setTitle(t, for: .normal)
            b.titleLabel?.font = .preferredFont(forTextStyle: .caption1)
            b.heightAnchor.constraint(greaterThanOrEqualToConstant: 44).isActive = true
            b.addTarget(self, action: a, for: .touchUpInside)
            addArrangedSubview(b)
        }
    }
    required init(coder: NSCoder) { fatalError("init(coder:) is not supported") }

    func bind(_ c: AdCard) {
        card = c
        label.text = c.promoted ? "\(c.label) · Promoted" : c.label
        accessibilityLabel = label.text
    }

    private var host: UIViewController? {
        var r: UIResponder? = self
        while let n = r?.next { if let vc = n as? UIViewController { return vc }; r = n }
        return nil
    }

    @objc private func why() {
        guard let c = card else { return }
        let a = UIAlertController(title: "Why this ad?", message: c.why, preferredStyle: .alert)
        a.addAction(UIAlertAction(title: "OK", style: .default))
        host?.present(a, animated: true)
    }

    @objc private func hide() {
        guard let c = card else { return }
        Swoop.beacon(c.hide, Contract.hideBody(serve: c.id))
        onHide?()
    }

    @objc private func report() {
        guard let c = card else { return }
        let a = UIAlertController(title: "Why are you reporting this ad?", message: nil, preferredStyle: .actionSheet)
        for (code, text) in Rules.reportReasons {
            a.addAction(UIAlertAction(title: text, style: .default) { [weak self] _ in
                Swoop.beacon(c.report, Contract.reportBody(serve: c.id, reason: code))
                self?.onHide?()
            })
        }
        a.addAction(UIAlertAction(title: "More to say…", style: .default) { _ in UIApplication.shared.open(Contract.reportPage(serve: c.id)) })
        a.addAction(UIAlertAction(title: "Cancel", style: .cancel))
        a.popoverPresentationController?.sourceView = self
        host?.present(a, animated: true)
    }
}

private extension UIFont {
    func withTraits(_ t: UIFontDescriptor.SymbolicTraits) -> UIFont {
        fontDescriptor.withSymbolicTraits(t).map { UIFont(descriptor: $0, size: 0) } ?? self
    }
}

// MARK: - banner

/// One banner at a listed size. Height 0 until an ad that fits exactly has loaded; opens only while below the screen; counts a
/// view after half of it was on screen for the minimum time. Open height = banner + 44 pt label row.
public final class SwoopBannerView: UIView {
    public var size: AdSize?
    /// Web renderer (phase 1): "banner", "native" (native-style card) or "text".
    public var unit = "banner"
    private var web: WKWebView?
    private var webVisible = false
    private var webViewed = false
    public var onState: ((String, String?) -> Void)?
    private let image = UIImageView()
    private let choices = SwoopChoicesView()
    private var card: AdCard?
    private var chosen: AdSize?
    private var isOpen = false
    private var wantOpen = false
    private var view: Viewability?
    private var timer: Timer?
    private var heightConstraint: NSLayoutConstraint!
    private static var openUnits = NSHashTable<SwoopBannerView>.weakObjects()

    public override init(frame: CGRect) {
        super.init(frame: frame)
        clipsToBounds = true
        heightConstraint = heightAnchor.constraint(equalToConstant: 0)
        heightConstraint.isActive = true
        image.contentMode = .scaleToFill
        image.isUserInteractionEnabled = true
        image.addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(tap)))
        image.accessibilityTraits = .link
        [image, choices].forEach { $0.translatesAutoresizingMaskIntoConstraints = false; addSubview($0) }
        choices.onHide = { [weak self] in self?.close(reason: "hidden") }
    }
    required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

    /// Ask for one unit for the screen `screen`. `noAds`: this screen must never carry ads.
    public func load(screen: String, noAds: Bool = false, extra: [String: String] = [:]) {
        guard Swoop.cap.mayLoad("\(ObjectIdentifier(self).hashValue)", nowMs: Swoop.nowMs) else { return }
        let avail = Int(bounds.width > 0 ? bounds.width : UIScreen.main.bounds.width)
        let sizes = Rules.sizes(.banner, available: avail, want: size)
        guard !sizes.isEmpty else { return empty("no_fit") }
        if Swoop.options.render == .web && !Swoop.options.testMode {
            if let r = Rules.refusal(screen: screen, noAds: noAds) { return empty(r) }
            guard Swoop.isReady, ["banner", "native", "text"].contains(unit) else { return empty("format_not_allowed") }
            return loadWeb(screen: Rules.screenSlug(screen)!, avail: avail)
        }
        let scale = Double(UIScreen.main.scale)
        Swoop.loadCard(screen: screen, noAds: noAds, extra: extra) { [weak self] c, reason in
            guard let c = c else { return DispatchQueue.main.async { self?.empty(reason) } }
            if Swoop.options.testMode { return DispatchQueue.main.async { self?.fill(c, Self.testImage(sizes[0]), sizes[0]) } }
            guard let u = c.imageUrl else { return DispatchQueue.main.async { self?.empty("no_image") } }
            Swoop.get(u, maxBytes: 2 * 1024 * 1024) { d in
                guard let d = d, let img = UIImage(data: d), let cg = img.cgImage,
                      let fit = sizes.first(where: { Rules.fitsExactly(pixelWidth: cg.width, pixelHeight: cg.height, size: $0, scale: scale) }) else {
                    return DispatchQueue.main.async { self?.empty("size_mismatch") }
                }
                DispatchQueue.main.async { self?.fill(c, img, fit) }
            }
        }
    }

    // MARK: phase 1: hosted unit page in a hardened WKWebView (UnitPage.swift); native rules kept on this side
    private func loadWeb(screen: String, avail: Int) {
        let w: WKWebView
        if let old = web { w = old } else {
            let c = WKWebViewConfiguration()
            c.websiteDataStore = .nonPersistent()
            c.mediaTypesRequiringUserActionForPlayback = .all
            c.preferences.javaScriptCanOpenWindowsAutomatically = false
            c.userContentController.add(WeakHandler(self), name: "swoop")
            w = WKWebView(frame: .zero, configuration: c)
            w.isOpaque = false; w.backgroundColor = .clear; w.scrollView.isScrollEnabled = false
            w.navigationDelegate = WebLinks.shared
            w.translatesAutoresizingMaskIntoConstraints = false
            addSubview(w)
            NSLayoutConstraint.activate([w.topAnchor.constraint(equalTo: topAnchor), w.leadingAnchor.constraint(equalTo: leadingAnchor),
                                         w.trailingAnchor.constraint(equalTo: trailingAnchor), w.bottomAnchor.constraint(equalTo: bottomAnchor)])
            web = w
        }
        image.isHidden = true; choices.isHidden = true
        webViewed = false; webVisible = false
        let u = UnitPage.unitURL(base: Swoop.options.baseURL, siteKey: Swoop.siteKey, unit: unit, availablePoints: avail, size: size, screen: screen, slot: Swoop.options.slot)
        w.loadHTMLString(UnitPage.wrapper(unitURL: u, widthPoints: avail), baseURL: UnitPage.wrapperBase)
    }

    fileprivate func onWeb(_ m: UnitPage.Msg) {
        switch (m.type, m.state) {
        case ("swoop:fit", _) where m.w > 0 && m.h > 0:
            chosen = AdSize(m.w, m.h); wantOpen = !isOpen; startTimer()
        case ("swoop:state", "viewed"?): webViewed = true; onState?("viewed", nil)
        case ("swoop:state", "empty"?): if isOpen { close(reason: m.reason ?? "empty") } else { wantOpen = false; chosen = nil; onState?("empty", m.reason) }
        default: break
        }
    }

    private final class WeakHandler: NSObject, WKScriptMessageHandler {
        weak var view: SwoopBannerView?
        init(_ v: SwoopBannerView) { view = v }
        func userContentController(_ c: WKUserContentController, didReceive message: WKScriptMessage) {
            guard let s = message.body as? String, let m = UnitPage.parse(s) else { return }
            DispatchQueue.main.async { self.view?.onWeb(m) }
        }
    }

    private func fill(_ c: AdCard, _ img: UIImage, _ s: AdSize) {
        card = c; chosen = s
        image.image = img
        image.accessibilityLabel = [c.advertiser, c.title, c.cta].compactMap { $0 }.joined(separator: ". ")
        choices.bind(c)
        view = Viewability(minMs: c.minVisibleMs)
        NSLayoutConstraint.deactivate(image.constraints.filter { $0.firstAttribute == .width || $0.firstAttribute == .height })
        NSLayoutConstraint.activate([
            image.topAnchor.constraint(equalTo: topAnchor), image.leadingAnchor.constraint(equalTo: leadingAnchor),
            image.widthAnchor.constraint(equalToConstant: CGFloat(s.width)), image.heightAnchor.constraint(equalToConstant: CGFloat(s.height)),
            choices.topAnchor.constraint(equalTo: image.bottomAnchor), choices.leadingAnchor.constraint(equalTo: leadingAnchor),
            choices.trailingAnchor.constraint(lessThanOrEqualTo: trailingAnchor),
        ])
        wantOpen = true
        startTimer()
    }

    private func empty(_ reason: String?) {
        Swoop.log("banner empty: \(reason ?? "")")
        onState?("empty", reason)
    }

    private func close(reason: String) {
        isOpen = false; wantOpen = false; card = nil; image.image = nil
        heightConstraint.constant = 0
        Self.openUnits.remove(self)
        timer?.invalidate()
        onState?("empty", reason)
    }

    private func startTimer() {
        timer?.invalidate()
        timer = Timer.scheduledTimer(withTimeInterval: 0.25, repeats: true) { [weak self] _ in self?.tick() }
    }

    private func tick() {
        guard let s = chosen, let window = window else { return }
        let r = convert(bounds, to: window)
        let screenH = window.bounds.height
        if wantOpen && !isOpen {
            let others = Self.openUnits.allObjects.filter { $0 !== self && $0.isOpen }.compactMap { o -> (Double, Double)? in
                guard let w = o.window else { return nil }
                let f = o.convert(o.bounds, to: w); return (Double(f.minY), Double(f.maxY))
            }
            let h = Double(web != nil && Swoop.options.render == .web ? s.height : s.height + 44)
            let phone = traitCollection.horizontalSizeClass == .compact
            if r.minY >= screenH && !(phone && FrequencyCap.crowded(top: Double(r.minY), height: h, others: others, screenHeight: Double(screenH))) {
                isOpen = true; wantOpen = false
                heightConstraint.constant = CGFloat(h)
                Self.openUnits.add(self)
                onState?("filled", nil)
            }
        }
        if let w = web, Swoop.options.render == .web {
            guard isOpen, !webViewed else { return }
            let vis = r.intersection(window.bounds)
            let f = vis.isNull ? 0 : Viewability.fraction(width: r.width, height: r.height, visibleWidth: vis.width, visibleHeight: vis.height)
            let on = f >= 0.5 && UIApplication.shared.applicationState == .active && !isHidden
            if on != webVisible { webVisible = on; w.evaluateJavaScript("window.swoopVisible&&window.swoopVisible(\(on))") }
            return
        }
        guard isOpen, let c = card, let v = view, !v.fired else { if view?.fired == true { timer?.invalidate() }; return }
        let vis = r.intersection(window.bounds)
        let f = isHidden || alpha < 0.01 || choices.window == nil ? 0 : Viewability.fraction(width: r.width, height: r.height, visibleWidth: vis.width, visibleHeight: vis.height)
        let fg = UIApplication.shared.applicationState == .active
        if v.sample(visibleFraction: vis.isNull ? 0 : f, foreground: fg, nowMs: Swoop.nowMs) {
            Swoop.beacon(c.events, Contract.impressionBody(serve: c.id, visibleMs: c.minVisibleMs))
            onState?("viewed", nil)
        }
    }

    @objc private func tap() {
        guard let c = card else { return }
        if Swoop.options.testMode { return Swoop.log("test open \(c.href)") }
        UIApplication.shared.open(c.href) // the server counts the click and redirects
    }

    public override func willMove(toWindow newWindow: UIWindow?) {
        super.willMove(toWindow: newWindow)
        if newWindow == nil { timer?.invalidate(); Self.openUnits.remove(self) } else if card != nil { startTimer() }
    }

    static func testImage(_ s: AdSize) -> UIImage {
        UIGraphicsImageRenderer(size: CGSize(width: s.width, height: s.height)).image { ctx in
            UIColor(white: 0.91, alpha: 1).setFill(); ctx.fill(CGRect(x: 0, y: 0, width: s.width, height: s.height))
            ("Test ad · Swoop · \(s)" as NSString).draw(at: CGPoint(x: 12, y: CGFloat(s.height) / 2 - 8), withAttributes: [.font: UIFont.systemFont(ofSize: 14)])
        }
    }
}

/// SwiftUI: `SwoopBanner(screen: "feed", size: .banner320x50)`.
public struct SwoopBanner: UIViewRepresentable {
    let screen: String; let size: AdSize?; let noAds: Bool
    public init(screen: String, size: AdSize? = nil, noAds: Bool = false) { self.screen = screen; self.size = size; self.noAds = noAds }
    public func makeUIView(context: Context) -> SwoopBannerView {
        let v = SwoopBannerView(); v.size = size
        DispatchQueue.main.async { v.load(screen: screen, noAds: noAds) }
        return v
    }
    public func updateUIView(_ uiView: SwoopBannerView, context: Context) {}
}

/// Clicks and the report page from the unit page open in Safari, never inside the app.
final class WebLinks: NSObject, WKNavigationDelegate {
    static let shared = WebLinks()
    func webView(_ w: WKWebView, decidePolicyFor a: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        let u = a.request.url
        // the wrapper itself and the unit page's own frame load; anything the viewer taps goes out
        if a.navigationType == .other || a.targetFrame?.isMainFrame == false && a.navigationType != .linkActivated { return decisionHandler(.allow) }
        if let u = u, u.scheme == "https" { UIApplication.shared.open(u) }
        decisionHandler(.cancel)
    }
}

// MARK: - native

/// A native ad drawn in your own layout. Put a SwoopChoicesView inside it and call bind; counted only while that row shows.
public final class SwoopNativeAd {
    public let card: AdCard
    private let view: Viewability
    private weak var root: UIView?
    private weak var choices: SwoopChoicesView?
    private var timer: Timer?
    init(_ c: AdCard) { card = c; view = Viewability(minMs: c.minVisibleMs) }
    public var label: String { card.promoted ? "\(card.label) · Promoted" : card.label }

    public static func load(screen: String, noAds: Bool = false, done: @escaping (SwoopNativeAd?) -> Void) {
        Swoop.loadCard(screen: screen, noAds: noAds) { c, _ in DispatchQueue.main.async { done(c.map(SwoopNativeAd.init)) } }
    }

    public func bind(root: UIView, choices: SwoopChoicesView, onHidden: @escaping () -> Void = {}) {
        self.root = root; self.choices = choices
        choices.bind(card)
        choices.onHide = { [weak self] in self?.timer?.invalidate(); onHidden() }
        root.isUserInteractionEnabled = true
        root.addGestureRecognizer(UITapGestureRecognizer(target: self, action: #selector(open)))
        timer = Timer.scheduledTimer(withTimeInterval: 0.25, repeats: true) { [weak self] _ in self?.tick() }
    }

    private func tick() {
        guard let r = root, let w = r.window, let ch = choices, ch.window != nil, !ch.isHidden else { return }
        let f = r.convert(r.bounds, to: w); let vis = f.intersection(w.bounds)
        let frac = vis.isNull ? 0 : Viewability.fraction(width: f.width, height: f.height, visibleWidth: vis.width, visibleHeight: vis.height)
        if view.sample(visibleFraction: frac, foreground: UIApplication.shared.applicationState == .active, nowMs: Swoop.nowMs) {
            Swoop.beacon(card.events, Contract.impressionBody(serve: card.id, visibleMs: card.minVisibleMs))
            timer?.invalidate()
        }
    }

    @objc public func open() { if !Swoop.options.testMode { UIApplication.shared.open(card.href) } }
}

// MARK: - offers screen

/// The offers frame in a hardened WKWebView, presented by the viewer's tap. No JS bridge, non-persistent data store,
/// navigation kept to the Offers host (other links open in Safari), Close always one tap.
public final class SwoopOffersViewController: UIViewController, WKNavigationDelegate {
    private var web: WKWebView!
    public static func present(from vc: UIViewController) {
        let nav = UINavigationController(rootViewController: SwoopOffersViewController())
        nav.modalPresentationStyle = .pageSheet
        vc.present(nav, animated: true)
    }
    public override func viewDidLoad() {
        super.viewDidLoad()
        title = "Offers"
        navigationItem.rightBarButtonItem = UIBarButtonItem(title: "Close", style: .done, target: self, action: #selector(close))
        let c = WKWebViewConfiguration()
        c.websiteDataStore = .nonPersistent()
        c.allowsInlineMediaPlayback = false
        c.mediaTypesRequiringUserActionForPlayback = .all
        c.preferences.javaScriptCanOpenWindowsAutomatically = false
        web = WKWebView(frame: view.bounds, configuration: c)
        web.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        web.navigationDelegate = self
        web.customUserAgent = nil
        view.addSubview(web)
        web.load(URLRequest(url: Swoop.offersURL))
    }
    public func webView(_ w: WKWebView, decidePolicyFor a: WKNavigationAction, decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        guard let u = a.request.url else { return decisionHandler(.cancel) }
        if u.scheme == "https" && u.host == Swoop.options.baseURL.host { return decisionHandler(.allow) }
        if u.scheme == "https" || u.scheme == "http" { UIApplication.shared.open(u) }
        decisionHandler(.cancel)
    }
    @objc private func close() { dismiss(animated: true) }
}

// MARK: - rewarded video

/// Plays one opt-in rewarded clip full screen: starts muted, Close from the first second, only on-screen playing time counts.
public final class SwoopRewardedViewController: UIViewController {
    private let token: String; private let offer: RewardedOffer; private let done: (Int?, String) -> Void
    private var player: AVPlayer?; private var layer: AVPlayerLayer?
    private var serve: String?; private var inViewMs = 0.0; private var last = 0.0; private var timer: Timer?; private var finished = false

    /// Present only after the viewer tapped `offer`.
    public static func present(from vc: UIViewController, gullyIdToken: String, offer: RewardedOffer, done: @escaping (Int?, String) -> Void) {
        let r = SwoopRewardedViewController(token: gullyIdToken, offer: offer, done: done)
        r.modalPresentationStyle = .fullScreen
        vc.present(r, animated: true)
    }
    init(token: String, offer: RewardedOffer, done: @escaping (Int?, String) -> Void) { self.token = token; self.offer = offer; self.done = done; super.init(nibName: nil, bundle: nil) }
    required init?(coder: NSCoder) { fatalError("init(coder:) is not supported") }

    public override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black
        let close = UIButton(type: .system); close.setTitle("Close", for: .normal); close.tintColor = .white
        close.addTarget(self, action: #selector(closeEarly), for: .touchUpInside)
        let sound = UIButton(type: .system); sound.setTitle("Sound on", for: .normal); sound.tintColor = .white
        sound.addTarget(self, action: #selector(unmute), for: .touchUpInside)
        let tag = UILabel(); tag.text = "Sponsored clip"; tag.textColor = .white
        for v in [close, sound, tag] { v.translatesAutoresizingMaskIntoConstraints = false; view.addSubview(v) }
        let g = view.safeAreaLayoutGuide
        NSLayoutConstraint.activate([
            close.topAnchor.constraint(equalTo: g.topAnchor, constant: 8), close.trailingAnchor.constraint(equalTo: g.trailingAnchor, constant: -16),
            close.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
            tag.centerYAnchor.constraint(equalTo: close.centerYAnchor), tag.leadingAnchor.constraint(equalTo: g.leadingAnchor, constant: 16),
            sound.bottomAnchor.constraint(equalTo: g.bottomAnchor, constant: -8), sound.trailingAnchor.constraint(equalTo: g.trailingAnchor, constant: -16),
            sound.heightAnchor.constraint(greaterThanOrEqualToConstant: 44),
        ])
        SwoopRewarded.start(token: token, offer: offer) { [weak self] s in
            guard let s = s else { return DispatchQueue.main.async { self?.end(nil, "This clip is not available right now.") } }
            Swoop.get(s.vast, maxBytes: 128 * 1024) { d in
                let media = d.flatMap { String(data: $0, encoding: .utf8) }.flatMap(Vast.mediaURL)
                DispatchQueue.main.async {
                    guard let self = self, let m = media else { return self?.end(nil, "This clip is not available right now.") ?? () }
                    self.serve = s.serve
                    self.play(m)
                }
            }
        }
    }

    private func play(_ url: URL) {
        let p = AVPlayer(url: url); p.isMuted = true
        let l = AVPlayerLayer(player: p); l.frame = view.bounds; l.videoGravity = .resizeAspect
        view.layer.insertSublayer(l, at: 0)
        player = p; layer = l
        NotificationCenter.default.addObserver(self, selector: #selector(ended), name: .AVPlayerItemDidPlayToEndTime, object: p.currentItem)
        p.play()
        timer = Timer.scheduledTimer(withTimeInterval: 0.2, repeats: true) { [weak self] _ in
            guard let self = self else { return }
            let now = Swoop.nowMs
            if self.last > 0, p.timeControlStatus == .playing, UIApplication.shared.applicationState == .active, self.view.window != nil { self.inViewMs += now - self.last }
            self.last = now
        }
    }

    public override func viewDidLayoutSubviews() { super.viewDidLayoutSubviews(); layer?.frame = view.bounds }
    @objc private func unmute() { player?.isMuted = false }
    @objc private func closeEarly() { end(nil, "Closed early: no points this time. That is fine.") }
    @objc private func ended() {
        guard let s = serve else { return end(nil, "No clip.") }
        timer?.invalidate()
        SwoopRewarded.complete(token: token, serve: s, inViewMs: Int(inViewMs)) { [weak self] p, m in DispatchQueue.main.async { self?.end(p, m) } }
    }
    private func end(_ points: Int?, _ message: String) {
        guard !finished else { return }
        finished = true
        timer?.invalidate(); player?.pause()
        NotificationCenter.default.removeObserver(self)
        dismiss(animated: true) { [done] in done(points, message) }
    }
}
#endif
