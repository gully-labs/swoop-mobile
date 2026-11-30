# Release checklist (owner)

Nothing here has been published. Do these in order; each step names who acts.

## 0. Before any release
- [ ] Server: `REWARDED_APPS=1` on the Offers API only when rewarded clips for apps should run (gully-offerwall, default off).
- [ ] Server: an Offers feed variant for `platform=ios` that leaves out install, rating and token offers (not built; store-policy.md).
- [ ] App Spot type in app.swoopads.xyz Install shows the mobile snippets (Swoop sites lane).
- [ ] Counsel: read the unread store pages listed in store-policy.md; decide Kids/Families (today: not supported).
- [ ] Run the macOS workflow once (`.github/workflows/ios.yml`, Actions > ios > Run workflow) so the iOS UIKit/SwiftUI layer is
      compiled for the first time; fix what it finds.
- [ ] Try the sample APK on a real Android phone with a real app Spot key (testMode = false) and check one impression in the
      Spot's report.

## 1. Android: Maven Central (recommended) or GitHub Packages
- Owner: a Sonatype Central Portal account for the namespace `xyz.swoopads` (verify the domain swoopads.xyz with a DNS TXT
  record), a GPG signing key, and the Portal user token. Keys go into the build machine's Gradle properties, never into git.
- Done 2026-11-30: `android/swoop/build.gradle.kts` has the `maven-publish` + `signing` setup (coordinates
  `xyz.swoopads:swoop-android:0.1.0`, POM: MIT licence, scm, developer). A build-server script runs
  `:swoop:publishReleasePublicationToMavenLocal` into `out/m2`: AAR, `.pom`, `.module`, sources jar and an (empty) javadoc jar
  were written on the build server. Nothing was uploaded anywhere.
- Owner, exact steps: (1) central.sonatype.com > sign in > Namespaces > add `xyz.swoopads` > add the DNS TXT record it shows on
  swoopads.xyz > Verify. (2) Make a GPG key (`gpg --full-generate-key`), publish its public half
  (`gpg --keyserver keys.openpgp.org --send-keys <id>`). (3) On the build machine only, in `~/.gradle/gradle.properties`:
  `signing.keyId=<last 8 of the key id>`, `signing.password=<passphrase>`, `signing.secretKeyRingFile=<path to secring.gpg>`.
  (4) `./gradlew :swoop:publishReleasePublicationToMavenLocal -Dmaven.repo.local=out/m2` then zip the `xyz/` folder inside
  `out/m2` (with the `.asc` files and `md5`/`sha1` checksums the Portal asks for) and upload the zip in the Central Portal >
  Publish Component; press Publish (2FA). Or add the Portal's own Gradle plugin later; none is in the build today.
- Alternative without Sonatype: GitHub Packages (needs a token for every consumer: worse for a public SDK).

## 2. iOS: Swift Package tag
- The repository gully-labs/swoop-mobile must be public for apps to add it by URL (today private). Owner decides; then Claude tags `0.1.0` (SemVer tag,
  no `v`, which SwiftPM expects) after the macOS workflow is green.
- Optional later: CocoaPods trunk (owner account) and a signed XCFramework (Apple "Upcoming third-party SDK requirements" page is
  unread: check whether Swoop would need a signature).

## 3. React Native: npm
- Owner: publish `@swoopads/react-native` 0.1.0 from `react-native/` with 2FA (the `@swoopads` scope already holds `@swoopads/sdk`).
- Before: an Expo dev build that links the Android AAR and iOS package as a native module (`NativeModules.SwoopAds`), not built yet.

## 4. Unity
- Git URL install works as soon as the repo is public (`?path=unity/com.swoopads.sdk#v0.1.0`).
- Or a scoped registry (e.g. an npm-compatible registry under `com.swoopads`): owner account. Asset Store: not needed (its
  Provider Agreement is unread).
- Before: open the package in Unity 2021.3+, run the EditMode tests, make an Android and an iOS test build.

## 5. Store review notes for apps using the SDK (paste into the app's review notes)
> This app shows Swoop Ads units: banners and native ads labelled "Sponsored" with Why this ad, Hide and Report in each unit. No
> advertising identifier is read and nothing is tracked, so the app does not ask for tracking permission. [If used:] Rewarded
> clips are opt-in: the user taps an offer to watch a clip for Gully Quests points; points do not unlock app features or currency.
> [If used:] The offers screen opens only from the "Earn rewards" button and closes with one tap.
