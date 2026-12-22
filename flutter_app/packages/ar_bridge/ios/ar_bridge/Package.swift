// swift-tools-version: 5.9

import PackageDescription

let package = Package(
    name: "ar_bridge",
    platforms: [
        // ADR-009: iOS 17+.
        .iOS("17.0")
    ],
    products: [
        .library(name: "ar-bridge", targets: ["ar_bridge"])
    ],
    dependencies: [
        .package(name: "FlutterFramework", path: "../FlutterFramework")
    ],
    targets: [
        .target(
            name: "ar_bridge",
            dependencies: [
                .product(name: "FlutterFramework", package: "FlutterFramework")
            ],
            resources: [
                .process("PrivacyInfo.xcprivacy")
            ]
        ),
        // Run in the simulator: README.md, "Checks".
        .testTarget(
            name: "ar_bridgeTests",
            dependencies: ["ar_bridge"]
        ),
    ]
)
