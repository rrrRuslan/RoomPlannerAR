# android/ — правила для агентів

Нативний Android за підходом Now in Android: Compose + Material 3, Hilt, Retrofit (клієнт з OpenAPI), Room, Coroutines/Flow. Повні стандарти: [docs/PROJECT.md](../docs/PROJECT.md), розділи 10 і 11.1.

> Скелет створено в KAN-55. Деталі збірки — у [README.md](README.md).

## Хто куди пише
- `android-dev` — усе в `android/`, крім `core/ar` і `feature/room-scan`.
- `ar-dev` — `core/ar`, `feature/room-scan`.
- Згенерований клієнт (`core/network/build/generated/`) вручну не редагується.

## Модулі
`app` · `core:{network,data,database,designsystem,ui,ar,testing}` · `feature:<name>`. Конвенції в `build-logic`, версії в `gradle/libs.versions.toml`.
`core:ar` — заглушка публічного AR API і тимчасова `RoomModel` (KAN-55; реалізації на ARCore — у зрізах фази 3, схема — KAN-51). `feature:room-scan` ще не створено: рядок у `settings.gradle.kts` закоментовано, його додає ar-dev.
Зразок екрана — `feature:gallery`. Плагіни: `roomplanner.android.{application,library,library.compose,feature,hilt,room}` і `roomplanner.quality` (ktlint, detekt, JaCoCo).

## Правила
- Екран: `XxxRoute` (ViewModel) + stateless `XxxScreen(uiState, onAction)` + `@Preview` для кожного стану.
- `UiState` — sealed interface або immutable data class; ViewModel віддає `StateFlow`.
- Жодної логіки в Composable, жодних мережевих викликів з ViewModel — лише через репозиторій / use case.
- Рядки лише в `strings.xml` (лише `en`, ADR-009). Доступність: `contentDescription`, 48dp, великий шрифт.
- Кожен стан екрана — Roborazzi-тест; ViewModel — JUnit + MockK + Turbine.
- Roborazzi-тести: `@Config(sdk = [35])` (Espresso-ін'єкція вводу ламається на SDK 36+); знімки в `src/test/snapshots/`, оновлення — `./gradlew recordRoborazziDebug`.
- Kotlin збирається з `-Werror`: застарілі API заміняй, не глуши. Версії бібліотек — лише через `libs.versions.toml`.
- Банери зʼєднання: екран із верхньою панеллю чи кнопками викликає `PublishTopBannerInset(inset, overMedia)`, інакше банер їх накриє. Splash ховає банери через `ConnectionBannerController.setSuppressed`.
- Автоповтор після відновлення звʼязку: завантаження, що впало офлайн, реєструє `ReconnectRetryCoordinator.markFailed(ключ даних) { … }`, успіх — `markSucceeded`, непотрібне — `cancel`. Лямбда викликає репозиторій і не тримає ViewModel.
- Примусове оновлення не має перервати користувача: екран AR (скан, розміщення) і редактор дизайну (разом із каталогом, відкритим із редактора) тримають `BusyRegistry.acquire(BusyReason.ArSession | DesignEditing)` увесь час, поки екран відкрито, і відпускають токен при виході (`use`/`release`). Без токена блокуючий екран накриє їх одразу.
- Мережа: пʼять документів запуску завантажує власний `LaunchTransport`, а файли за URL з каталогу й гайду (`getAsset`) — `AssetFetcher` (винятки й умови в [ADR-002](../docs/adr/ADR-002-contract-first-openapi.md)). Усі інші операції йдуть через згенерований клієнт.
- AR не працює в емуляторі: позначай сценарії для фізичного пристрою.

## Команди
| Дія | Команда |
| --- | --- |
| Збірка debug | `./gradlew :app:assembleDebug` |
| Юніт-тести | `./gradlew testDebugUnitTest` |
| Скріншот-тести | `./gradlew verifyRoborazziDebug` |
| Лінт | `./gradlew ktlintCheck detekt lintDebug` |
| Покриття | `./gradlew jacocoTestReport` |

Для емулятора й падінь — skills плагіна adb-mcp: `build-and-test`, `driving`, `crash-triage`.
