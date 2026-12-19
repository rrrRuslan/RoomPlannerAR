# Runbook: Flutter CI (`flutter.yml`)

Workflow: `.github/workflows/flutter.yml` (KAN-56). Triggers: PR and push to `main` touching `flutter_app/**`, `contracts/**` or the workflow itself. No secrets, no signing, no publishing.

## Jobs

| Job | Runner | Steps |
| --- | --- | --- |
| `check` | ubuntu-latest, JDK 17 | `flutter pub get` -> `dart run build_runner build -d` -> `dart format --set-exit-if-changed .` -> `flutter analyze` -> `flutter test --coverage` (all tests except `*_golden_test.dart`) -> upload `flutter-lcov` artifact -> `flutter build apk --debug` |
| `macos` | macos-latest | `flutter pub get` -> build_runner -> golden tests (`*_golden_test.dart`) -> `flutter build ios --debug --no-codesign` |

Flutter is pinned by `FLUTTER_VERSION` in the workflow (3.50.1 stable). Update it together with `flutter_app/README.md` and the local toolchain.

## Golden tests

The reference PNGs in `flutter_app/test/**/goldens/` are recorded on macOS. Font rendering differs on Linux, so golden tests run only in the `macos` job (selected by the `_golden_test.dart` file suffix). References are never overwritten by CI.

Update references locally on macOS: `cd flutter_app && flutter test --update-goldens $(find test -name '*_golden_test.dart')`, review the PNG diff, commit. If a golden test fails in CI, the `flutter-golden-failures` artifact contains the diff images.

## Typical failures

- Format: run `dart format .` in `flutter_app/` and commit. Generated files are formatted by their generators, so they do not trip the check.
- Analyze/test fail after a fresh checkout locally: run `flutter pub get && dart run build_runner build -d` (generated code is not committed).
- APK build fails on Gradle/JDK: the Android template needs JDK 17+; the job uses 17.
- iOS build fails on pods or Xcode version: the `macos-latest` image Xcode may change; pin the runner image (`macos-15`) if needed.

## Tech lead actions

- Add `check` and `macos` to required checks in branch protection when ready.
- Nothing else: the workflow uses no secrets.
