<!-- gully-header:start (generated: gully-labs/.github brand/readme, do not edit by hand) -->
<a href="https://swoopads.xyz">
  <picture>
    <source media="(prefers-color-scheme: dark) and (max-width: 600px)" srcset="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/banners/swoop-mobile-dark-narrow.svg">
    <source media="(max-width: 600px)" srcset="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/banners/swoop-mobile-light-narrow.svg">
    <source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/banners/swoop-mobile-dark.svg">
    <img alt="Swoop Ads: swoop-mobile. Swoop Ads in phone apps and games. Native SDKs for Android, iOS, React Native and Unity. Not published yet: build from a checkout." src="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/banners/swoop-mobile-light.svg" width="100%">
  </picture>
</a>

<p align="center">
  <a href="https://swoopads.xyz"><picture><source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/site-dark.svg"><img alt="Website: swoopads.xyz" src="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/site-light.svg" height="40"></picture></a>
  <a href="https://docs.swoopads.xyz/mobile/"><picture><source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/docs-mobile-dark.svg"><img alt="Swoop Ads mobile docs" src="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/docs-mobile-light.svg" height="40"></picture></a>
  <a href="https://app.swoopads.xyz"><picture><source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/app-dark.svg"><img alt="Open the Swoop Ads app" src="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/app-light.svg" height="40"></picture></a>
  <a href="https://t.me/SwoopAdsBot"><picture><source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/bot-dark.svg"><img alt="Swoop Ads bot on Telegram" src="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/bot-light.svg" height="40"></picture></a>
  <a href="https://github.com/gully-labs/swoop-mobile"><picture><source media="(prefers-color-scheme: dark)" srcset="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/github-dark.svg"><img alt="swoop-mobile on GitHub" src="https://raw.githubusercontent.com/gully-labs/.github/main/brand/readme/buttons/swoop/github-light.svg" height="40"></picture></a>
</p>
<p align="center">
  <a href="https://github.com/gully-labs/swoop-mobile/blob/HEAD/LICENSE"><img alt="Licence" src="https://img.shields.io/github/license/gully-labs/swoop-mobile?color=FF5A36"></a>
</p>

**What it is:** Native Swoop Ads SDKs for phone apps and games: Kotlin, Swift, React Native and Unity. **Not published** to any registry yet. MIT.  
**Install:** `git clone https://github.com/gully-labs/swoop-mobile && cd swoop-mobile/android`  
**First call:** `gradle test :sample:assembleDebug`: builds the Android library and sample app (Gradle 8+, JDK 17)

---
<!-- gully-header:end -->

# swoop-mobile

Native Swoop Ads SDKs for phone apps and games. **Not published.** MIT.

Phase 1 (default): units come from the hosted unit page in a hardened web view, wrapped by native rules (no-ads screens, exact
size or nothing, opens off screen, view counted only while half on screen). Phase 2: the same API draws units natively
(`render = NATIVE`). See docs/mobile-serve.md section 10. The web-view wrapper page is local: it frames the unit page's origin and
loads no remote script (its own policy is `default-src 'none'; frame-src <unit origin>`), so there is no script to pin with a hash.

## Quick start

Nothing is on a package registry yet. Today you can build the Android library and its sample app from a checkout:

```sh
git clone https://github.com/gully-labs/swoop-mobile && cd swoop-mobile/android
gradle test :sample:assembleDebug   # Gradle 8+, JDK 17 and the Android SDK (no wrapper in the repo yet)
```

iOS: add `https://github.com/gully-labs/swoop-mobile` in Xcode with Swift Package Manager (branch `main`); the UIKit/SwiftUI layer has not been compiled on a Mac yet. Integration guide: [docs.swoopads.xyz/mobile](https://docs.swoopads.xyz/mobile/?utm_source=github&utm_medium=readme&utm_campaign=swoop-mobile) · Swoop Ads: [swoopads.xyz](https://swoopads.xyz/?utm_source=github&utm_medium=readme&utm_campaign=swoop-mobile). Star the repo to follow the first release.

| Folder | What | State (2026-11-29) |
|---|---|---|
| `docs/mobile-serve.md` | The serve contract every SDK follows (request, beacons, rules) | written |
| `android/` | Kotlin library `xyz.swoopads.sdk` (minSdk 24, no dependencies, INTERNET only) + sample app | built and unit-tested on a Linux build server: 22 tests, AAR, sample APK, Maven-local files (POM, sources jar); never run on a phone |
| `Package.swift`, `Sources/`, `Tests/` | Swift package `SwoopAds` (iOS 15+): Foundation core + UIKit/SwiftUI views + privacy manifest | core built and tested on Linux (swift docker); UIKit/SwiftUI layer **not compiled** (no Mac): `.github/workflows/ios.yml` |
| `react-native/` | `@swoopads/react-native`: web-view units (with `react-native-webview`), pure-JS units (Expo Go), native module hook | core tested with vitest; components typechecked against React Native 0.81 through the Expo sample; not run in an app |
| `unity/com.swoopads.sdk` | UPM package: UGUI banner, native bridges (Android AAR, iOS .mm), WebGL jslib | **untested** (no Unity) |
| `samples/ios` | SwiftUI sample app (XcodeGen `project.yml`) | **not built** (no Mac) |
| `samples/expo` | Expo sample app (`App.tsx`) | typechecked on a build server against the real React Native types; not run on a phone |
| `unity/com.swoopads.sdk/Samples~/Basic` | Unity sample script (import from the Package Manager) | **not run** (no Unity) |
| `docs/store-policy.md` | App Store / Google Play / Unity notes with the pages read | written |
| `docs/docs-page-mobile.md` | Text for docs.swoopads.xyz/mobile/ | written |
| `docs/RELEASE-CHECKLIST.md` | Owner steps to publish | written |

Why its own repository: SwiftPM needs `Package.swift` at the repository root to be added by URL, and Gradle/Unity trees do not fit
the npm workspace of gully-labs/sdk (which keeps `@swoopads/sdk` and the old `swoop-webview` samples).
