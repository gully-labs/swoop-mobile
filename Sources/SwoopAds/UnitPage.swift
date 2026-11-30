// Phase 1 renderer helpers (Foundation only, tested on Linux): the hosted unit page URL, the local wrapper page and its messages.
// Same design as Android UnitWeb.kt: a wrapper (base https://swoopads.xyz/) frames {base}/widget/unit, forwards swoop:* messages to
// the app and passes swoop:visible back only while half of the unit is on screen with the app in front.
import Foundation

public enum Render { case web, native }

public enum UnitPage {
    public static let wrapperBase = URL(string: "https://swoopads.xyz/")!

    public static func unitURL(base: URL, siteKey: String, unit: String, availablePoints: Int, size: AdSize?, screen: String, slot: String, theme: String = "auto") -> URL {
        var c = URLComponents(url: base.appendingPathComponent("widget/unit"), resolvingAgainstBaseURL: false)!
        var q = [URLQueryItem(name: "id", value: "app"), URLQueryItem(name: "aw", value: String(availablePoints)), URLQueryItem(name: "unit", value: unit),
                 URLQueryItem(name: "theme", value: theme), URLQueryItem(name: "slot", value: slot), URLQueryItem(name: "page", value: screen),
                 URLQueryItem(name: "spot", value: siteKey)]
        if let s = size { q.append(URLQueryItem(name: "size", value: s.description)) }
        c.queryItems = q
        c.fragment = "loc=/" + screen
        return c.url!
    }

    static func jsString(_ s: String) -> String {
        let d = (try? JSONSerialization.data(withJSONObject: [s])) ?? Data("[\"\"]".utf8)
        return String(String(data: d, encoding: .utf8)!.dropFirst().dropLast())
    }

    /// The wrapper's own policy: it may frame the unit page's origin and run its one inline script, nothing else. No remote
    /// script is ever loaded into the wrapper, so there is nothing to pin with a hash; an origin that is not plain https frames nothing.
    public static func csp(origin: String) -> String {
        let ok = origin.range(of: "^https://[A-Za-z0-9.-]+(:[0-9]{1,5})?$", options: .regularExpression) != nil
        return "default-src 'none'; frame-src \(ok ? origin : "'none'"); script-src 'unsafe-inline'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'"
    }

    public static func wrapper(unitURL: URL, widthPoints: Int) -> String {
        let origin = "\(unitURL.scheme ?? "https")://\(unitURL.host ?? "")"
        let src = unitURL.absoluteString.replacingOccurrences(of: "\"", with: "%22")
        return """
        <!doctype html><html><head><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="\(csp(origin: origin))"><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>html,body{margin:0;padding:0;background:transparent;overflow:hidden}iframe{border:0;display:block;width:\(widthPoints)px;height:0}</style></head><body>
        <iframe id="u" title="Sponsored" referrerpolicy="no-referrer" sandbox="allow-scripts allow-same-origin allow-popups allow-popups-to-escape-sandbox" src="\(src)"></iframe>
        <script>(function(){var O=\(jsString(origin)),f=document.getElementById('u');
        function send(m){try{window.webkit.messageHandlers.swoop.postMessage(JSON.stringify(m))}catch(e){}}
        window.addEventListener('message',function(e){var m=e.data;if(e.origin!==O||e.source!==f.contentWindow||!m||typeof m.type!=='string'||m.type.indexOf('swoop:')!==0)return;
        if(m.type==='swoop:fit'){f.style.height=Math.max(0,Math.min(Number(m.h)||0,600))+'px'}
        send({type:m.type,w:Number(m.w)||0,h:Number(m.h)||0,state:m.state?String(m.state).slice(0,12):null,reason:m.reason?String(m.reason).slice(0,40):null})});
        window.swoopVisible=function(v){try{f.contentWindow.postMessage({type:'swoop:visible',v:v===true},O)}catch(e){}};})();</script></body></html>
        """
    }

    public struct Msg: Equatable { public let type: String; public let w: Int; public let h: Int; public let state: String?; public let reason: String? }

    public static func parse(_ json: String) -> Msg? {
        guard let d = json.data(using: .utf8), let o = (try? JSONSerialization.jsonObject(with: d)) as? [String: Any], let t = o["type"] as? String, t.hasPrefix("swoop:") else { return nil }
        let n = { (k: String, hi: Int) in min(max((o[k] as? Int) ?? Int((o[k] as? Double) ?? 0), 0), hi) }
        return Msg(type: t, w: n("w", 1200), h: n("h", 600), state: (o["state"] as? String), reason: (o["reason"] as? String))
    }
}
