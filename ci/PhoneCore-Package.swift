// swift-tools-version: 5.9
// Test adapter only. Exact production rule and test sources are staged by phone-ios.sh.
import PackageDescription

let package = Package(
    name: "PhoneCore",
    platforms: [.iOS(.v16)],
    products: [.library(name: "PhoneCore", targets: ["PhoneCore"])],
    targets: [
        .target(name: "PhoneCore", path: "GrapseePhone/Core"),
        .testTarget(name: "PhoneCoreTests", dependencies: ["PhoneCore"], path: "Tests")
    ]
)
