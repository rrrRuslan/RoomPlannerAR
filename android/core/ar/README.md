# core:ar

AR-модуль нативного Android (docs/PROJECT.md, 10 і 11.1). Власник — `ar-dev`. Його ж використовує Android-частина плагіна `flutter_app/packages/ar_bridge`.

Стан: заглушка KAN-55, лише публічний API без реалізації й без ARCore/SceneView.

| Пакет | Вміст |
| --- | --- |
| `session` | `ArSession`: старт, пауза, закриття; `state` і `trackingState` як `StateFlow` |
| `availability` | `ArAvailabilityChecker`: чи підтримує пристрій AR (`device-support`) |
| `model` | `RoomModel`: тимчасова модель плану, метри, координати відносно площини підлоги |

- `RoomModel` тимчасова: її замінить модель за `contracts/room-model.schema.json` (KAN-51, `TODO(KAN-51)` у коді). Модель нейтральна до ADR-006.
- Реалізації на ARCore й Hilt-привʼязки зʼявляться разом із залежностями ARCore і SceneView у `gradle/libs.versions.toml` (зміни `add-ar-session-setup`, `add-device-support`).
- Тестові фейки `FakeArSession` і `FakeArAvailabilityChecker` лежать у `src/test` цього модуля.
- AR не працює в емуляторі: реалізації перевіряються лише на фізичному пристрої.

Команди (з `android/`): `./gradlew :core:ar:testDebugUnitTest :core:ar:lintDebug ktlintCheck detekt`.
