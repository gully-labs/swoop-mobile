// Swoop Ads for Unity. NOT RUN in Unity here (no Unity licence or editor on the build machines): written against the public
// UnityEngine API (UnityWebRequest, JsonUtility, UGUI). The rules and contract match docs/mobile-serve.md and the tested
// Android/iOS/React Native cores.
using System;
using System.Collections;
using System.Collections.Generic;
using System.Text;
using System.Text.RegularExpressions;
using UnityEngine;
using UnityEngine.Networking;

namespace SwoopAds
{
    [Serializable] public struct AdSize { public int width, height; public AdSize(int w, int h) { width = w; height = h; } public override string ToString() => width + "x" + height; }

    public static class Rules
    {
        public static readonly AdSize[] BannerSizes = { new AdSize(1200, 400), new AdSize(970, 250), new AdSize(728, 90), new AdSize(600, 200), new AdSize(468, 60), new AdSize(320, 100), new AdSize(320, 50), new AdSize(300, 250) };
        static Regex Words(string w) => new Regex("(^|[/#_.-])(" + w + ")($|[/?_.-])", RegexOptions.IgnoreCase);
        static readonly Regex Money = Words("checkout|cart|pay|payment|payments|buy|sell|swap|trade|claim|claims|mint|bridge|withdraw|deposit|send|wallet|launch|lock|stake|confirm|approve|shop|store|purchase");
        static readonly Regex SignIn = Words("login|log-in|signin|sign-in|signup|sign-up|register|auth|oauth|password|reset|2fa|mfa|verify|connect|consent|recover|settings|onboard|welcome");
        public static readonly string[][] ReportReasons = { new[] { "misleading", "Misleading" }, new[] { "scam", "Looks like a scam" }, new[] { "offensive", "Offensive" }, new[] { "sexual", "Sexual" }, new[] { "illegal", "Illegal" }, new[] { "wrong_label", "Wrong label" }, new[] { "too_loud", "Too loud" }, new[] { "other", "Something else" } };

        public static bool IsSiteKey(string s) => Regex.IsMatch(s ?? "", "^pk_[A-Za-z0-9_-]{6,80}$");
        public static bool LooksSecret(string s) => Regex.IsMatch(s ?? "", "sk_[A-Za-z0-9_-]{10,}");
        public static string ScreenSlug(string s) { var t = (s ?? "").Trim().ToLowerInvariant(); return Regex.IsMatch(t, "^[a-z0-9][a-z0-9_-]{0,31}$") ? t : null; }
        /// Why this screen may not carry an ad (games: also store/shop/purchase screens), or null.
        public static string Refusal(string screen, bool noAds)
        {
            if (noAds) return "no_ads_screen";
            var s = ScreenSlug(screen);
            if (s == null) return "bad_screen";
            if (Money.IsMatch("/" + s)) return "money_page";
            if (SignIn.IsMatch("/" + s)) return "sign_in_page";
            return null;
        }
        public static List<AdSize> Sizes(float availablePoints, AdSize? want)
        {
            var r = new List<AdSize>();
            foreach (var s in BannerSizes) if ((want == null || (want.Value.width == s.width && want.Value.height == s.height)) && s.width <= availablePoints) r.Add(s);
            return r;
        }
        public static bool FitsExactly(int pxW, int pxH, AdSize s, float scale)
        {
            if (pxW <= 0 || pxH <= 0) return false;
            double want = (double)s.width / s.height, got = (double)pxW / pxH;
            return pxW >= s.width * scale - 0.5 && Math.Abs(got - want) <= 0.01 * want;
        }
        public static string Label(bool house) => house ? "From Gully Labs" : "Sponsored";
    }

    [Serializable] class FeedBeacons { public string events, hide, report; public int minVisibleMs; }
    [Serializable] class FeedRaw { public bool house; }
    [Serializable] class FeedItem { public string kind, id, badge, title, body, cta, imageUrl, href, advertiser, why; public FeedBeacons beacons; public FeedRaw raw; }
    [Serializable] class FeedBody { public string reason; public FeedItem[] items; }

    public class AdCard
    {
        public string Id, Label, Title, Body, Cta, ImageUrl, Href, Advertiser, Why, Events, Hide, Report;
        public bool Promoted, House;
        public int MinVisibleMs;
    }

    public static class Contract
    {
        public const string DefaultBase = "https://offers.kre8.fun";
        static string Host(string u) { var m = Regex.Match(u ?? "", "^https://([^/?#:]+)", RegexOptions.IgnoreCase); return m.Success ? m.Groups[1].Value.ToLowerInvariant() : null; }
        public static string Safe(string u, string baseUrl, bool sameHost) { var h = Host(u); if (h == null) return null; if (sameHost && h != Host(baseUrl)) return null; return u; }

        public static string FeedUrl(string baseUrl, string siteKey, string slot, string screen) =>
            baseUrl.TrimEnd('/') + "/v1/ads/feed?placement=" + UnityWebRequest.EscapeURL(slot) + "&page=" + UnityWebRequest.EscapeURL(screen) + "&offers=0&n=1&spot=" + UnityWebRequest.EscapeURL(siteKey);

        public static AdCard Parse(string json, string baseUrl, out string reason)
        {
            FeedBody b;
            try { b = JsonUtility.FromJson<FeedBody>(json); } catch { reason = "bad_body"; return null; }
            reason = string.IsNullOrEmpty(b?.reason) ? "no_fill" : b.reason;
            if (b?.items == null) return null;
            foreach (var c in b.items)
            {
                if (c == null || c.kind != "ad" || c.id == null || !Regex.IsMatch(c.id, "^srv_[A-Za-z0-9_-]{6,64}$") || c.beacons == null) continue;
                var ev = Safe(c.beacons.events, baseUrl, true); var hi = Safe(c.beacons.hide, baseUrl, true); var re = Safe(c.beacons.report, baseUrl, true); var href = Safe(c.href, baseUrl, false);
                if (ev == null || hi == null || re == null || href == null) continue;
                bool house = c.raw != null && c.raw.house;
                reason = null;
                return new AdCard { Id = c.id, Label = Rules.Label(house), Promoted = c.badge == "Promoted", Title = Cut(c.title, 120), Body = Cut(c.body, 300), Cta = Cut(c.cta, 40),
                    ImageUrl = Safe(c.imageUrl, baseUrl, false), Href = href, Advertiser = string.IsNullOrEmpty(c.advertiser) ? null : Cut(c.advertiser, 80),
                    Why = string.IsNullOrEmpty(c.why) ? "It matches this screen." : Cut(c.why, 300), Events = ev, Hide = hi, Report = re, MinVisibleMs = Math.Max(1000, c.beacons.minVisibleMs), House = house };
            }
            return null;
        }
        static string Cut(string s, int n) => s == null ? "" : (s.Length > n ? s.Substring(0, n) : s);
        public static string ImpressionBody(string serve, int ms) => "{\"serve\":\"" + serve + "\",\"kind\":\"impression\",\"visibleMs\":" + ms + "}";
        public static string HideBody(string serve) => "{\"serve\":\"" + serve + "\"}";
        public static string ReportBody(string serve, string reason) => "{\"serve\":\"" + serve + "\",\"reason\":\"" + reason + "\",\"details\":\"\"}";
        public static string ReportPage(string serve) => "https://swoopads.xyz/report/?serve=" + UnityWebRequest.EscapeURL(serve);
    }

    /// Half on screen for the minimum time without a break, app in front. True once.
    public class Viewability
    {
        readonly int minMs; double since = -1; public bool Fired { get; private set; }
        public Viewability(int minMs) { this.minMs = minMs; }
        public bool Sample(double fraction, bool foreground, double nowMs)
        {
            if (Fired) return false;
            if (!foreground || fraction < 0.5) { since = -1; return false; }
            if (since < 0) since = nowMs;
            if (nowMs - since >= minMs) { Fired = true; return true; }
            return false;
        }
    }

    /// Entry point. `Swoop.Init("pk_…")` once. No device ad id, no PlayerPrefs, no storage.
    public class Swoop : MonoBehaviour
    {
        public const string Version = "0.1.0";
        public static string SiteKey { get; private set; } = "";
        public static string BaseUrl { get; private set; } = Contract.DefaultBase;
        public static string Slot { get; private set; } = "home_feed";
        public static bool TestMode { get; private set; }
        static Swoop runner;
        static readonly Dictionary<string, double> lastLoad = new Dictionary<string, double>();
        static readonly HashSet<string> seen = new HashSet<string>();
        static string UserAgent => "SwoopSDK/" + Version + " (Unity " + Application.platform + "; " + Regex.Replace(Application.identifier ?? "game", "[^A-Za-z0-9._]", "") + ")";

        public static void Init(string siteKey, bool testMode = false, string slot = "home_feed", string baseUrl = Contract.DefaultBase)
        {
            if (Rules.LooksSecret(siteKey)) throw new ArgumentException("Swoop: that is a secret key (sk_…). Games ship only the public site key (pk_…).");
            if (!Rules.IsSiteKey(siteKey) && !testMode) throw new ArgumentException("Swoop: the site key must look like pk_…");
            SiteKey = siteKey; TestMode = testMode; Slot = slot; BaseUrl = baseUrl;
            if (runner == null) { var go = new GameObject("SwoopAds"); DontDestroyOnLoad(go); runner = go.AddComponent<Swoop>(); }
        }

        internal static double NowMs => Time.realtimeSinceStartupAsDouble * 1000;
        internal static bool MayLoad(string key) { if (lastLoad.TryGetValue(key, out var t) && NowMs - t < 60000) return false; lastLoad[key] = NowMs; return true; }
        internal static void Run(IEnumerator e) => runner.StartCoroutine(e);

        internal static IEnumerator Get(string url, Action<UnityWebRequest> done, bool texture = false)
        {
            using (var r = texture ? UnityWebRequestTexture.GetTexture(url, true) : UnityWebRequest.Get(url))
            {
                r.SetRequestHeader("User-Agent", UserAgent); r.SetRequestHeader("Accept", "application/json");
                r.timeout = 4; r.redirectLimit = texture ? 3 : 0;
                yield return r.SendWebRequest();
                done(r);
            }
        }

        internal static void Beacon(string url, string body)
        {
            if (TestMode) { Debug.Log("[Swoop] test beacon " + url); return; }
            Run(PostRoutine(url, body));
        }
        static IEnumerator PostRoutine(string url, string body)
        {
            using (var r = new UnityWebRequest(url, "POST"))
            {
                r.uploadHandler = new UploadHandlerRaw(Encoding.UTF8.GetBytes(body)); r.downloadHandler = new DownloadHandlerBuffer();
                r.SetRequestHeader("Content-Type", "application/json"); r.SetRequestHeader("User-Agent", UserAgent); r.timeout = 4;
                yield return r.SendWebRequest(); // a failure is dropped, never stored
            }
        }

        /// One card for `screen`, or null.
        public static void LoadCard(string screen, bool noAds, Action<AdCard> done)
        {
            if (string.IsNullOrEmpty(SiteKey) || Rules.Refusal(screen, noAds) != null) { done(null); return; }
            if (TestMode) { done(new AdCard { Id = "srv_test_" + DateTime.UtcNow.Ticks, Label = "Sponsored", Title = "Test ad", Body = "Swoop test mode: this is not a real ad.", Cta = "Open", Href = "https://swoopads.xyz/", Why = "Test mode.", Events = BaseUrl + "/v1/ads/events", Hide = BaseUrl + "/v1/ads/hide", Report = BaseUrl + "/v1/ads/report", MinVisibleMs = 1000 }); return; }
            Run(Get(Contract.FeedUrl(BaseUrl, SiteKey, Slot, Rules.ScreenSlug(screen)), r =>
            {
                if (r.result != UnityWebRequest.Result.Success || r.responseCode != 200) { done(null); return; }
                var c = Contract.Parse(r.downloadHandler.text, BaseUrl, out _);
                done(c != null && seen.Add(c.Id) ? c : null);
            }));
        }

        internal static void OpenExternal(string url) { if (TestMode) Debug.Log("[Swoop] test open " + url); else Application.OpenURL(url); }

        /// Offers screen: the native Swoop SDK on Android/iOS, a new tab on WebGL. Only from the player's own tap.
        public static void OpenOffers() => NativeBridge.OpenOffers(SiteKey, BaseUrl);

        /// Opt-in rewarded clip (needs the player's Gully ID token and the native SDK). Callback: points (or -1) and a message.
        public static void ShowRewarded(string gullyIdToken, string offerId, int seconds, Action<int, string> done) => NativeBridge.ShowRewarded(gullyIdToken, offerId, seconds, done);
    }
}
