# swoop-mobile

Native Swoop Ads SDKs for phone apps and games. **Not published.** MIT.

Phase 1 (default): units come from the hosted unit page in a hardened web view, wrapped by native rules (no-ads screens, exact
size or nothing, opens off screen, view counted only while half on screen). Phase 2: the same API draws units natively
(`render = NATIVE`). See docs/mobile-serve.md section 10. The web-view wrapper page is local: it frames the unit page's origin and
loads no remote script (its own policy is `default-src 'none'; frame-src <unit origin>`), so there is no script to pin with a hash.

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
