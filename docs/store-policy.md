# Store policy notes for the Swoop mobile SDKs

Read on 2026-11-29 by the SDK lane. These are notes for the owner, not legal advice; counsel and store review decide. Quotes are
from the pages as fetched that day. Anything not read is listed as **unread**.

## Pages read

| Page | Read | Notes |
|---|---|---|
| Apple App Review Guidelines, https://developer.apple.com/app-store/review/guidelines/ | 2026-11-29, whole page (two parts) | "Last Updated: October 16, 2026" |
| Apple "Privacy manifest files" (JSON of https://developer.apple.com/documentation/bundleresources/privacy-manifest-files) | 2026-11-29 | the HTML page renders by script; read through Apple's documentation JSON |
| Apple "Describing use of required reason API" (JSON) | 2026-11-29, partly | the per-category API lists and reason codes live on linked key pages, **unread** |
| Google Play Ads policy, https://support.google.com/googleplay/android-developer/answer/9857753 | 2026-11-29 | |
| Google Play Families policy, https://support.google.com/googleplay/android-developer/answer/9893335 | 2026-11-29 | the list of self-certified ads SDK versions is a separate page, **unread** |
| Apple App Tracking Transparency (JSON of developer.apple.com/documentation/apptrackingtransparency) | 2026-11-29 | overview |
| Apple SKAdNetwork (JSON of developer.apple.com/documentation/storekit/skadnetwork) | 2026-11-29 | overview |
| Google Play Spam policy, https://support.google.com/googleplay/android-developer/answer/9899034 | 2026-11-29 | only the webview/affiliate section is on that page |
| Unity Manual "Scoped registries" (docs.unity.com) | 2026-11-29 | overview only; the manifest-file page is **unread** |

**Unread** (read them before submitting): Apple "Upcoming third-party SDK requirements" (which SDKs need a signature), Apple
Developer Program License Agreement (ads clauses), Apple NSPrivacyAccessedAPIType reason-code pages, Google Play "Families
Self-Certified Ads SDK Program" requirements and SDK list, Google Play Data safety form help, Google Play policy on incentivized
installs / store listing manipulation (the URL tried answered 404, and the Spam page does not cover it), Unity Asset Store Provider Agreement and Unity's terms for
packages on a scoped registry.

## Apple App Store

What the guidelines say (quotes):
- **2.5.18**: ads only in the main app binary ("not ... in extensions, App Clips, widgets, notifications, keyboards, watchOS apps");
  ads "must be appropriate for the app's age rating, allow the user to see all information used to target them for that ad
  (without requiring the user to leave the app)"; interstitials "must clearly indicate that they are an ad ... and must provide
  easily accessible and visible close/skip buttons"; "Apps that contain ads must also include the ability for users to report any
  inappropriate or age-inappropriate ads."
- **3.2.2(x)**: apps must not force store actions (ratings, "download other apps") "in order to access functionality ... Apps may
  otherwise incentivize users to take specific actions within apps (such as by completing a level or watching an ad)."
- **3.2.2(iii)**: not allowed: "Artificially increasing the number of impressions or click-throughs of ads, as well as apps that
  are designed predominantly for the display of ads."
- **3.2.2(i)**: not allowed: "an interface for displaying third-party apps ... similar to the App Store or as a general-interest
  collection."
- **3.1.1**: unlocking features or in-game currencies needs in-app purchase; apps "may not use their own mechanisms to unlock
  content or functionality, such as ... cryptocurrencies and cryptocurrency wallets".
- **3.1.5(v)**: "Cryptocurrency apps may not offer currency for completing tasks, such as downloading other apps, encouraging other
  users to download, posting to social networks, etc."
- **5.1.2(i)**: tracking needs App Tracking Transparency permission; an app "may not require users to enable system
  functionalities (such as ... tracking) in order to ... receive monetary or other compensation".
- **1.3 / 5.1.4** (Kids Category): no third-party advertising except "in limited cases" with "publicly documented practices and
  policies for Kids Category apps that include human review of ad creatives".
- **5.6.3**: no manipulation of charts, search, reviews or referrals.

What that means for Swoop on iOS:
- **Banners and native units**: allowed. "Why this ad?" shows the reason inside the app (2.5.18 "without requiring the user to
  leave the app"); Report is in every unit (2.5.18). Only in the main app, never in extensions or widgets.
- **Rewarded video**: allowed as an incentive inside the app (3.2.2(x)), opt-in only. Points are Gully Quests points on the viewer's
  Gully ID. They must **not unlock app features or currencies** (3.1.1 needs in-app purchase for that) and must not be crypto
  (3.1.5(v)). Close is visible from the first second.
- **Offers screen**: higher risk. Offers that ask the viewer to install other apps, rate apps or follow store-related steps for a
  reward conflict with 3.2.2(x) and 5.6.3; an offers list that looks like an app store conflicts with 3.2.2(i); token or crypto
  rewards conflict with 3.1.5(v) for crypto apps. Before iOS apps get the offers screen, the Offers feed for `platform=ios` must
  leave out install, rating and token offers (not built: server work), and the App Review notes must say what the screen shows.
- **No tracking**: no IDFA, no ATT prompt (none needed because nothing tracks). Privacy manifest declares
  `NSPrivacyTracking=false`, no tracking domains, Advertising Data collected, not linked, purpose third-party advertising, and no
  required-reason API (the SDK uses no UserDefaults, file timestamps, disk space or system boot time; view time uses `Date()`).
  The app's own App Privacy label must list "Advertising Data" for the SDK.
- **Kids Category**: do not offer Swoop to Kids Category apps until Swoop publishes a Kids policy with human creative review (1.3).

Tracking frameworks (quotes):
- ATT: "Your app needs to use the App Tracking Transparency framework if it collects data about people and shares it with other
  companies to track them across apps and websites." Swoop collects no data about people for cross-app tracking, so it asks for no
  ATT permission and needs no `NSUserTrackingUsageDescription` (the page does not say this outright; it follows from that scope).
- SKAdNetwork is "A class that validates advertisement-driven app installations"; the page now points app campaigns to
  AdAttributionKit. Swoop does not run app-install campaigns, so it does not use SKAdNetwork or AdAttributionKit and asks host
  apps to add no `SKAdNetworkItems`. If install campaigns are ever added, they would need registration as an ad network first.

## Google Play

What the policies say (quotes):
- Ads policy: "Ads must not simulate or impersonate the user interface of any app feature"; "It must be clear to the user which app
  is serving each ad"; "Your app cannot force a user to click an ad or submit personal information for advertising purposes";
  "Ads may only be displayed inside of the app serving them"; interstitials "that show unexpectedly ... are not allowed" and
  "Full screen interstitial ads of all formats that are not closeable after 15 seconds are not allowed"; the rule "does not apply
  to rewarded ads which are explicitly opted-in by users"; no ads that "monetize the locked display of a device"; the advertising
  id "must only be used for advertising and user analytics".
- Families policy: ads to children only through "Google Play Families Self-Certified Ads SDKs"; no interest-based ads to children;
  no "Interstitial monetization and advertising displayed immediately upon app launch"; opt-in/rewarded ads must not be "not
  closeable after 5 seconds"; apps for children "must not transmit Android advertising identifier (AAID)".

- Spam policy, "Webviews and Affiliate Spam": apps are barred whose "primary purpose is to drive affiliate traffic to a website" or
  that provide "a webview of a website without permission from the website owner or administrator". The phase 1 renderer shows
  Swoop's own unit page (ours, so permission is given) inside a small unit, never as the app's main purpose.

What that means for Swoop on Android:
- **Banners and native units**: allowed; they are in the page flow, labelled, never full screen, never on the lock screen.
- **Rewarded video**: allowed as opt-in; Close is visible from the first second (inside the Families 5-second rule too).
- **Offers screen**: opened only from the viewer's tap, closes in one tap. Incentivized installs were not read today (404); treat
  install offers as out of scope for Play apps until that page is read.
- **No advertising id**: the SDK never reads it, so it needs no `AD_ID` permission. Data safety form for the host app: the SDK
  collects app interactions with ads (serve ids), not shared for tracking, encrypted in transit (https only).
- **Families**: Swoop is not in the Families Self-Certified Ads SDK program. Apps that target children must not use the SDK until it
  is (owner decision: apply or not).

## Unity

- Distribution: a UPM package (`com.swoopads.sdk`) through a git URL or a scoped registry (Unity Manual, scoped registries
  overview). The Asset Store is not needed; its Provider Agreement is unread.
- Store rules above apply to the exported Android/iOS game. On iOS the Swift package and its privacy manifest must be added to the
  exported Xcode project (the manifest only counts if it is in the app bundle).
- WebGL: banners use the web tag in the page around the canvas, never over the game.
