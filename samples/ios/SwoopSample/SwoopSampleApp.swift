// iOS sample (SwiftUI). NOT BUILT here (no Mac). Test mode by default: no network, a grey "Test ad" unit, nothing counted.
// Put your app Spot key in siteKey and set testMode to false to see real units.
// The banner sits below the first screen on purpose: units open only while off screen, so nothing you see ever moves.
import SwiftUI
import SwoopAds

@main
struct SwoopSampleApp: App {
    init() {
        do { try Swoop.start(siteKey: "pk_sample_test", options: SwoopOptions(testMode: true, logging: true)) } catch { print("Swoop did not start: \(error)") }
    }
    var body: some Scene { WindowGroup { Feed() } }
}

struct Feed: View {
    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text("Swoop \(Swoop.version) sample. Scroll down for the banner.")
                    Button("Earn rewards (offers screen)") {
                        // only from the viewer's own tap, on a button that says what it opens
                        let scenes = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }
                        if let top = scenes.first?.windows.first(where: { $0.isKeyWindow })?.rootViewController {
                            SwoopOffersViewController.present(from: top)
                        }
                    }
                    ForEach(0..<40, id: \.self) { i in Text("Screen content \(i)") }
                    SwoopBanner(screen: "feed", size: .banner320x50)
                    ForEach(0..<20, id: \.self) { i in Text("More content \(i)") }
                    NavigationLink("Checkout (never shows a unit)") { Checkout() }
                }.padding()
            }.navigationTitle("Feed")
        }
    }
}

/// A money screen: the SDK refuses the screen name before anything loads, so this banner stays at height 0.
struct Checkout: View {
    var body: some View {
        VStack { Text("Pay"); SwoopBanner(screen: "checkout", size: .banner320x50) }.navigationTitle("Checkout")
    }
}
