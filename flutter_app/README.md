# RoomPlannerAR: Flutter client

Flutter client for iOS and Android (ADR-004, ADR-009). Bundle ID and applicationId: `com.roomplannerar.flutter`.

- iOS 17+, iPhone only (`TARGETED_DEVICE_FAMILY = 1`), portrait.
- Android `minSdk 29`, portrait.
- UI language: English only (`lib/l10n/app_en.arb`).
- Dart package name is `room_planner_ar` (`flutter` is a reserved package name).

## Setup

Flutter stable (3.50.1 / Dart 3.14 at the time of writing), Xcode for iOS, Android SDK for Android.

```sh
cd flutter_app
flutter pub get                                      # also runs gen-l10n
dart run build_runner build --delete-conflicting-outputs
flutter analyze && dart format --set-exit-if-changed .
flutter test
flutter build apk --debug
flutter build ios --debug --no-codesign
```

Generated files (`*.g.dart`, `*.freezed.dart`, `lib/l10n/generated/`) are not committed: run the two generation steps after a fresh checkout and in CI before analyze and test. CI: `.github/workflows/flutter.yml` — Linux job (format, analyze, tests without golden, debug APK) and macOS job (golden tests `*_golden_test.dart`, iOS build without signing); see `docs/runbooks/flutter-ci.md`.

The backend URL is set with `--dart-define=API_BASE_URL=http://localhost:8080` (iOS simulator); on the Android emulator use `http://10.0.2.2:8080`.

Local HTTPS (Caddy): `--dart-define=API_BASE_URL=https://localhost:8443` together with `--dart-define=DEV_CA_BASE64=<PEM of the local CA in base64>`; commands and the export of `root.crt` are in [`docs/runbooks/backend-dev.md`](../docs/runbooks/backend-dev.md). Debug and profile builds add this CA to the system ones (`lib/core/network/dev_ca.dart`); a wrong value stops the app at startup; verification is never turned off.

A release build ignores the define. Checked on the compiled Dart code (tests always run in debug), with any certificate in `CA`: in `release` the first count is `0` and the control one is not; in `profile` both are not.

```sh
CA=$(base64 -i ~/Desktop/roomplanner-dev-root.crt | tr -d '\n')
MODE=release
flutter assemble --output=build/ca-check -dTargetPlatform=android-arm64 -dBuildMode=$MODE -dTargetFile=lib/main.dart \
  --DartDefines=$(printf 'DEV_CA_BASE64=%s' "$CA" | base64 | tr -d '\n'),$(printf 'API_BASE_URL=https://release-check.invalid' | base64 | tr -d '\n') \
  android_aot_bundle_${MODE}_android-arm64
grep -a -c "${CA:0:40}" build/ca-check/arm64-v8a/app.so
grep -a -c 'release-check.invalid' build/ca-check/arm64-v8a/app.so
```

The same build shows that the debug-only entry of the catalog is not in release: the count of its title must be `0` (a test can only check that the route appears and disappears with `debugEntriesProvider`, never the release build itself).

```sh
grep -a -c 'Catalog (debug)' build/ca-check/arm64-v8a/app.so
```

## Backup and cleartext (Android)

- Auto Backup to the cloud is off; device-to-device transfer (Android 12+) is allowed (`res/xml/data_extraction_rules.xml`). Android 11 and older use `res/xml/backup_rules.xml`, which excludes everything, so transfer there is not available.
- Cleartext HTTP is allowed only in debug builds (`src/debug/AndroidManifest.xml`); release has `usesCleartextTraffic="false"`. iOS has no global ATS exception.

## Layout

```
lib/
  app/        MaterialApp.router, go_router, theme wiring
  core/       network (dio), storage (drift), platform (iOS/Android, connectivity), ui (theme)
  features/<name>/{data,domain,presentation}
  l10n/       ARB (en only)
```

`features/gallery` is the reference feature (partial: the "refresh when the screen becomes visible" part of "Gallery content loading" is left to `add-gallery`): a freezed `GalleryState` union (loading, content, empty, error, offline), a repository behind an interface, a Riverpod controller, a pure `GalleryView`, and one golden test per state.

## Згода, онбординг і Privacy

- Маршрут після запуску — `launchNextRoute` (`features/launch/presentation/launch_flow.dart`): згода (`/consent`), поки немає збереженого рішення, далі онбординг (`/onboarding`), поки він не завершений, далі галерея. Примусове оновлення накриває обидва кроки.
- `features/consent`: рішення у файлі `consent` в `noBackupDirectory()` (без резервної копії на обох платформах), екран згоди й `privacy_settings` (`/guide/privacy`, вхід — рядок «Privacy» в меню гайду в усіх станах).
- `features/onboarding`: інтро, вступне відео на програвачі гайду, поради; позначка завершення — `onboarding-completed` там само.
- Збір даних: `core/analytics/collection.dart` (`CollectionControl`) — місце, куди підключаються SDK; зараз `NoCollection`, нічого не збирається.
- Тести справжнього застосунку беруть `hermeticLaunchOverrides()` або `LaunchApp` (`test/support/launch_app.dart`): за замовчуванням згоду вже дано відповідь «ні», а онбординг завершений. У застосунку обходу згоди немає.

## API client (`packages/api_client`)

`tool/generate_api_client.sh` can generate a Dart client from `contracts/openapi.yaml` (openapi-generator `dart-dio`, [ADR-002](../docs/adr/ADR-002-contract-first-openapi.md)), but the app does not depend on it yet and CI does not run it. The launch data (`features/launch`) uses `Dio` directly because it needs the raw body for the cache, the ETag and a size limit applied while the body is read, none of which the generated API classes expose. The five paths and operation ids it uses are checked against the contract by `test/features/launch/launch_part_contract_test.dart`. Details: `CLAUDE.md`.

## Not done yet

- Firebase Analytics and Crashlytics (ADR-009, ADR-013): TODO in `lib/main.dart`; consent is already asked and stored, the SDKs come next.
- Design system: `core/ui/app_theme.dart` and `app_tokens.dart` implement the tokens from `docs/design/README.md` (Light and Dark, `AppExtraColors` theme extension).
- `packages/ar_bridge`: owned by ar-dev; AR plugin stub (platform view, method/event channels, LiDAR check on iOS), linked as a path dependency — see its README.
- Real connectivity and drift tables: with `add-connectivity` and `add-design-persistence`.

## Формати чисел і дат

`lib/core/formats/device_formats.dart` (вимоги `localization`): дані CLDR локалі `en-<регіон>` пристрою, інакше `en-001`; віджети беруть `deviceFormattingProvider`. Регіон і 12/24 год читає канал `com.roomplannerar.flutter/device_settings` (`MainActivity.kt`, `AppDelegate.swift`).

- Таблиця `cldr_en_data.dart` генерується `tool/GenerateEnFormats.java` з CLDR 42 (JDK 21) і комітиться: `intl` не має `en_001`, `en_DE` тощо.
- Переклади ARB перевіряє `test/l10n/arb_check_test.dart`; `dart run tool/arb_check.dart --strip` прибирає рядки з невідповідними параметрами.

## Дані галереї

Debug-збірки й тести мають демо-елементи в памʼяті (`DemoGalleryRepository`, тестовий вхід за ADR-011); release і profile використовують порожній `EmptyGalleryRepository`, доки немає справжнього сховища.

Відсутність демо-даних у release перевіряється на збірці (тест цього не бачить: `kDebugMode` у тестах завжди `true`). Перша команда має вивести `0`, друга (контрольна, рядок є в кожній збірці) не `0`:

```sh
flutter build apk --release
unzip -p build/app/outputs/flutter-apk/app-release.apk lib/arm64-v8a/libapp.so | grep -a -c 'demo-item-'
unzip -p build/app/outputs/flutter-apk/app-release.apk lib/arm64-v8a/libapp.so | grep -a -c 'com.roomplannerar.flutter/device_settings'
```

## Картинки й іконки: кеші

`features/catalog/data/catalog_image_store.dart` має один клас сховища з двома екземплярами в `noBackupDirectory()`:

| Провайдер | Каталог | Ліміти |
| --- | --- | --- |
| `catalogImageStoreProvider` / `catalogImageProvider` | `images/` | 8 MiB на файл, без загального ліміту: показані превʼю лишаються офлайн. Незадіяні видаляються за свіжими документами каталогу |
| `guideIconStoreProvider` / `guideIconProvider` | `guide_icons/` | 512 KiB на файл, 4 MiB разом, витісняється найдавніше запитана |

Обидва беруть чергу з `pictureSlotsProvider`: не більше 6 запитів на весь застосунок. `CatalogPicture(guideIcon: true)` показує іконку гайду.

У тестах екранів гайду `test/support/guide_screens.dart` (`GuideScreens`) дає дані без мережі й файлів: знімок стартових даних через `FakeLoader` та картинки за кінцем URL.

## Плеєр гайду

- Відео — `video_player` за інтерфейсом `features/guide/data/GuideVideo` (`PluginGuideVideo`). Нативні плеєри роблять запити самі, тому адресу перевірено до передачі (`https`, хост API; виняток про редиректи в ADR-002).
- Стани й таймери — `presentation/guide_playback.dart` (`guidePlayerProvider`); повний екран — `guide_full_screen.dart` на тому самому плеєрі.
- «Відео грає» визначає рух позиції, а не події буферизації плагіна: AVPlayer шле їх наперед або не шле зовсім. Позиція стоїть 1 с — буферизація, далі offline або (через 15 с) помилка.
- `core/platform/video_device.dart`: на Android екран не гасне під час відтворення, а відʼєднані навушники ставлять паузу (`VideoDeviceChannels.kt`). На iOS це робить AVPlayer.
- Тести: логіка на віртуальному часі з `test/support/fake_guide_video.dart`, адаптер — з підміненим `VideoPlayerPlatform`.
- `video_player` не бачить `DEV_CA_BASE64`: з локальним HTTPS-сертифікатом відео не грає, доки сертифікат не довірений на пристрої.
