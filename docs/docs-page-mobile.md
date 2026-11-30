# Mobile apps (text for docs.swoopads.xyz/mobile/)

> 2026-11-30: the live source of the page is gully-offerwall `sites/swoop/hosts/docs/units.mjs` (`mobile`), PR #200. This file is the
> first draft and is kept for reference; change the page there.

> Not published yet. The packages below are built and tested in our repository but are not on Maven Central, Swift Package
> tags, npm or a Unity registry. The install lines will work once they are.

Show Swoop units in your phone app or game with native code: no web view for banners and native ads, no device advertising id,
nothing stored on the phone, only the INTERNET permission on Android and no permission on iOS.

## 1. Make an app Spot

app.swoopads.xyz > Install > App. Copy the **site key** (`pk_…`). It is public and goes in your app. Never put the secret key
(`sk_…`) in an app: the SDKs refuse it.

## 2. Install

| Platform | Install (not published yet) |
|---|---|
| Android (Kotlin/Java, minSdk 24) | `implementation("xyz.swoopads:swoop-android:0.1.0")` |
| iOS (Swift, iOS 15+) | Xcode > Add Package > `https://github.com/gully-labs/swoop-mobile` > version `0.1.0` > SwoopAds |
| React Native / Expo | `npm install @swoopads/react-native` |
| Unity 2021.3+ | Package Manager > Add package from git URL > `https://github.com/gully-labs/swoop-mobile.git?path=unity/com.swoopads.sdk#v0.1.0` |

## 3. Start it once

```kotlin
// Android: Application.onCreate
Swoop.init(this, "pk_your_site_key")
```
```swift
// iOS: at launch
try Swoop.start(siteKey: "pk_your_site_key")
```
```ts
// React Native
Swoop.init({ siteKey: 'pk_your_site_key' })
```
```csharp
// Unity
SwoopAds.Swoop.Init("pk_your_site_key");
```

Use test mode while you build (`SwoopOptions(testMode = true)` / `SwoopOptions(testMode: true)` / `testMode: true`): no network,
a grey "Test ad" unit, nothing counted.

## 4. A banner

```kotlin
val banner = SwoopBanner(context).apply { size = AdSize.BANNER_320x50 }
container.addView(banner)
banner.load(screen = "feed")
```
```swift
// UIKit
let banner = SwoopBannerView(); banner.size = .banner320x50; stack.addArrangedSubview(banner); banner.load(screen: "feed")
// SwiftUI
SwoopBanner(screen: "feed", size: .banner320x50)
```
```tsx
<SwoopBanner screen="feed" size={{ width: 320, height: 50 }} />
```

How a unit behaves (the same on every platform):
- It takes no space until an ad that fits its size **exactly** has loaded. No fitting ad = nothing, never a gap.
- It opens only while it is below the screen, so nothing your user is looking at moves.
- On phones, at most one unit within one screen.
- It always shows **Sponsored** (or **From Gully Labs** for our own messages), **Why this ad?**, **Hide** and **Report**.
- A view counts after half of it was on screen for one second (two for video), with your app in front.
- A tap opens the advertiser in the browser, never inside your app.

## 5. Screens without ads

Give every load the **screen name**. Money and sign-in screens never get a unit (checkout, cart, pay, buy, sell, swap, trade, claim,
mint, bridge, withdraw, deposit, send, wallet, launch, lock, stake, confirm, approve, login, sign-in, sign-up, register, password,
verify, settings, onboarding, welcome). Mark any other screen with `noAds = true`, for example a form or a kids' area.

## 6. Native ads

Draw the title, text, picture and button in your own layout, and add the Swoop label row (`SwoopChoicesView`) inside it. A view
is only counted while that row is on screen.

## 7. Offers screen

`Swoop.openOffers(context)` (Android), `SwoopOffersViewController.present(from:)` (iOS), `Swoop.openOffers()` (React Native,
Unity). Open it only from a button your user taps that says what it opens, for example "Earn rewards". It closes in one tap.

## 8. Rewarded video (opt-in)

For apps that sign their users in with **Gully ID**. List clips with `SwoopRewarded.offers(token)`, show a row like
"Watch a 15 s clip for 20 points", and play it only after the tap. Points go to the user's Gully ID (Gully Quests points), never
tokens or money, and must not unlock features you would otherwise sell. Closing early gives no points and no penalty.
Up to 3 clips a day per person.

## 9. Privacy

No advertising id (IDFA, Google advertising id), no App Tracking Transparency prompt, no cookies, no storage, no location, no
third-party code. What leaves the phone: which unit was shown, seen, tapped, hidden or reported, plus what any request carries
(IP address, user agent). iOS: the SDK ships its privacy manifest; list "Advertising Data, not linked, not used for tracking" in
your App Privacy answers. Google Play: list "App interactions" (ads) in the Data safety form, not shared for tracking.

## 10. Store review

App Store and Google Play rules on ads, rewards and offers are summed up in our store notes. Kids apps (App Store Kids Category,
Google Play apps for children): do not use Swoop yet.
