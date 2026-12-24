# core:ar

AR-модуль нативного Android (docs/PROJECT.md, 10 і 11.1). Власник — `ar-dev`. Його ж використовує Android-частина плагіна `flutter_app/packages/ar_bridge`.

Стан: визначення можливостей пристрою (KAN-63), встановлення сервісів ARCore і логіка підготовки сцени (KAN-85) готові; AR-сесія — лише публічний API без реалізації, SceneView ще не підключено.

| Пакет | Вміст |
| --- | --- |
| `capability` | `DeviceCapabilityChecker.check()` → `DeviceCapabilityProfile`: підтримка AR, стан сервісів ARCore, Depth API, дизайни, методи сканування, оклюзія (`device-support`) |
| `capability` | `ArServicesInstaller.install(activity)` → `ArServicesInstallResult`: встановлення й оновлення сервісів ARCore |
| `setup` | `SceneSetup`: кроки нового дизайну до «Ready for placement», сітка й прогрес сканування оточення; чистий Kotlin |
| `session` | `ArSession`: старт, пауза, закриття; `state` і `trackingState` як `StateFlow` |
| `model` | `RoomModel`: тимчасова модель плану, метри, координати відносно площини підлоги |
| `di` | Hilt-привʼязки |

## Профіль можливостей

Профіль не кешується: читай його при запуску, перед кожним входом в AR, після надання дозволу на камеру й на «Retry»; поки `check()` триває, показуй завантаження.

| `ArSupport` | Коли | Що показувати |
| --- | --- | --- |
| `SUPPORTED` | ARCore відповів `SUPPORTED_*`; `arServices` каже, чи треба встановити або оновити сервіси | вхід в AR або встановлення сервісів |
| `UNSUPPORTED` | `UNSUPPORTED_DEVICE_NOT_CAPABLE` або сесія не створилась через несумісний пристрій | «пристрій не підтримується» |
| `UNDETERMINED_OFFLINE` | ARCore не знає відповіді (`UNKNOWN_*`), і немає мережі з доступом до інтернету | офлайн-стан з «Retry» |
| `UNDETERMINED_ERROR` | `UNKNOWN_*` з мережею або збій перевірки | повторна перевірка при вході в AR, потім помилка з «Retry» |

- Depth API ARCore перевіряє лише через `Session`, а вона потребує встановлених сервісів і дозволу на камеру. До того `depth = UNKNOWN`, оклюзії немає.
- Якщо застосунок оголошує `com.google.ar.core` = `required`, ARCore завжди вважає пристрій сумісним і не повертає `UNKNOWN_*` чи `UNSUPPORTED_*` ([документація](https://developers.google.com/ar/reference/java/com/google/ar/core/ArCoreApk)): без сервісів і без мережі профіль буде `SUPPORTED` + `NOT_INSTALLED`, а несумісний пристрій виявиться лише при створенні сесії.
- Методи сканування: лише `GUIDED_CORNERS`. Автоматичне сканування з глибини додасть окрема зміна після ADR-006.
- Каталог `capability` компілює також Flutter-плагін `ar_bridge`, тому в ньому лише ARCore, корутини й Android SDK, без Hilt і Compose.

## Встановлення сервісів ARCore

`ArServicesInstaller.install(activity)` викликай для `NOT_INSTALLED` і `OUTDATED` (також на «Retry»), на головному потоці, у scope активності. Функція призупиняється, поки користувач у системному діалозі чи Google Play. Результати: `READY` — вхід в AR; `DECLINED` — пояснення, що для AR потрібні сервіси; `FAILED` — помилка з «Retry»; `OFFLINE` — офлайн-стан з «Retry». Після будь-якого результату прочитай профіль знову.

## Підготовка сцени (`SceneSetup`)

`StartPosition` → `Instruction` (Scan, 5 с) або одразу `Scanning` (Skip) → `Completed` («Success») → `ReadyForPlacement` (`confirm()`, OK). `restart()` повертає до `StartPosition` з 0 % і для Restart, і для Retry після збою.

- `onFrame(час, поза)` — на кожен кадр; поза `null`, коли трекінг не встановлено, і один раз на паузі сесії. Без пози не рахуються ні прогрес, ні 5 с інструкції, ні час «поза сіткою»: після обмеженого трекінгу чи фону відлік продовжується, тож екран власного таймера не тримає.
- Параметри референсу — у `ScanGridSpec`: сітка 4 × 4 м за 2,5 м від телефона, центр на 0,5 м нижче камери, слід центра екрана ≈ 0,53 м завширшки. 100 % прогресу — це 97 % покритих комірок.
- Поза сіткою: через 3 с `LOOK_AT_SCANNED_AREA`, ще через 10 с `OFFER_RESTART`. Якщо водночас є підказка трекінгу, показуй її.
- Сценарії тестів — `src/test/resources/scene_setup.json`, спільні з iOS-частиною `ar_bridge` (KAN-86); формат описано в полі `about`.

## Решта

- `RoomModel` тимчасова: її замінить модель за `contracts/room-model.schema.json` (KAN-51, `TODO(KAN-51)` у коді). Модель нейтральна до ADR-006.
- Реалізація `ArSession` зʼявиться разом із SceneView (зміна `add-ar-session-setup`). Відповідність причин трекінгу й винятків ARCore нашим значенням уже є в `session/ArCoreMapping.kt`.
- Тестовий фейк `FakeArSession` лежить у `src/test` цього модуля; `DeviceCapabilityChecker` — `fun interface`, у тестах вистачає лямбди.
- AR не працює в емуляторі: реалізації перевіряються лише на фізичному пристрої.

Команди (з `android/`): `./gradlew :core:ar:testDebugUnitTest :core:ar:lintDebug ktlintCheck detekt`.
