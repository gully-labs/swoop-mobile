// swift-tools-version:5.9
// Swoop Ads iOS SDK. Package.swift sits at the repository root so apps can add it by git URL + tag.
import PackageDescription

let package = Package(
    name: "SwoopAds",
    platforms: [.iOS(.v15), .macOS(.v12)],
    products: [.library(name: "SwoopAds", targets: ["SwoopAds"])],
    targets: [
        .target(name: "SwoopAds", path: "Sources/SwoopAds", resources: [.copy("Resources/PrivacyInfo.xcprivacy")]),
        .testTarget(name: "SwoopAdsTests", dependencies: ["SwoopAds"], path: "Tests/SwoopAdsTests"),
    ]
)
