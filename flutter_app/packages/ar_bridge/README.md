# ar_bridge

Flutter plugin that embeds the native AR of RoomPlannerAR (docs/PROJECT.md, section 11.1). AR is not implemented in Dart: Dart gets capability flags, session events and, later, `RoomModel` values (`contracts/room-model.schema.json`, not in the repository yet). Owner: `ar-dev`.

Status: **stub** (KAN-56). Channels, the Dart API and the platform view are in place; the AR session itself comes with the AR changes (`add-ar-spike` / ADR-006, `add-ar-session-setup`, `add-room-scan`, `add-ar-placement`).

## Dart API

| API | Meaning | Android (now) | iOS (now) |
| --- | --- | --- | --- |
| `ArBridge().isArSupported()` | AR tracking available | `false` (TODO: ARCore check via `android/core/ar`) | `ARWorldTrackingConfiguration.isSupported` |
| `ArBridge().isScanningSupported()` | Room scanning available; without it the scan mode is hidden | `false` (TODO: depends on ADR-006) | AR supported and `supportsSceneReconstruction(.mesh)` (LiDAR), as in the reference app |
| `ArBridge().sessionStates` | `Stream<ArSessionState>`: `initializing`, `tracking`, `limited`, `interrupted`, `stopped`, `failed` | no events yet | no events yet |
| `ArView()` | Native AR view (`AndroidView` / `UiKitView`, `ArView.viewType`) | black placeholder | black placeholder |

A `null` result from a check is treated as `false`; a `PlatformException` is passed to the caller, so the app can tell "not supported" from "check failed" and offer "Retry". Session events with an unknown state are skipped (forward compatibility). The session states do not depend on the scanning or restore strategy; domain events (scan started, plan ready, model placed) are added together with `RoomModel`.

## Channels

Declared in `lib/src/ar_bridge_channels.dart`, `android/.../ArBridgePlugin.kt` and `ios/ar_bridge/Sources/ar_bridge/ArBridgePlugin.swift`; change them together.

| Kind | Name | Payload |
| --- | --- | --- |
| Method channel | `com.roomplannerar.ar_bridge/methods` | `isArSupported`, `isScanningSupported` -> `bool` |
| Event channel | `com.roomplannerar.ar_bridge/session_events` | `{"state": "<ArSessionState.wireName>"}` |
| Platform view | `com.roomplannerar.ar_bridge/ar_view` | no creation params yet |

Plain method/event channels are used instead of the Pigeon setup from the Flutter 3.50 plugin template: the surface is small and no generated code has to be kept in sync.

## Platforms

- Android: Kotlin, `minSdk 29`, no dependencies yet. TODO: use `android/core/ar` (ARCore + SceneView) when that module is enabled.
- iOS: Swift, iOS 17, Swift Package Manager (`ios/ar_bridge/Package.swift`) with a CocoaPods podspec as fallback; links ARKit. TODO: ARKit/RoomPlan session and `CapturedRoom` -> `RoomModel` conversion, adapted from `reference/ios-app`.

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

The native code is compiled by the host app (`flutter build apk --debug`, `flutter build ios --debug --no-codesign` in `flutter_app/`). There is no `example/` app: it was used once to check both builds and removed to keep the package small.

## Physical device only

AR does not run in the Android emulator or the iOS simulator. To check on devices once the app embeds the plugin:

- iPhone with LiDAR: `isArSupported` and `isScanningSupported` are `true`.
- iPhone without LiDAR: `isArSupported` is `true`, `isScanningSupported` is `false`.
- iOS simulator: both `false` (expected).
