# core:ar

AR-модуль нативного Android (docs/PROJECT.md, 10 і 11.1). Власник — `ar-dev`. Його ж використовує Android-частина плагіна `flutter_app/packages/ar_bridge`.

Стан: можливості пристрою (KAN-63), сервіси ARCore, підготовка сцени й AR-сесія з переглядом на SceneView 4.82.1 (KAN-85), перевірка файлу моделі (KAN-72) готові. Розміщення моделей (KAN-107) перевірено unit-тестами й на емуляторі зі штучною кімнатою; з ARCore на телефоні ще ні. Сканування кімнати за кутами (KAN-113) перевірено лише unit-тестами. Що перевірено на телефоні — у README плагіна `ar_bridge`.

| Пакет | Вміст |
| --- | --- |
| `capability` | `DeviceCapabilityChecker.check()` → `DeviceCapabilityProfile`: підтримка AR, стан сервісів ARCore, Depth API, дизайни, методи сканування, оклюзія (`device-support`) |
| `capability` | `ArServicesInstaller.install(activity)` → `ArServicesInstallResult`: встановлення й оновлення сервісів ARCore |
| `setup` | `SceneSetup`: кроки нового дизайну до «Ready for placement», сітка й прогрес сканування оточення; чистий Kotlin |
| `session` | `ArSessionFactory.open()` → `ArSession`: стан як `StateFlow`, команди, знімок стартового виду |
| `placement` | `ArPlacement` (`ArSession.placement`): модель на прицілі, вставка, вибір, переміщення, обертання, видалення (`ar-placement`); чистий Kotlin |
| `view` | `ArSessionView`: камера, сітка сканування, моделі й жести для Compose; типи ARCore й SceneView з модуля не виходять |
| `scan` | `RoomScanFactory.open(units)` → `RoomScan`: кероване сканування кімнати за кутами, результат — `RoomModel` |
| `plan` | `RoomPlan`, `drawRoomPlan`: план кімнати згори за `RoomModel`, без ARCore |
| `modelfile` | `ModelFileChecker.check(file)` → `ModelFileCheck`: чи відкривається завантажений GLB як 3D-модель (`model-catalog`) |
| `model` | `RoomModel` за `contracts/room-model.schema.json` v1; `RoomModelJson` читає й пише файл |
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

## Перевірка файлу моделі

`ModelFileChecker` (Hilt) перевіряє GLB каталогу після завантаження й SHA-256, до збереження як готового. Викликати можна з будь-якого потоку: у головному не виконується нічого.

| `ModelFileCheck` | Що робити |
| --- | --- |
| `READY` | Зберегти, можна передати на вставку |
| `DAMAGED` | Проблема у файлі, повторна перевірка дасть те саме: видалити, показати помилку з повтором |
| `NOT_CHECKED` | Справа в телефоні, а не у файлі: файл чи шлях не читається, бракує памʼяті або рушій не запустився. Файл не публікуй, на картці покажи звичайну помилку з «Tap to retry». У звіт і лог це не йде як «файл пошкоджено» |

Скасування — `CancellationException`, результату немає. Файл не змінюй, поки триває перевірка. Одночасно йде лише одна.

Порядок перевірки:

1. **Структура** (`GlbStructure`): до 20 МБ, строгий JSON (`StrictJson`: цілі числа без 0.5, "1" чи 010, до 32 рівнів), довжини, зміщення, індекси, скінченні координати, видимий меш. Кожен примітив має рівно POSITION, NORMAL (VEC3) і TEXCOORD_0 (VEC2) типу FLOAT, а текстури — `texCoord` 0. Без цього Filament читає повз буфер або завершує весь процес. Підтримується лише те, що пише конвертер (`contracts/catalog/README.md`): один вбудований буфер, трикутники, вбудовані текстури. Анімації, скелети, обовʼязкові розширення тощо — `DAMAGED`. Перш ніж конвертер почне писати щось нове, розшир перевірку й випусти застосунок: встановлені версії вважатимуть такі моделі пошкодженими.
2. **Текстури** (`ModelTextures`): кожна декодується повністю, JPEG або PNG, до 4096 px. Рушій про биту текстуру лише пише в лог.
3. **Рушій** (`FilamentModelEngine`): завантажувач glTF з Filament, той самий, що у SceneView, в окремому екземплярі без GPU (`NOOP`). Файл має прочитатися, мати видимий меш і додатний розмір за кожною віссю.

Не можна відрізнити: декодер зображень і рушій не кажуть, чому відмовили, тож рідкісна нестача памʼяті всередині них дає `DAMAGED`. Памʼять під саме зображення (`OutOfMemoryError`) — `NOT_CHECKED`.

Не виявляється: дрібне биття всередині пікселів JPEG, яке декодер вважає правильними даними (від нього захищає SHA-256), і нестача памʼяті GPU під час показу.

Тести створюють GLB у коді: файлів `*.glb` у git бути не може. Рушій на JVM не працює, тож для нього є інструментальний тест `FilamentModelEngineTest`. CI його не запускає: запусти після зміни `modelfile` або версії SceneView. Емулятора досить, AR не потрібен.

```sh
cd android && ./gradlew :core:ar:assembleDebugAndroidTest
adb install -r -t core/ar/build/outputs/apk/androidTest/debug/ar-debug-androidTest.apk
adb shell am instrument -w -e class com.roomplannerar.core.ar.modelfile.FilamentModelEngineTest \
  com.roomplannerar.core.ar.test/android.test.InstrumentationTestRunner   # OK (3 tests)
```

`-e class` обовʼязковий: без нього JUnit 3 платформи перебирає всі класи APK, і система зупиняє процес ще на старті. Тому `connectedDebugAndroidTest` тут не підходить. JUnit 3 узято, щоб не додавати залежностей.

## Підготовка сцени (`SceneSetup`)

`StartPosition` → `Instruction` (Scan, 5 с) або одразу `Scanning` (Skip) → `Completed` («Success») → `ReadyForPlacement` (`confirm()`, OK). `restart()` повертає до `StartPosition` з 0 % лише з `Instruction` і `Scanning`: у редакторі перезапуску немає. `reset()` — те саме з будь-якого кроку для нової AR-сесії (збій, перестворена активність).

- `onFrame(час, поза)` — на кожен кадр; поза `null`, коли трекінг не встановлено, і один раз на паузі сесії. Без пози не рахуються ні прогрес, ні 5 с інструкції, ні час «поза сіткою»: після обмеженого трекінгу чи фону відлік продовжується, тож екран власного таймера не тримає.
- Параметри референсу — у `ScanGridSpec`: сітка 4 × 4 м за 2,5 м від телефона, центр на 0,5 м нижче камери, слід центра екрана ≈ 0,53 м завширшки. 100 % прогресу — це 97 % покритих комірок.
- Поза сіткою: через 3 с `LOOK_AT_SCANNED_AREA`, ще через 10 с `OFFER_RESTART`. Якщо водночас є підказка трекінгу, показуй її.
- Сценарії тестів — `src/test/resources/scene_setup.json`, спільні з iOS-частиною `ar_bridge` (KAN-86); формат описано в полі `about`.

## AR-сесія нового дизайну (`ArSession`)

```kotlin
@HiltViewModel
class ArViewModel @Inject constructor(sessions: ArSessionFactory) : ViewModel() {
    private val session = sessions.open()      // session.state: StateFlow<ArSessionState>
    override fun onCleared() = session.close()
}
```

На екрані — перегляд, а поверх нього картки й кнопки:

```kotlin
Box(Modifier.fillMaxSize()) {
    ArSessionView(session, Modifier.fillMaxSize())
    ArControls(state, onAction)                // «Starting» і помилка — непрозорі
}
```

- Тримай `ArSessionView` у композиції весь час, поки екран відкрито, також під «Starting» і помилкою: він веде сесію, ставить її на паузу у фоні й не дає екрану гаснути.
- Перегляд забирає лише дотики, що почалися на розміщеній моделі, решта йде до екрана. З `FakeArSession` і в `@Preview` він чорний, SceneView не запускається.
- Перестворена активність (тема, шрифт чи мова системи) повертає на стартову позицію з 0 %: SceneView створює ARCore-сесію всередині перегляду, а в новій сесії інші координати.

| `ArSessionState` | Що показувати |
| --- | --- |
| `Starting` | «Starting» |
| `Running(tracking, setup)` | крок `setup` (`SceneSetupState`); якщо `tracking` не `NORMAL` — підказку трекінгу замість картки кроку |
| `Failed(error)` | помилка з `retry()` і Close; `RUNTIME_FAILED` — сесія зупинилася, решта — не запустилася |

- Команди: `scan()` і `skip()` лише з `StartPosition(actionsEnabled = true)`, `confirm()` — OK після `Completed`, `restart()` — на 0 % з `Instruction` і `Scanning`. Команда, що не підходить до кроку, нічого не робить.
- Перед відкриттям перевір профіль і дозвіл на камеру: сесія його не запитує. Без дозволу, також відкликаного у фоні, буде `CAMERA_PERMISSION_DENIED`.
- Фон і дзвінок екран не обробляє: якщо активність та сама, крок і прогрес лишаються, `tracking` стає `INITIALIZING`. 10 с без зображення камери — `CAMERA_UNAVAILABLE` на старті або `RUNTIME_FAILED` пізніше.
- `startViewSnapshot()` — JPEG лише в памʼяті, до `restart()`, збою чи `close()`. Не пиши його у файл, лог чи звіт.
- Правила — в `ArSessionModel`, ті самі, що в `ArSessionModel.swift` плагіна `ar_bridge`; API за змістом збігається з `ArSession` у Dart.

Для тестів екрана — `FakeArSession`: `testImplementation(testFixtures(project(":core:ar")))`. Команди рухають кроки, `emit` грає роль телефона:

```kotlin
val session = FakeArSession()
session.emit(SceneSetupState.StartPosition(actionsEnabled = true))
session.scan()                                            // Instruction
session.emit(SceneSetupState.Scanning(progressPercent = 25), ArTracking.INSUFFICIENT_LIGHT)
```

## Розміщення моделей (`ArPlacement`)

Працює після кроку `ReadyForPlacement`. Екран передає локальний GLB, який пройшов `ModelFileChecker`, і тип поверхні; про каталог і мережу модуль не знає.

```kotlin
val placement = session.placement
placement.add(ArModel(id = modelId, file = glb, surface = PlacementSurface.FLOOR))
placement.state    // StateFlow<ArPlacementState>: mode + items
placement.events   // SharedFlow<ArPlacementEvent>: Placed, Moved, Rotated, Cancelled, Deleted, LoadFailed
```

| `ArPlacementMode` | Панель і команди |
| --- | --- |
| `Idle` | без вибору; `add(model)`. Довге натискання на модель веде в `Selected` |
| `Loading(model)` | та сама панель; `cancel()`. При збої — подія `LoadFailed` і знову `Idle` |
| `Pending(model, reticle)` | очікування вставки; `confirm()` спрацьовує лише з `ReticleState.READY` (0,8 с на тій самій поверхні), інакше повертає `false` — покажи підказку; `cancel()` |
| `Selected(itemId)` | вибрана модель; `delete()`, `done()` |

- `events` не повторюються для нових підписників: збирай їх у ViewModel від її створення, а не на екрані.
- Тримай `ArSessionView` у композиції і під каталогом. Якщо його прибрати, ARCore почне нову сесію, і всі моделі зникнуть.
- `Moved` і `Rotated` — один раз, коли палець відпущено, і лише якщо модель справді зрушила чи повернулася.
- Правила й числа однакові з iOS: `flutter_app/packages/ar_bridge/README.md`, «Placement rules». Спільні сценарії програє `PlacementScenariosTest` плагіна, тож після зміни `placement` запусти і його тести.
- Положення в `items` оновлюється після вставки й наприкінці жесту, тож «незбережені зміни» — це інший список `items`. Уточнення якорів ARCore сюди не потрапляють.
- `ItemPose` — метри й кут навколо вертикалі в координатах поточної ARCore-сесії. Моделі показуються 1:1; початок координат файлу — точка кріплення (`contracts/openapi.yaml`).
- Після збою сесії `items` лишаються до `retry()`, щоб екран міг попередити про втрату.
- Прозорість: `PlaceableGlb` робить у `cacheDir` тимчасову копію з `alphaMode = BLEND`, бо рушій вибирає змішування під час завантаження. Копія видаляється одразу після нього.
- Ще немає: предмет на предметі й заміна (6.2), оклюзія, вимкнення жестів під час запису.

Для тестів екрана — `FakeArSession().placement`: `finishLoading()`, `failLoading()`, `aim(ReticleState.READY)`, `select(id)`.

## Сканування кімнати за кутами (`RoomScan`)

```kotlin
private val scan = scans.open(LengthUnits.METRIC)   // RoomScanFactory; одиниці — за регіоном
scan.state: StateFlow<RoomScanState>
scan.close()                                        // на кожному виході, до навігації
```

| `RoomScanState` | Що показувати |
| --- | --- |
| `Starting`, `Failed(error)` | завантаження; помилка з `retry()` і Close |
| `Tips` | поради, `start()` |
| `Scanning(step, hint, …)` | сканування, див. кроки |
| `Interrupted` | `restart()` і Close; кутів уже немає |
| `Finished(model)` | обробка й «Scan preview»; `restart()` |
| `ProcessingFailed` | помилка обробки, `restart()` |

| `ScanStep` | Команди |
| --- | --- |
| `Corners(reticle)` | `mark()` ставить кут або замикає контур, `undo()` |
| `Outline` | контур замкнено: `setWallHeight()`, `addOpening()`, `editOpening()`, `deleteOpening()`, `finish()`, `undo()` |
| `MarkingOpening` | `mark()` двічі: протилежні кути отвору на стіні; `undo()`, `cancelOpening()` |
| `EditingOpening(opening, isNew)` | шторка з розмірами: `saveOpening()`, `deleteOpening()`, `cancelOpening()` |

- Команди повертають причину відмови (`MarkProblem`, `OpeningProblem`) або `null`; `undo()` — скільки отворів зникло разом зі стіною. Команда, що не підходить до кроку, нічого не робить.
- Усі довжини в метрах. Висоту й розміри отворів округлено до 1 см або 1 дюйма: показане значення дорівнює збереженому.
- Усі пороги — в `RoomScanSpec`, до уточнення на телефоні. Обробка миттєва, тривалість стану обробки вирішує екран.
- Підлога — найнижча з великих горизонтальних площин, щонайменше на 0,7 м нижче телефона. Приціл рахується на нескінченній площині підлоги: біля стін ARCore її не домальовує.
- **Критерій остаточної втрати трекінгу:** стан камери ARCore не `TRACKING` 15 с поспіль (за часом кадрів), поки користувач ставить кути чи позначає отвір, після того як трекінг уже встановився в цьому скані. Тоді `Interrupted`. У кроках `Outline` і `EditingOpening` камера не потрібна, тому втрата трекінгу нічого не скидає. Збій сесії (10 с без зображення), фон, дзвінок і перестворена активність переривають сканування одразу на будь-якому кроці.

На екрані — перегляд, а поверх нього панелі:

```kotlin
RoomScanView(scan, ScanLabels(format, textStyle, background), Modifier.fillMaxSize())
```

- Малює камеру, приціл, кути, стіни, довжини й отвори. Тримай його в композиції до `Finished`, також під помилкою і перериванням, а в перегляді результату прибери: камера зупиниться. Після `restart()` поверни: буде `Starting`, потім сканування без порад. З `FakeRoomScan` він чорний.
- Лінії малює Compose поверх камери за проєкцією ARCore, не SceneView: однакова товщина на будь-якій відстані, знімки в `src/test/snapshots/`.
- Кути тримають якорі ARCore: поки контур відкритий і отворів немає, вони йдуть за уточненнями карти. Після замикання розміри не змінюються.
- На телефоні сканування ще не перевірено.
- Той самий код працює у Flutter через `ar_bridge`. `src/test/resources/guided_scan.json` — вигадана кімната, яку грають тести обох: ті самі точки дають той самий JSON.

Для тестів екрана — `FakeRoomScan`: команди рухають кроки без перевірок, решту задають `emit`, `markProblem`, `openingProblem`, `removedOpenings` і `result`.

## Модель кімнати (`RoomModel`)

- Конструктори перевіряють схему й правила з `contracts/room-model/README.md`, інакше `IllegalArgumentException`. Тож кожен екземпляр можна зберегти.
- `RoomModelJson.write(model)` дає байти файлу, `read(input)` читає не більше 1 МіБ і до розбору. `RoomModelException` — файл пошкоджено, завеликий або новішої версії: скан не відкривай, файл не чіпай. Інший `IOException` — файл не читається.
- Назви, дати й мініатюри скану тут немає: їх тримає сховище. Виклики — не на головному потоці.

## План кімнати (`RoomPlan`)

`RoomPlan(model, style, formatLength)` — елемент Compose; `DrawScope.drawRoomPlan(model, style, lengths)` малює те саме на будь-якому полотні, зокрема для мініатюри. План вписано в доступне місце без повороту. Довжини стоять зовні вздовж стін; підпис, що наклався б на підпис довшої стіни, пропущено. Екрани беруть його звідси, свого не малюють.

Межі висоти стін для підказки в полі — `LengthUnits.wallHeightLimits`.

## Решта

- Вібрацію SceneView (`SceneViewHaptic`, `ARHapticFeedback`) не використовуй: дозвіл `VIBRATE` прибрано.
- Відповідність причин трекінгу й винятків ARCore нашим значенням уже є в `session/ArCoreMapping.kt`.
- `DeviceCapabilityChecker` — `fun interface`, у тестах вистачає лямбди.
- AR не працює в емуляторі: реалізації перевіряються лише на фізичному пристрої.

Команди (з `android/`): `./gradlew :core:ar:testDebugUnitTest :core:ar:lintDebug ktlintCheck detekt`.
