# ar_bridge

Flutter plugin that embeds the native AR of RoomPlannerAR (docs/PROJECT.md, section 11.1). AR is not implemented in Dart: Dart gets the device capability profile, session events and, later, `RoomModel` values (`contracts/room-model.schema.json`, not in the repository yet). Owner: `ar-dev`.

Status: the device capability profile works on both platforms (KAN-63), Android installs the AR services (KAN-85); the platform view and session events are stubs (KAN-56). The AR session itself comes with the AR changes (`add-ar-spike` / ADR-006, `add-ar-session-setup`, `add-room-scan`, `add-ar-placement`).

## Dart API

| API | Meaning | Android (now) | iOS (now) |
| --- | --- | --- | --- |
| `ArBridge().readCapabilityProfile()` | `DeviceCapabilityProfile`: AR support, AR services, depth, designs, scan methods, occlusion | `android/core/ar` (ARCore) | ARKit: world tracking and LiDAR |
| `ArBridge().installArServices()` | `ArServicesInstallResult`: `ready`, `declined`, `failed`, `offline` | official ARCore flow on Google Play | not needed: the profile never asks for it |
| `ArBridge().sessionStates` | `Stream<ArSessionState>`: `initializing`, `tracking`, `limited`, `interrupted`, `stopped`, `failed` | no events yet | no events yet |
| `ArView()` | Native AR view (`AndroidView` / `UiKitView`, `ArView.viewType`) | black placeholder | black placeholder |

The profile is one value and is not cached: read it at launch, before every entry into AR, after the camera permission is granted and on "Retry", and show a loading state meanwhile. If it cannot be read, the call throws `CapabilityProfileException`; do not treat that as "not supported".

| `arSupport` | Show |
| --- | --- |
| `supported` | AR entry; with `arServices` `notInstalled` / `outdated` (Android) the installation of the AR services |
| `unsupported` | "Device not supported" |
| `undeterminedOffline` (Android) | Offline state with "Retry" |
| `undeterminedError` (Android), `CapabilityProfileException` | Check again on AR entry, then the error state with "Retry" |

`installArServices()` completes when the user is back in the app and never throws. After it read the profile again; `declined` needs an explanation that AR needs the services, `failed` and `offline` need "Retry".

`depth` is `unknown` on Android until the AR services are installed and the camera permission is granted: ARCore answers only through a session. With `com.google.ar.core` = `required` in the app manifest ARCore assumes a compatible device; see `android/core/ar/README.md`.

Session events with an unknown state are skipped (forward compatibility). The session states do not depend on the scanning or restore strategy; domain events (scan started, plan ready, model placed) are added together with `RoomModel`.

## Channels

Declared in `lib/src/ar_bridge_channels.dart`, `android/.../ArBridgePlugin.kt` and `ios/ar_bridge/Sources/ar_bridge/ArBridgePlugin.swift`; change them together.

| Kind | Name | Payload |
| --- | --- | --- |
| Method channel | `com.roomplannerar.ar_bridge/methods` | `getCapabilityProfile` -> map, examples in `test/fixtures/capability_profiles.json`; `installArServices` (Android) -> string, `test/fixtures/ar_services_install_results.json` |
| Event channel | `com.roomplannerar.ar_bridge/session_events` | `{"state": "<ArSessionState.wireName>"}` |
| Platform view | `com.roomplannerar.ar_bridge/ar_view` | no creation params yet |

Plain method/event channels are used instead of the Pigeon setup from the Flutter 3.50 plugin template: the surface is small and no generated code has to be kept in sync.

## Platforms

- Android: Kotlin, `minSdk 29`, ARCore and coroutines, same versions as `android/gradle/libs.versions.toml`; the capability check comes from `android/core/ar` (see below).
- iOS: Swift, iOS 17, Swift Package Manager (`ios/ar_bridge/Package.swift`) with a CocoaPods podspec as fallback; links ARKit. TODO: ARKit/RoomPlan session and `CapturedRoom` -> `RoomModel` conversion, adapted from `reference/ios-app`.

### Android and core:ar

`android/build.gradle.kts` compiles the directory `android/core/ar/.../capability` as an extra source directory: one implementation, no copy, no change in the host app. The Gradle module itself cannot be included as is: it needs the convention plugins, the version catalog and the AGP / Kotlin versions of the `android/` build, which differ from the Flutter host. This is a temporary choice for a few files without resources; the AR view will need a module or a published AAR.

### Scene setup logic for iOS

The steps of a new design (start position, scan grid, progress, hints) are pure Kotlin in `android/core/ar/.../setup`. The iOS part repeats them in Swift and has to pass the same scenarios: `android/core/ar/src/test/resources/scene_setup.json`, the format is in its `about` field.

## Usage in the app

`flutter_app/pubspec.yaml`:

```yaml
dependencies:
  ar_bridge:
    path: packages/ar_bridge
```

## Checks

```sh
cd flutter_app/packages/ar_bridge
flutter pub get
flutter analyze && dart format --set-exit-if-changed .
flutter test
```

Native unit tests, after `flutter build apk --debug` and `flutter build ios --debug --simulator` in `flutter_app/`:

```sh
cd flutter_app/android && ./gradlew :ar_bridge:testDebugUnitTest
flutter_app/packages/ar_bridge/tool/test_ios.sh "iPhone 17"
```

`test/fixtures/capability_profiles.json` is checked by the Dart, Kotlin and Swift tests, so the three sides cannot drift apart.

The native code is compiled by the host app (`flutter build apk --debug`, `flutter build ios --debug --no-codesign` in `flutter_app/`). There is no `example/` app: it was used once to check both builds and removed to keep the package small.

## Physical device only

AR does not run in the Android emulator or the iOS simulator. To check on devices once the app embeds the plugin:

- iPhone with LiDAR: `supported`, depth `supported`, `automaticLidar`, occlusion.
- iPhone without LiDAR: `supported`, depth `unsupported`, no scan methods, no occlusion.
- Android with / without Depth API, camera permission granted: `supported`, `guidedCorners`, occlusion only with Depth API.
- iOS simulator: `unsupported` (expected).
- Android without the AR services, and with an old version: install, decline, interrupt the download, no network; the result of `installArServices()` and the return to the app.
