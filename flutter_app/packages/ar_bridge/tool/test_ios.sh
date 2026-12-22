#!/usr/bin/env bash
# Runs the Swift tests of the plugin in an iOS simulator (macOS only).
# Usage: tool/test_ios.sh ["iPhone 17"]. Run `flutter build ios --debug --simulator` in flutter_app/ first:
# it generates the FlutterFramework package that Package.swift expects next to the plugin.
set -euo pipefail

simulator="${1:-iPhone 17}"
plugin="$(cd "$(dirname "$0")/.." && pwd -P)"
app="$(cd "$plugin/../.." && pwd -P)"
flutter_root="$(sed -n 's/^FLUTTER_ROOT=//p' "$app/ios/Flutter/Generated.xcconfig")"
engine="$flutter_root/bin/cache/artifacts/engine/ios/Flutter.xcframework/ios-arm64_x86_64-simulator"

# SwiftPM runs only the tests of the root package, so the plugin is opened as one from the build folder.
work="$app/build/ar_bridge_spm"
mkdir -p "$work/ar_bridge"
ln -sfn "$app/ios/Flutter/ephemeral/Packages/.packages/FlutterFramework" "$work/FlutterFramework"
for item in Package.swift Sources Tests; do
  ln -sfn "$plugin/ios/ar_bridge/$item" "$work/ar_bridge/$item"
done

cd "$work/ar_bridge"
xcodebuild test -quiet -scheme ar_bridge -destination "platform=iOS Simulator,name=$simulator" \
  -derivedDataPath "$work/derived" FRAMEWORK_SEARCH_PATHS="$engine" LD_RUNPATH_SEARCH_PATHS="$engine"
