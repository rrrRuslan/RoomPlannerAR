# flutter_app/ — правила для агентів

Flutter stable, Dart 3: Riverpod (codegen), go_router, dio + клієнт `dart-dio` з OpenAPI, freezed, drift. Основний клієнт на iOS і другий на Android. Повні стандарти: [docs/PROJECT.md](../docs/PROJECT.md), розділи 11 і 11.1.

Скелет створено (KAN-56). Пакет Dart — `room_planner_ar`; bundle ID / applicationId — `com.roomplannerar.flutter`. iOS 17+, лише iPhone, портрет; Android `minSdk 29`, портрет (ADR-009).

## Хто куди пише
- `flutter-dev` — усе в `flutter_app/`, крім `packages/api_client` (генерується) і `packages/ar_bridge`.
- `ar-dev` — `packages/ar_bridge` (Android-частина використовує `android/core/ar`, iOS — ARKit/RoomPlan).

## Структура
`lib/app/` · `lib/core/{network,storage,platform,ui}/` · `lib/features/<name>/{data,domain,presentation}/` · `lib/l10n/` (ARB). Зразок фічі — `features/gallery` (freezed-union `GalleryState`, репозиторій за інтерфейсом, контролер, чистий `GalleryView`).

## Правила
- Стан екрана — `AsyncValue` або freezed-union зі станами зі специфікації (loading, content, empty, error, offline).
- Віджети без бізнес-логіки; провайдери не викликають dio напряму — лише репозиторії. `Dio` створюється тільки в `core/network/dio_provider.dart`.
- `*.g.dart`, `*.freezed.dart`, `lib/l10n/generated/`, `api_client` (коли з'явиться) не редагуються і не комітяться (у `.gitignore`); генерація `dart run build_runner build -d` і `flutter gen-l10n` (останній також працює в `flutter pub get`). CI (`.github/workflows/flutter.yml`) виконує ці кроки перед analyze/test.
- Локалізація `flutter gen-l10n` (ARB лише `en`, ADR-009); жодних хардкодних рядків у віджетах. Платформні відмінності — у `core/platform/` (`appPlatformProvider`) і в специфікації.
- Flutter 3.50: Material і Cupertino винесено в пакети `material_ui` / `cupertino_ui`; імпортуй `package:material_ui/material_ui.dart`, делегати локалізації бери з `AppLocalizations.localizationsDelegates`.
- Кожен стан екрана — golden-тест (`test/features/<name>/goldens/`); оновлення: `flutter test --update-goldens`. Рендер golden може відрізнятися між macOS і Linux: еталони записані й перевіряються на macOS (macOS-job у `flutter.yml`, файли `*_golden_test.dart`), тож оновлюй golden лише на macOS; Linux-job golden не запускає. Порівняння має допуск (`test/support/tolerant_golden_comparator.dart`): до 0,01 % пікселів з будь-якою різницею або до 0,05 %, якщо жоден канал не відрізняється більш ніж на 64 з 255: різні Mac по-різному згладжують краї. Допуск не збільшуй: якщо golden падає, дивись на зображення.
- Назва тесту: `<capability>_<requirementLowerCamel>_<scenario>`; тести скелета, що не перевіряють вимогу OpenSpec, — `skeleton_<what>_<scenario>` (інфраструктурні тікети без власної зміни OpenSpec, рішення техліда 2026-12-18).
- Банери зʼєднання: екран із власною верхньою панеллю обгортає себе в `BannerInsetScope(extent: <висота панелі>)` (`features/connectivity/presentation/banner_inset.dart`), інакше банер накриє кнопки; екрани з камерою/відео додають `darkBanner: true`. Якщо поточний маршрут не має `BannerInsetScope`, береться відступ екрана під ним: для діалогів і шторок це правильно, а повноекранний екран без верхньої панелі обгортає себе в `BannerInsetScope(extent: 0)`. Splash вимикає банери через `bannerSuppressionProvider.notifier.suppress()/release()`.
- Автоповтор після відновлення: завантажувач, що впав **офлайн**, викликає `ref.read(reconnectRetryProvider.notifier).register('<ключ даних>', повтор)` (ключ — дані, не екран; одне відновлення — одна спроба на ключ). Помилку при наявному зʼєднанні не реєструємо. Стан зʼєднання — `isOnlineProvider`.
- Стартові дані (`features/launch`): завантажує їх один `LaunchLoader` (`launchLoaderProvider`, keepAlive) — одна активна спроба на застосунок, «Retry» і автоповтор приєднуються до неї, нові завантажувачі не створюємо. Дедлайн спроби 10 с рахує `monotonicClockProvider` (`core/platform/monotonic_time.dart`, `clock_gettime`: `CLOCK_BOOTTIME` на Android, `CLOCK_MONOTONIC` на iOS — годинник іде й під час сну, на відміну від `Stopwatch`); у тестах його підміняють.
- Каталог (`features/catalog`): дані лише зі стартових (`catalogProvider`), власних запитів і завантажувача немає. Вибір кімнати — `roomSelectionProvider`, категорія з фільтром — `categoryControllerProvider(opening)`; екран на «Назад» викликає `leave()`, інакше завантаження, що завершиться під час переходу, вставить модель. Завантаження живуть у `modelDownloadsProvider` довше за екрани; отримувача вибраної моделі (`ModelInsertion`) передає той, хто відкриває категорію: `CategoryOpening(categoryId, roomId, insertion)` створюється на кожне відкриття й зберігається екраном. Файли моделей і картинки — у `noBackupDirectory()` (не кеш системи). Перевірка «відкривається як модель» — `ArBridge().checkModelFile` через `modelFileVerifierProvider`; `notChecked` не означає пошкоджений файл. У тестах її відповідь задає `CheckingBridge`. Картинки йдуть спільною чергою по 6 (ліміт `/api/v1/assets/`), після 429/503 один повтор за `Retry-After`. Тести завантажень — на справжньому `HttpServer` (`test/support/catalog_harness.dart`). Екрани відкриваються лише через `openCatalog` / `openReplacement` (`presentation/catalog_flow.dart`): вони самі закривають усі маршрути каталогу після вибору. До редактора (7a) вхід є тільки в debug-збірці (`debugEntriesProvider` разом із `kDebugMode`). Віджет-тести екранів — `test/support/catalog_screens.dart` (без файлів і мережі; `pumpAndSettle` не підходить через нескінченні анімації).
- Golden спільних віджетів: `test/core/ui/goldens/` (StateView), `test/features/connectivity/goldens/` (банери), `test/l10n/goldens/` (псевдолокаль); файли тестів з golden називаються `*_golden_test.dart`, решта тестів golden не містять (Linux-job їх не запускає).
- Підписування й публікація iOS/Android — лише техлід. Firebase не підключено (TODO у `main.dart`, окремий тікет, ADR-009).

## `packages/api_client`
Каталог генерується з `contracts/openapi.yaml`, руками не пишемо, у git не потрапляє. **Зараз застосунок від нього не залежить** і CI його не генерує (власний транспорт для п'яти документів запуску дозволено, див. [ADR-002](../docs/adr/ADR-002-contract-first-openapi.md)). Скрипт `tool/generate_api_client.sh` (openapi-generator 7.27.0, `dart-dio`, `json_serializable`) лишено для наступних зрізів; хто почне його використовувати, додає в `pubspec.yaml` `api_client: {path: packages/api_client}` і крок генерації в CI перед `flutter pub get`.

Стартові дані (`features/launch`) ходять через `Dio` напряму, не через згенеровані API: кешу потрібне сире тіло відповіді (байт у байт), заголовок `ETag` і ліміт 4 MiB, що перевіряється під час читання потоку, а згенеровані класи віддають лише розібрану модель. Збіг п'яти шляхів і `operationId` у `LaunchPart` з контрактом перевіряє `test/features/launch/launch_part_contract_test.dart`. Для решти операцій репозиторії в `features/*/data` можуть обгортати згенеровані API й мапити DTO в доменні моделі, коли залежність буде додано. Файли за URL з каталогу й гайду (`getAsset`) завантажуються через `Dio` напряму за умовами винятку в [ADR-002](../docs/adr/ADR-002-contract-first-openapi.md).

## Команди
| Дія | Команда |
| --- | --- |
| Залежності і генерація | `flutter pub get && dart run build_runner build -d` |
| Аналіз | `dart analyze && dart format --set-exit-if-changed .` |
| Тести | `flutter test --coverage` |
| Збірка Android | `flutter build apk --debug` |
| Збірка iOS | `flutter build ios --debug --no-codesign` |
