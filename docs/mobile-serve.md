# Swoop Ads: the mobile serve contract

Version 1 (2026-11-29). Every native SDK in this repository (Android, iOS, React Native, Unity) speaks exactly this contract.
It is the same contract the hosted tag's unit page (`offers.kre8.fun/widget/unit`, loaded by `swoopads.xyz/t.js` 1.1+) already
uses, so no new server route is needed for banners and native ads. Field names below are the server's
(`gully-offerwall/api/src/spots.ts`, `ads.ts`, `rewarded-video.ts`); nothing is invented.

Base address: `https://offers.kre8.fun` (the one Offers host). An SDK may take another base address only in test builds.

## 1. Who the app is

- **Site key** = the publishable key of an **app Spot** (`pk_…`, made in app.swoopads.xyz > Install > App). It is public: it is
  shipped inside the app. It credits the Spot owner with the creator share of what the units show.
- The **secret** (`sk_…`) never goes into an app. The SDKs refuse a value that looks like one.
- App Spots need no origin proof (only web Spots do), so a key from an app Spot is credited as soon as it exists and is on.

## 2. Ask for one unit

```
GET {base}/v1/ads/feed?placement={slot}&page={screen}&offers=0&n=1&spot={siteKey}[&creator=…][&content=…][&topic=…]
Accept: application/json
User-Agent: SwoopSDK/{version} ({platform} {osVersion}; {appId})
```

| Field | Rule |
|---|---|
| `placement` | slot name, `[a-z0-9_]{2,32}`. Banners and native units use `home_feed` unless the Spot owner picked another on-site slot. |
| `page` | the **screen name** the host app gives, `[a-z0-9][a-z0-9_-]{0,31}`. Required. The server refuses money and sign-in pages too. |
| `offers` | always `0` for ad units (offers have their own screen, section 7). |
| `n` | always `1`. |
| `spot` | the site key. |
| `creator`, `content`, `topic` | optional, at most 128 chars, only what the host app chooses to pass. |

Answer (HTTP 200):

```json
{ "placement": "home_feed", "reason": null,
  "items": [ { "kind": "ad", "id": "srv_…", "label": "Sponsored", "badge": null, "title": "…", "body": "…", "cta": "…",
               "imageUrl": "https://…", "href": "https://offers.kre8.fun/v1/ads/click/srv_…", "advertiser": "…",
               "whyLabel": "Why this ad?", "why": "…",
               "beacons": { "events": "https://…/v1/ads/events", "hide": "https://…/v1/ads/hide",
                            "report": "https://…/v1/ads/report", "minVisibleMs": 1000 },
               "raw": { "house": false, "type": "banner", "…": "…" } } ] }
```

An empty `items` comes with a `reason` (`no_fill`, `no_ads_page`, `member`, `ad_free`, `bot`, `rate`, `creator_off`, `ads_disabled`,
`unknown_placement`, …). Any non-200, a network error or a malformed body = **no unit**. The SDK never retries in a loop.

**The same device must send every request for one serve.** The server ties a serve to a daily viewer hash of IP + user agent and
refuses an impression from another viewer. So the SDK sends the serve request and its beacons itself, from the device, with one
fixed `User-Agent`. The user agent must not contain `bot`, `okhttp/0-2.x`, `httpclient` or the other words in the server's bot list.

## 3. Draw it: exact size or nothing

- Kinds and sizes (dp on Android, points on iOS, the same list as the web tag):
  - `banner`: 320x50, 320x100, 300x250, 468x60, 728x90, 600x200, 970x250, 1200x400
  - `native`: 480x160, 320x140 (the host may draw the data in its own layout instead, section 4)
- A banner takes the biggest listed size that fits the width the host gives it (or the one size the host asked for).
- The image is drawn only when it **fits that size exactly**: same shape (aspect within 1 %) and at least as many pixels as the size
  in dp/points. Anything else (no image, wrong shape, too small, slow over 4 s, failed load) = no unit.
- **Collapse**: until a unit fits, the view has height 0 and takes no space. An empty unit stays at height 0. An open banner is
  the creative at its exact size plus its label row (48 dp on Android, 44 pt on iOS) under it, so the 44/48 tall buttons never cover
  the creative.
- **No layout shift**: a unit opens only while it is off screen, and closes the same way. Only the viewer's own Hide closes one in view.
- **Phones**: at most one open unit within one screen height of another.
- Every unit carries its label and two buttons, always visible, at least 44 pt / 48 dp tall:
  - label `Sponsored` (paid), or `From Gully Labs` when `raw.house` is true; a Grow boost also shows `Promoted`
  - **Hide** and **Report** (reasons: misleading, scam, offensive, sexual, illegal, wrong_label, too_loud, other) and **Why this ad?**
    (shows `why`, at most 300 chars)
- No overlays, pop-ups, interstitials, sticky or floating units, sound, autoplay with sound, or forced waits. Text is drawn as plain
  text (never HTML).

## 4. Native ads (the host's own layout)

The SDK hands over `title`, `body`, `cta`, `advertiser`, `imageUrl`, `label`, `why`. The host must place the SDK's **choices row**
(label + Why + Hide + Report) inside the ad's view. An impression is only sent while that row is attached and visible: no label, no
count.

## 5. Beacons

| When | Request | Body |
|---|---|---|
| **Impression**: at least **50 % of the unit's area on screen for `minVisibleMs` without a break** (minimum 1000 ms; video and audio 2000 ms), app in the foreground, screen on. Once per serve. | `POST beacons.events` | `{"serve":"srv_…","kind":"impression","visibleMs":1000}` |
| **Click**: the viewer taps the unit or its call to action | open `href` in the system browser (the server counts the click and sends a 302 to the advertiser). Never inside the app's own web view. | none |
| **Hide** | `POST beacons.hide` | `{"serve":"srv_…"}` (the unit closes at once) |
| **Report** | `POST beacons.report` | `{"serve":"srv_…","reason":"scam","details":""}` (also hides) |
| More to say | open `https://swoopads.xyz/report/?serve={id}` in the system browser | none |

All bodies are `Content-Type: application/json`. A beacon that fails is dropped (never stored, never resent later).

## 6. Frequency, privacy, screens without ads

- **Frequency**: one request per `load()`. The same view asks again at most once a minute. A serve id is shown once per app run.
  The server has its own caps on top (`rate`, per content, per day).
- **Never on money or sign-in screens.** The host app passes the screen name with every load; a name that matches the money words
  (checkout, cart, pay, payment, buy, sell, swap, trade, claim, mint, bridge, withdraw, deposit, send, wallet, launch, lock, stake,
  confirm, approve) or the sign-in words (login, signin, signup, register, auth, oauth, password, reset, 2fa, mfa, verify, connect,
  consent, recover, settings, onboard, welcome) gets no unit, and so does any screen the host marks `noAds`. The server checks the
  same words again.
- **No device advertising id** (no IDFA, no Google advertising id, no AppSet id), no App Tracking Transparency prompt, no
  fingerprinting, no cookies, no local storage of any kind, no third-party SDKs, no location. The only identifiers that leave the
  device are the serve id and what any request carries (IP address and user agent). Swoop matches the screen, never the person.
- **Permissions**: Android needs only `INTERNET`. iOS needs none.

## 7. Offers screen

`{base}/widget/frame?placement={siteKey}&platform={android|ios|unity}` opened full screen by the viewer's own tap (a button labelled
for what it is, e.g. "Earn rewards"). Hardened web view: JavaScript on (the screen needs it), no file or content access, no mixed
content, no JavaScript bridge, no third-party cookies, Safe Browsing on where the platform has it, navigation kept to the Offers
host; any other link opens in the system browser. Closing it is always one tap. Store rules: see `store-policy.md`.

## 8. Rewarded video (opt-in only)

Only for apps that sign their users in with Gully ID (the reward is Gully Quests points on the viewer's Gully ID; points, never
tokens or money). The viewer taps an offer ("Watch a 15 s clip for 20 points"); nothing in the app may require it.

1. `GET {base}/v1/rewarded/offers?surface=apps` (bearer = the viewer's Gully ID token) → `{ offers: [{ id, sponsor:{name,icon},
   seconds, points, vastUrl }], capLeftToday }`
2. On the tap: `POST {base}/v1/rewarded/{offerId}/start` → `{ serve: "rws_…", vastUrl }`
3. `GET vastUrl` (VAST 4.2): play the first `MediaFile` (`video/mp4` preferred), full screen, starting muted, with a visible
   close button from the first second. Count only the milliseconds the clip plays 100 % on screen with the app in the foreground.
4. At the end: `POST {base}/v1/rewarded/serve/{serve}/complete` `{"inViewMs": <ms>}` → `{ points }`, or an error with a plain
   message (`not_watched`, `daily_cap`, `sponsor_cap`, `expired`). Closing early = no points and no penalty.

Caps (server): 3 clips a day per person, 1 per sponsor a day. The `apps` surface is behind the server flag `REWARDED_APPS`
(gully-offerwall, default off); until it is on, step 1 answers `400` and the SDK shows nothing.

## 9. Test mode

`testMode = true`: no network at all. Banners draw a built-in grey card at the chosen size labelled `Test ad · Swoop`, native ads
return fixed test text, impressions and clicks are logged to the console only. Use it in development and in store review builds
if the reviewer needs to see a unit (say so in the review notes).

## 10. Two renderers, one API (phase 1 and phase 2)

- **Phase 1, default (`render = WEB` / `.web` / `'web'`)**: the SDK loads the hosted unit page `{base}/widget/unit?id=app&aw=…&unit=
  banner|native|text&size=…&page={screen}&slot=…&spot={siteKey}#loc=/{screen}` inside a small local wrapper page (base
  `https://swoopads.xyz/`, which every Spot allows to frame units) in a hardened web view. The unit page draws the card, its label,
  Why / Hide / Report, picks the exact size and posts the view. The wrapper forwards the page's `swoop:fit`, `swoop:state` messages
  (from the unit page's origin only) and passes `swoop:visible` back. The native side keeps sections 3 and 6: no-ads screens are
  refused before anything loads, the view is 0 tall until `swoop:fit`, it opens only below the screen, and `swoop:visible` is true
  only while half of the unit is on screen with the app in front, so the page's view timer runs only then. Clicks and the report
  page leave for the system browser. A "native-style card" is `unit = native` on the same view.
- **Phase 2 (`render = NATIVE`)**: the SDK reads `/v1/ads/feed` itself and draws the card (sections 2 to 5). Apps change nothing but
  the option; the default flips when phase 2 ships.
- Unity has no built-in web view: its UGUI renderer (phase 2 style, C#) is the only one; Android/iOS bridges are used for the
  offers screen and rewarded video.
