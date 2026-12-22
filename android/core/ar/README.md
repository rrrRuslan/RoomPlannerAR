# core:ar

AR-модуль нативного Android (docs/PROJECT.md, 10 і 11.1). Власник — `ar-dev`. Його ж використовує Android-частина плагіна `flutter_app/packages/ar_bridge`.

Стан: визначення можливостей пристрою працює на ARCore (KAN-63); AR-сесія — лише публічний API без реалізації (KAN-55), SceneView ще не підключено.

| Пакет | Вміст |
| --- | --- |
| `capability` | `DeviceCapabilityChecker.check()` → `DeviceCapabilityProfile`: підтримка AR, стан сервісів ARCore, Depth API, дизайни, методи сканування, оклюзія (`device-support`) |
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

## Решта

- `RoomModel` тимчасова: її замінить модель за `contracts/room-model.schema.json` (KAN-51, `TODO(KAN-51)` у коді). Модель нейтральна до ADR-006.
- Реалізація `ArSession` зʼявиться разом із SceneView (зміна `add-ar-session-setup`).
- Тестовий фейк `FakeArSession` лежить у `src/test` цього модуля; `DeviceCapabilityChecker` — `fun interface`, у тестах вистачає лямбди.
- AR не працює в емуляторі: реалізації перевіряються лише на фізичному пристрої.

Команди (з `android/`): `./gradlew :core:ar:testDebugUnitTest :core:ar:lintDebug ktlintCheck detekt`.
