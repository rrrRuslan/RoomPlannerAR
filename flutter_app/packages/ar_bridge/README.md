# ar_bridge

Flutter plugin that embeds the native AR of RoomPlannerAR (docs/PROJECT.md, section 11.1). AR is not implemented in Dart: Dart gets the device capability profile, session events and, later, `RoomModel` values (`contracts/room-model.schema.json`, not in the repository yet). Owner: `ar-dev`.

Status: the device capability profile works on both platforms (KAN-63), Android installs the AR services (KAN-85); the AR session of a new design with its view is ready on iOS (KAN-86) and Android (KAN-85). The main path (from the start position to "Your scene is ready") was passed by hand on an iPhone 16 Pro and a Pixel 6 with a trial build; background, calls, a phone without depth support and screen readers are not checked yet. Placing models is ready on iOS (KAN-108) and Android (KAN-107) and waits for a check on phones. The rest of AR comes with the AR changes (`add-ar-spike` / ADR-006, `add-ar-session-setup`, `add-room-scan`, `add-ar-placement`).

## Dart API

| API | Meaning | Android (now) | iOS (now) |
| --- | --- | --- | --- |
| `ArBridge().readCapabilityProfile()` | `DeviceCapabilityProfile`: AR support, AR services, depth, designs, scan methods, occlusion | `android/core/ar` (ARCore) | ARKit: world tracking and LiDAR |
| `ArBridge().installArServices()` | `ArServicesInstallResult`: `ready`, `declined`, `failed`, `offline` | official ARCore flow on Google Play | not needed: the profile never asks for it |
| `ArBridge().checkModelFile(path)` | `ModelFileCheck`: `ready`, `damaged`, `notChecked` | GLB, `android/core/ar` (Filament) | USDZ, RealityKit; also in the simulator |
| `ArBridge().openSession()` | `ArSession`: states, commands, start view snapshot | `android/core/ar` (`ArSessionModel`) | ARKit; in the simulator `arNotAvailable` |
| `ArSession.editor` | `ArEditor`: placing models, see below | not yet: `ModelLoadFailed(notSupported)`, task 6.4 | ARKit and RealityKit |
| `ArView()` | Camera, scan grid and models of the open session (platform view) | `ArSessionView` of `android/core/ar` on SceneView | RealityKit `ARView` |

The profile is one value and is not cached: read it at launch, before every entry into AR, after the camera permission is granted and on "Retry", and show a loading state meanwhile. If it cannot be read, the call throws `CapabilityProfileException`; do not treat that as "not supported".

| `arSupport` | Show |
| --- | --- |
| `supported` | AR entry; with `arServices` `notInstalled` / `outdated` (Android) the installation of the AR services |
| `unsupported` | "Device not supported" |
| `undeterminedOffline` (Android) | Offline state with "Retry" |
| `undeterminedError` (Android), `CapabilityProfileException` | Check again on AR entry, then the error state with "Retry" |

`installArServices()` completes when the user is back in the app and never throws. After it read the profile again; `declined` needs an explanation that AR needs the services, `failed` and `offline` need "Retry".

`depth` is `unknown` on Android until the AR services are installed and the camera permission is granted: ARCore answers only through a session. With `com.google.ar.core` = `required` in the app manifest ARCore assumes a compatible device; see `android/core/ar/README.md`.

### Check of a model file

`checkModelFile(path)` says whether a downloaded catalog model opens as a 3D model. Call it after the SHA-256 check, before the file is kept as ready. It needs no AR and no camera and never throws.

| `ModelFileCheck` | Do |
| --- | --- |
| `ready` | Keep the file; it can be inserted |
| `damaged` | The problem is in the file: delete it, show the error with "Retry" |
| `notChecked` | The phone, not the file: the file could not be read, no memory, the engine did not start, or (iOS) a texture or RealityKit failed while the app had been in the background or got a memory warning. Do not publish the file, show the ordinary error with "Tap to retry", and never put it into a report or a log as a damaged file |

- On iOS the name must end in `.usdz`, also for a temporary file: RealityKit refuses every other extension (`notChecked`).
- Do not change the file until the call completes. Files are checked one after another. Dart cannot cancel a check: ignore the result.
- Both sides check in the same order: the structure (up to 20 MB, lengths, offsets), every texture (JPEG or PNG, up to 4096 px), then the engine that will show the model: it must open the file, with a visible mesh and a size above zero on every axis.
- The first two steps are needed because the engines do not report the problem: Filament ends the process on wrong lengths and types, RealityKit opens a file cut in half and leaves the textures out, and for one wrong number in a `.usdc` takes tens of gigabytes.
- Only what the converter writes today is accepted (`contracts/catalog/README.md`). On Android the vertices have exactly POSITION, NORMAL and TEXCOORD_0 as floats, and textures use `texCoord` 0. Before the converter writes anything more, extend the check: installed apps would call such models damaged.
- Android runs nothing on the main thread. On iOS only the RealityKit call and the look at the finished entity run there, the reading and decoding do not.
- iOS repeats a failed texture or RealityKit step once; only the second refusal, with no background and no memory warning during the whole check, is `damaged`.
- Cannot be told apart: the image decoders and the engines do not say why they fail. ImageIO, for example, gives no image and the status "complete" for wrong data too. So a rare lack of memory inside of them, without a memory warning, is `damaged`, and a good file is downloaded again.
- Not found: small damage inside the pixels of a JPEG that still decodes. SHA-256 covers it.

### AR session of a new design

```dart
final session = ArBridge().openSession();   // the camera starts; show ArView()
session.state;                               // latest ArSessionState
session.states;                              // changes, without the current value
await session.scan();                        // skip, confirm, restart, retry
await session.close();                       // on every exit from the screen
```

| `ArSessionState` | Show |
| --- | --- |
| `ArSessionStarting` | "Starting" |
| `ArSessionRunning(tracking, setup)` | the step in `setup`; when `tracking` is not `normal`, its hint instead of the card of the step |
| `ArSessionFailed(error)` | Retry (`retry()`) and Close; `runtimeFailed` is a session that stopped, the rest did not start |

| `setup` | Commands |
| --- | --- |
| `SetupStartPosition(actionsEnabled)` | `scan()`, `skip()`, both only while `actionsEnabled` |
| `SetupInstruction` | `restart()`; the native side counts the 5 seconds and pauses them, no timer in Dart |
| `SetupScanning(progressPercent, gridHint)` | `restart()` with `offerRestart` |
| `SetupCompleted` ("Success") | `confirm()` (OK) |
| `SetupReadyForPlacement` | the editor (`ar-placement`) |

- Before opening: read the profile and get the camera permission. The plugin never asks for it; without it the session is `cameraPermissionDenied`.
- One session at a time: opening another closes the previous one. A command that does not fit the step does nothing and never throws: after "Success" and in the editor there is no `restart()`.
- Background and calls need nothing from Dart: the session goes on with the same `setup` and `tracking` = `initializing`. The native side also keeps the screen on until `close()`.
- No camera image for 10 seconds is an error: `cameraUnavailable` at the start (another app holds the camera), `runtimeFailed` later. Time in the background or in a call does not count.
- iOS needs `NSCameraUsageDescription` in the app's `Info.plist`: iOS ends an app that uses the camera without it.
- `startViewSnapshot()`: JPEG in memory, for the editor hint of a later slice. Never write it to a file, a log or a report.
- The plugin draws the camera, the scan grid, the models and the placement reticle; the ring in the centre during the scan, cards and buttons are Flutter.
- Events of an unknown shape are skipped; an unknown error code is `unknown`, an unknown tracking is `initializing`.

Without a phone use `FakeArSession` from `package:ar_bridge/testing.dart`: commands move the steps, `emit` / `emitSetup` play the phone. Give the screen its `ArSession` through a provider and override it.

```dart
final session = FakeArSession()..emitSetup(const SetupStartPosition(actionsEnabled: true));
await session.scan();                                          // SetupInstruction
session.emitSetup(const SetupScanning(progressPercent: 25));
```

### Editor: placing models

`session.editor` works from `SetupReadyForPlacement` on. Selecting (long press), moving (one finger) and rotating (two fingers) are gestures inside of `ArView`: keep the camera free of Flutter widgets that take touches.

```dart
final editor = session.editor;
editor.state;                                // ArEditorState: placed models and the mode
editor.states;                               // changes, without the current value
editor.events;                               // ArEditorEvent: what happened once
await editor.addModel(const ArModel(modelId: id, version: 2, filePath: path, surface: ModelSurface.floor));
if (!await editor.confirmPlacement()) { /* the hint to find a surface */ }
```

| `ArEditorState.mode` | Panel | Commands |
| --- | --- | --- |
| `EditorIdle` | without a selection | `addModel` |
| `EditorLoading` | as before; the file is being opened | `cancelPlacement` |
| `EditorPending(surface, surfaceFits, canConfirm)` | pending; the confirmation is available with `canConfirm`, announce changes of `surfaceFits` | `confirmPlacement`, `cancelPlacement` |
| `EditorSelected(itemId)` | selected | `done`, `deleteSelected` |

| `ArEditorEvent` | Meaning |
| --- | --- |
| `ModelPlaced`, `ModelDeleted`, `ModelMoved`, `ModelRotated` | the design has changed; the last two come once, when the fingers are lifted |
| `ModelLoadFailed(modelId, version, error)` | show the message; the scene and the panel are as before |

- A command that does not fit the mode does nothing; none throws.
- With limited tracking the native side hides the models and ignores the gestures; `state` stays, hide the controls by `ArSessionRunning.tracking`. The 0.8 seconds before `canConfirm` start again afterwards.
- After a failure of the session `state.placed` still has the models, for the warning before Retry. `retry()` clears it.
- Item on item, replacing and occlusion come with slice 7b; `canHoldItems` and `canBePlacedOnItem` are passed but not used yet.

`FakeArSession.editor` is a `FakeArEditor`:

```dart
final editor = FakeArSession().editor;
await editor.addModel(model);                // EditorPending; loadError = ... makes it fail
editor.aim(surfaceFits: true);               // canConfirm too, unless given
await editor.confirmPlacement();
editor.longPress(editor.state.placed.single.itemId);
```

#### Placement rules

The behaviour is the `ar-placement` spec. Android (`android/core/ar`, package `placement`) and iOS (`ArEditorModel.swift`, `PlacementGeometry.swift`) follow the same rules and numbers; what the spec leaves open is chosen here. `test/fixtures/placement_scenarios.json` has planes, gestures and the expected positions; the Swift tests and `PlacementScenariosTest.kt` play it.

| Rule | Number |
| --- | --- |
| The reticle and a dragged model take the nearest found surface of any type on the ray through the screen, inside of its found outline: a wall hides the floor behind it | |
| Floors count only from above, ceilings from below, walls from both sides | |
| Type by the normal (iOS; ARCore tells the type itself): up or down from 0.9, a wall up to 0.1 of its vertical part; any other plane fits nothing | 0.9 / 0.1 |
| A horizontal plane that ARKit has not classified yet (iOS): a floor seen from above, a ceiling seen from below | |
| Smallest surface for the reticle, both sides of the found part. Moving does not ask for the size | 0.40 m |
| Time on one surface before the confirmation. Parts of a surface with nearly the same normal (cosine) and level are one, any other surface starts the time again | 0.8 s; 0.95; 0.05 m |
| Reticle and model without a surface: on the ray through the centre, in front of the camera | 1.5 m |
| The front of a pending floor or ceiling model looks at the user, of a wall model away from the wall | |
| Touching a model: the nearest bounding box of the file, turned with the model; for a rotation one finger on it is enough | |
| Moving: the origin of the model keeps its distance to the finger on the screen, also when the phone moves; the turn stays, on a wall it follows the wall | |
| Rotating: with the fingers as the user sees them, so clockwise is minus the angle around Y on a floor and plus on a ceiling | |
| Rotating starts past the system touch slop, so a pinch does not turn the model | |
| A second finger during a move (Android): the move ends and the rotation starts | |
| Long press, the system default | iOS 0.5 s, Android the setting of the phone |

Only looks. Android: opacity 0.5, a yellow glow of the selected model; the reticle is a ring of 0.3 m with a dot when the surface fits, a broken ring with a cross when not. iOS: opacity of the pending model 0.5, highlight of the selected one 0.3 plus a frame around it; the reticle is the frame of the model's own size with 5 cm around it: closed and green when the surface fits, only corners with a cross and red when not.

## Channels

Declared in `lib/src/ar_bridge_channels.dart`, `android/.../ArBridgePlugin.kt` and `ios/ar_bridge/Sources/ar_bridge/ArBridgePlugin.swift`; change them together.

| Kind | Name | Payload |
| --- | --- | --- |
| Method channel | `com.roomplannerar.ar_bridge/methods` | `getCapabilityProfile` -> map, examples in `test/fixtures/capability_profiles.json`; `installArServices` (Android) -> string, `test/fixtures/ar_services_install_results.json`; `checkModelFile` (path) -> string, `test/fixtures/model_file_checks.json` |
| | | `openSession`, `closeSession`, `scan`, `skip`, `confirm`, `restart` -> null; `startViewSnapshot` -> bytes or null. `openSession` on a failed session is the retry |
| | | `addModel` (`ArModel.toWire`), `cancelPlacement`, `done`, `deleteSelected` -> null; `confirmPlacement` -> bool; a wrong `addModel` is the error `unknown` |
| Event channel | `com.roomplannerar.ar_bridge/session_events` | the whole state on every change, `test/fixtures/ar_session_states.json`; nothing is replayed on listen, `openSession` sends `starting` first |
| | | `{"editor": ...}`: the whole state of the editor and at most one event, `test/fixtures/ar_editor_updates.json` |
| Platform view | `com.roomplannerar.ar_bridge/ar_view` | no creation params yet |

Plain method/event channels are used instead of the Pigeon setup from the Flutter 3.50 plugin template: the surface is small and no generated code has to be kept in sync.

## Platforms

- Android: Kotlin, `minSdk 29`, `compileSdk 37`, ARCore, SceneView and Compose; the code comes from `android/core/ar` (see below). A recreated activity starts the setup from 0 %, see `android/core/ar/README.md`.
- iOS: Swift, iOS 17, Swift Package Manager (`ios/ar_bridge/Package.swift`) with a CocoaPods podspec as fallback; links ARKit. TODO: ARKit/RoomPlan session and `CapturedRoom` -> `RoomModel` conversion, adapted from `reference/ios-app`.

### Android and core:ar

`android/build.gradle.kts` compiles the directories `capability`, `modelfile`, `placement`, `session`, `setup` and `view` of `android/core/ar` as extra source directories, and its test fixtures (`FakeArSession`) in the tests: one implementation, no copy. `di` (Hilt) and `model` are left out. The alternatives cost more:

- The Gradle module cannot be included as is: it needs the convention plugins, the version catalog and the AGP / Kotlin versions of the `android/` build, which differ from the Flutter host.
- An AAR has to be built and published before every Flutter build, and its version kept in sync.

So the shared directories must not use resources, Hilt or other modules of `android/`. When they have to, switch to an AAR. The library versions in `android/build.gradle.kts` repeat `android/gradle/libs.versions.toml`; change them together.

`ArView` always uses Hybrid Composition (`initExpensiveAndroidView`). SceneView draws into a `SurfaceView`, which Compose adds after Flutter has chosen the composition mode, so the plain `AndroidView` widget would choose the texture mode, which cannot show it.

The host app needs:

- `compileSdk = 37` (Compose 1.12);
- `tools:replace="android:value"` on its `com.google.ar.core` meta-data: SceneView declares ARCore as optional;
- `<uses-permission android:name="android.permission.VIBRATE" tools:node="remove"/>`: SceneView adds it, the app does not vibrate.

SceneView also adds the `CAMERA` permission to the merged manifest.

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
- `checkModelFile` on both phones: catalog files are `ready`; on iOS also when the app goes to the background during the check.
- iOS editor: touches reach the models under the Flutter controls; long press, moving and rotating with real fingers; the reticle on a floor, a table, a wall and a ceiling, and how fast ARKit finds a wall and a ceiling; the size of a model against a tape measure; models hidden and back in place after limited tracking, the background and a call; whether a model still touches the floor after ARKit has refined the plane; frame rate with several models.
- Android editor: the same list as for iOS, with ARCore; touches on a model under Hybrid Composition, two fingers included, and the controls over it.
- Android AR session: the camera and the grid are visible under the Flutter controls, buttons get the touches, the grid stays in place after the background, no crash after closing and opening again.
- Android without the AR services, and with an old version: install, decline, interrupt the download, no network; the result of `installArServices()` and the return to the app.
