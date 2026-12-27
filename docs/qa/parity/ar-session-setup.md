# Паритетні кейси: AR-підготовка (зріз 6, KAN-89)

Вимоги: [`add-ar-session-setup`](../../../openspec/changes/add-ar-session-setup/specs/ar-session-setup/spec.md) (13) і 13 наскрізних рядків зрізу 6 з `add-permissions`, `add-device-support`, `add-analytics`, `add-localization`, `add-onboarding`, `add-gallery` — разом 26 рядків матриці. Кейси `gallery` «Create actions» — у [`gallery.md`](gallery.md) (CR-1…CR-4). Правило закриття — [ADR-011](../../adr/ADR-011-phase-3-slices.md) п. 3.

## Звідки позначки

- Код: `main` `1ab639a`; CI зелений (Android, Flutter, golden, збірка iOS).
- **P** — Pixel 6 (є Depth API), нативний і Flutter, збірка `1ab639a`, KAN-89 коментарі 10090, 10092, 10093. Повний шлях, фон, повторний вхід, тема й шрифт 1.3 посеред сканування, дві відмови в камері → Settings → AR. «Restart» і «Skip» — зі слів техліда, у журналі їх не видно.
- **I** — iPhone 16 Pro (є LiDAR), Flutter, та сама збірка, список із 7 пунктів зі слів техліда без журналу (10091; відмова в камері — 10094). **I0** — перший прогін там само на старішій збірці `1df2646` (10084); підказки трекінгу після нього не мінялись.
- Очікувані результати взято з OpenSpec. Референс (`reference/ios-app`) для AR окремо не звірявся й не запускався.
- Swift: CI тести плагіна не запускає. 2026-12-27 запущено лише `SceneSetupTests` (спільні сценарії `scene_setup.json`, пройшов) — разовим пакетом на macOS із `SceneSetup.swift`, `ScanGrid.swift` і `SceneSetup.Step.wire`. `ArSessionTests` і `DeviceCapabilityProfileTests` не запускались і не зараховуються.
- Android- і Flutter-тести окремо не запускались (покладаємось на CI); це JVM- і widget-тести з фейками, E2E для AR немає.

Позначки: ✅ пройдено вручну · «авто» — лише автотест цього сценарію · 🟡 частково · «нп» — не перевірено · «зріз N» — чекає зрізу N і не рахується. Події аналітики всередині сценаріїв: `ar_tracking_hint_shown` — рядок «AR tracking hint events»; решта AR-подій — зріз 13, `screen_view`, `dialog_shown`, `nonfatal` — зріз 5.

Скорочення тестів (у назвах опущено префікс `<spec>_<вимога>_`). Android: `VM` = `ArEntryViewModelTest`, `CPT` = `CameraPermissionTest`, `CST` = `CameraScreensTest`, `AES` = `ArEntryScreenTest` (`feature/ar-entry`); `SS`, `SR`, `SVM` = `ArSession{Screen,Route,ViewModel}Test` (`feature/ar-session-setup`); `SM` = `ArSessionModelTest`, `SSU` = `SceneSetupTest` + `scene_setup.json`, `CM` = `ArCoreMappingTest`, `AV` = `ArSessionViewTest`, `INS`, `CAP` = `ArServicesInstallerTest`, `ArCoreCapabilityCheckerTest` (`core/ar`); `NAV` = `ArNavigationTest` (`app`). Flutter: `EC`, `EH` = `ar_entry_{controller,host}_test`, `FS` = `ar_session_screen_test`, `PS` = `camera_permission_service_test`. Flutter Android бере AR-логіку з `core/ar`, тому `SSU`, `SM`, `CM` рахуються і для нього.

## ar-session-setup

Колонки: **A** — нативний Android, **I** — Flutter iOS, **F** — Flutter Android.

| Кейс і сценарій | Кроки → очікування | A | I | F | Доказ |
|---|---|---|---|---|---|
| **AS-1 New design opens the AR session** | | | | | |
| На підтримуваному телефоні | «+» → «Add new design» → «Starting» | ✅ | ✅ | ✅ | P, I; `NAV` afterTheEntryChecks |
| Camera denied | Відмовити → AR не відкривається, правила `permissions` | ✅ | ✅ | ✅ | P, I |
| New design on a scan | «Create Design» на плані | зріз 13 | зріз 13 | зріз 13 | |
| Offline | Режим «літак» → так само, як з мережею | нп | нп | нп | |
| **AS-2 AR session start states** | | | | | |
| Session starts | «Starting» → стартова позиція поверх камери | ✅ | ✅ | ✅ | P, I; `SS` startingThenStartPosition, `FS` sessionStarts |
| Camera is busy | Камера зайнята → помилка з «Retry», «Close» | нп | нп | нп | логіка: `SM` cameraIsBusy; потрібен телефон |
| Retry after the camera is released | Звільнити, «Retry» → стартова позиція | нп | нп | нп | логіка: `SM` retryAfterTheCameraIsReleased; `FS` failure_retryAndClose |
| Close from the start error | «Close» → головний екран, дизайну немає | авто | авто | авто | `SS` exitBeforeTheSessionIsReady_systemBack, `FS` failure_retryAndClose |
| **AS-3 Start position step** | | | | | |
| Actions wait for tracking | Scan, Skip неактивні до трекінгу | авто | авто | авто | `SS` waitsForTracking, `FS` actionsWaitForTracking |
| Scan with instruction | Scan → 5 с інструкції, 0 % → сітка | ✅ | ✅ | ✅ | P, I |
| Instruction countdown pauses | 2 с → фон → назад → ще 3 с | авто | авто | авто | `SSU` (I: Swift `SceneSetupTests`, 2026-12-27) |
| Skip after walking 2 m | Skip → сітка одразу перед телефоном | ✅ | ✅ | ✅ | P, I; `SSU` skipTheInstructionAfterWalking |
| Design on a scan skips it | | зріз 13 | зріз 13 | зріз 13 | |
| **AS-4 Surroundings scan progress** | | | | | |
| Progress grows | Вести центром по сітці → % росте, комірки зникають | ✅ | ✅ | ✅ | P, I |
| Scan completed | «Success», OK → «Ready for placement» | ✅ | ✅ | ✅ | P, I |
| Tracking limited at 40 % | Різкий рух → підказка, прогрес стоїть | авто | авто | авто | `SSU` trackingLimitedDuringTheSurroundingsScan |
| Offline | Прогрес і «Success» без мережі | нп | нп | нп | |
| **AS-5 Looking away from the scan grid** | | | | | |
| Hint after looking away | 3 с повз сітку → підказка | ✅ | ✅ | ✅ | P, I, I0 |
| Back to the grid | Повернутись → прогрес росте далі | авто | авто | авто | `SSU` backToTheGrid |
| Restart offered | 10 с → «Restart» → стартова позиція, 0 % | ✅ | ✅ | ✅ | P, I; `SS` hintThenRestart, `FS` lookingAwayFromTheScanGrid_restart |
| **AS-6 Exit before the session is ready** | | | | | |
| Cancel during the surroundings scan | «Cancel» → головний екран; новий вхід з 0 % | ✅ | ✅ | ✅ | P, I; `NAV` exitClosesAndTheNextEntryIsNew |
| Android back before ready | «Назад» без підтвердження | авто | — | авто | `NAV` те саме, `FS` androidBack (iOS: iosNoSwipeBack) |
| Cancel while starting | «Cancel» на «Starting» | авто | авто | авто | `NAV` те саме, `FS` cancelWhileStarting |
| Cancel during plan alignment | | зріз 13 | зріз 13 | зріз 13 | |
| **AS-7 Ready for placement state** | | | | | |
| Editor becomes ready | OK → «Your scene is ready»; дії редактора — зріз 7a | ✅ | ✅ | ✅ | P, I; `SS` messageForThreeSeconds, `FS` yourSceneIsReady |
| No placement before ready | Торкання під час сканування нічого не розміщує | ✅ | ✅ | ✅ | P, I: дій редактора немає |
| Return from the catalog | | зріз 7a | зріз 7a | зріз 7a | |
| **AS-8 Tracking guidance hints** | | | | | |
| Excessive motion | Різкий рух → «сповільніться» | авто | ✅ | авто | I0; `CM` everyArCoreReasonHasAHint, `FS` replaceTheCard |
| Low light, `uk-UA` | Темно → англійська підказка з ресурсів | нп | 🟡 | нп | I0: темна кімната, мову не записано |
| Few features | Однотонна стіна → «поверхні з текстурою» | авто | ✅ | авто | I0; `CM` те саме |
| Hint disappears | Трекінг відновився → підказки немає | авто | 🟡 | авто | `CM` hintDisappearsAfterRecovery; I0 не записано |
| **AS-9 Start view snapshot stays private** | | | | | |
| Deleted on exit | Вийти → знімка немає | авто | авто | авто | `SM`, `ar_session_test` snapshotDeletedOnExit |
| Not in the gallery | Відкрити Фото після сесії | нп | нп | нп | за кодом знімок лише в памʼяті |
| After process death | Android: фон, убити процес, кеш порожній | нп | — | нп | за кодом так само |
| Not in reports | Звітів ще немає | зріз 5 | зріз 5 | зріз 5 | |
| Kept / deleted with the design | | зріз 11 | зріз 11 | зріз 11 | |
| **AS-10 Backgrounding and returning** | | | | | |
| Background during the surroundings scan | Фон ~10 с → той самий % | ✅ | ✅ | ✅ | P (10092), I |
| Background in the editor (моделі) | | зріз 7a | зріз 7a | зріз 7a | |
| Incoming call on iOS | Прийняти й завершити дзвінок | — | нп | — | |
| Process killed (моделі) | Звичайний запуск, дизайну немає | зріз 7a | — | зріз 7a | частково: `SR` restoredProcessLeavesAtOnce |
| **AS-11 AR session failure** | | | | | |
| Fails during the scan | Помилка з «Retry», «Close», без системного тексту | авто | авто | авто | `SM` sessionFailsDuringTheSurroundingsScan, `SS` replacesTheCamera, `FS` failure_retryAndClose |
| Retry after failure | «Starting» → стартова позиція, 0 % | авто | авто | авто | `SVM` retryStartsAgain, `ar_session_test` retryAfterFailure |
| Offline | Той самий стан | нп | нп | нп | |
| Failure in the editor; Retry discards models | | зріз 7a | зріз 7a | зріз 7a | збій під час запису — зріз запису |
| **AS-12 Screen stays on** | | | | | |
| Idle during the scan | Тайм-аут 30 с, 60 с без дотиків → не гасне | нп | нп | нп | `SR` onlyWhileShown (прапорець, не телефон); для iOS тесту немає |
| Timeout restored after exit | Вийти, чекати → гасне | авто | нп | авто | `AV` timeoutRestoredAfterExit (`keepScreenOn`) |
| **AS-13 AR session hints are accessible** | | | | | |
| Hint announced | TalkBack / VoiceOver, дивитись повз сітку | нп | нп | нп | семантика: `FS` androidLiveRegion, iosAnnounces |
| Largest font | Помилка при найбільшому шрифті: кнопки досяжні | авто | авто | авто | `ArCardsTest` stoppedFont, `SS` largestFont, `FS` largestFont |

## permissions

| Кейс і сценарій | Кроки → очікування | A | I | F | Доказ |
|---|---|---|---|---|---|
| **PR-1 Only at the moment of need** | | | | | |
| First launch asks nothing | Чисте встановлення, онбординг, головний → жодного запиту | нп | нп | нп | |
| Camera requested when AR starts | «+» → пояснення → запит | ✅ | ✅ | ✅ | P, I0 |
| Viewing a floor plan | | зріз 9 | зріз 9 | зріз 9 | |
| Offline | Пояснення й запит без мережі | нп | нп | нп | |
| **PR-2 Explanation precedes the first request** | | | | | |
| Explanation → request; grant continues | «Continue» → запит → «Allow» → AR без повторного натиску | ✅ | ✅ | ✅ | P, I; `VM` grantContinuesTheAction, `EH` grant |
| Denial cancels quietly | «Don't allow» → попередній екран | ✅ | ✅ | ✅ | P, I; `PS` androidFirstDenialIsQuiet, iosDenialIsQuiet |
| iOS cannot skip | Лише «Continue», жести не закривають; англійський purpose string | — | авто | — | `EH` iosHeld, `permissions_config_test` |
| Android back closes | «Назад» → без системного запиту | нп | — | авто | `EH` back; нативний: тесту немає (`CameraScreens.kt:50`) |
| **PR-3 Repeated request after a denial** | | | | | |
| iOS repeated | Повторити → діалог Settings | — | ✅ | — | I |
| Android asks again | Одна відмова → пояснення й запит | ✅ | — | ✅ | P |
| Android permanent denial | Дві відмови → діалог Settings | ✅ | — | ✅ | P; `CPT` noRationaleAfterADenialNeedsSettings |
| Android dismissed request is not a permanent denial | Перший запит закрити поза вікном, повторити → пояснення й запит, не Settings | авто | — | авто | `VM` secondRefusalInARowOffersSettings, `PS` androidSecondRefusalInARowLeadsToSettings |
| Android request dismissed twice in a row offers Settings | Закрити вдруге → одразу Settings; «Cancel», повторити → пояснення й запит; лічба заново після дозволу, відмови, Settings | авто | — | авто | `VM` той самий і refusalsAreCountedAnew; `PS` те саме (без «Cancel») |
| Android camera turned off in Settings keeps the explanation first | Вимкнути камеру в Settings після наданого доступу (або зайти туди з діалогу й не надати), почати дизайн → пояснення, не одразу діалог; «Continue» без системного запиту → Settings; із затримкою — перша спроба скасовується без діалогу, він зʼявляється в другій | авто | — | авто | `VM` refusedUnaskedOpensTheSettingsDialog, onlyAnAnswerFasterThanAPersonLeadsToSettings; `PS` androidSilentRefusalLeadsToSettings |
| **PR-4 Way to Settings** | | | | | |
| Open Settings | Сторінка застосунку; дія сама не запускається | ✅ | ✅ | ✅ | P, I; `VM` opensSettingsAndDoesNotContinue |
| Cancel | Лишитись на місці | авто | авто | авто | `CST` actions, `EH` outsideTap |
| Page cannot be opened | Повідомлення, де ввімкнути вручну | авто | авто | авто | `VM` те саме, `EC` settingsPageCannotBeOpened |
| Dialog offline | Без мережі так само | нп | нп | нп | |
| **PR-5 Blocked by policy** (повідомлення без «Open Settings») | | | | | |
| iOS restricted | Обмеження Screen Time / MDM | — | авто | — | `EC` permissionBlockedByPolicyIsReportedWithoutSettings_entry |
| Android policy / administrator | Керований пристрій | авто | — | авто | `VM` blocksTheAction, `CPT` beatsAGrantAndADenial, `PS` …_request |
| Restriction lifted | Звичайні правила запиту | авто | авто | авто | `CPT`, `PS` (стан перечитується щоразу) |
| **PR-6 Status checked before every action** | | | | | |
| Granted in Settings | Повернутись → той самий екран | ✅ | ✅ | ✅ | P, I |
| Revoked | Забрати дозвіл → правила відмови, AR не відкривається | авто | авто | авто | `VM` asksAgainAfterSettings, `EC` …_revoked |
| One-time expired | Знову пояснення й запит | авто | — | авто | `CPT` aGrantForgetsTheDenial |

PR-3: рішення техліда 2026-12-27 — поведінку коду лишаємо (закритий двічі запит і камера, вимкнена в Settings, не є розбіжностями). Нові сценарії уточнює архітектор у гілці `docs/KAN-83-dismissed-camera-request` (`b8fc51f`); у `main` їх ще немає. На телефоні ні закриття запиту, ні вимкнену в Settings камеру окремо не перевіряли, а поведінку визначає відповідь ОС, яку тести лише імітують.

## device-support, analytics, localization, onboarding

| Кейс і сценарій | Кроки → очікування | A | I | F | Доказ |
|---|---|---|---|---|---|
| **DS-1 ARCore services install and update** | | | | | |
| Not installed / outdated, accepts | Пропозиція → встановлення → AR | авто | — | авто | `INS`, `VM` readyContinuesTheStartedAction, `EC` installedThenContinues |
| Declines; installation fails | Пояснення; «Retry» | авто | — | авто | `VM` everyResultHasItsState, `AES` declinedExplains |
| Update needed offline | Офлайн-стан із «Retry» | авто | — | авто | `INS` updateNeededWhileOffline, `EC` offline |
| iOS needs none | | — | — | — | колонка iOS у матриці «—» |
| **DS-2 Unsupported device state** | | | | | |
| Android not ARCore-capable | Стан «не підтримується», без встановлення | авто | — | авто | `VM` everyProfileHasItsState, `EH` okGoesBack |
| iPhone without AR tracking | Те саме (лише підроблений профіль) | — | авто | — | `EC` unsupported |
| Known offline | «Не підтримується», не офлайн | авто | — | авто | `CAP` unsupportedResultKnownOnDeviceOffline |
| **DS-3 Designs mode on every supported device** | | | | | |
| iPhone з LiDAR і без | Дизайни й «+» | — | ✅ | — | I; симулятор без LiDAR (`gallery.md` TB-2) |
| Android з ARCore | Те саме | ✅ | — | ✅ | P |
| ARCore services missing | Видно; запуск веде до встановлення | ✅ | — | ✅ | емулятор (`gallery.md` SC-4), `VM` install |
| Offline | Локальні дизайни, «+» доступна | ✅ | нп | ✅ | `gallery.md` MS-4, LD-5 |
| **AN-1 AR tracking hint events** | `ar_tracking_hint_shown` за згодою | нп | нп | нп | реалізації немає в жодному клієнті |
| **LC-1 Platform messages are not shown verbatim** | | | | | |
| Hint on `uk-UA` | Див. AS-8 | нп | 🟡 | нп | |
| Unexpected system error | Власне повідомлення; у release-лозі лише тип і код | 🟡 | авто | 🟡 | A, F: розбіжність D-1; I: `FS` failure_retryAndClose, `ar_bridge` нічого не логує |
| Permission explanation iOS / Android | Свій екран мовою інтерфейсу, системний діалог мовою ОС | ✅ | ✅ | ✅ | P, I0 |
| **ON-1 Lower-accuracy warning** (потрібен телефон без Depth API чи LiDAR) | | | | | |
| iPhone without LiDAR | Попередження до пояснення камери, без сканів | — | авто | — | `EC` iosWarningBeforeTheCamera |
| Android no Depth; camera just granted | Попередження після дозволу, перед AR | авто | — | авто | `VM` gotItRecordsAndOpens, `EC` androidCameraHasJustBeenGranted |
| Camera denied / after acknowledgement | Не показується вдруге | авто | авто | авто | `VM`, `EC` cameraDeniedAfterAcknowledgement |
| Device with depth data | Попередження немає | ✅ | ✅ | ✅ | P, I |
| Profile not determined | Спершу сервіси й камера | авто | — | авто | `VM`, `EC` androidDepthStillUnknown |
| Back / single exit on iOS | A: «Назад» скасовує; I: лише «Got it» | авто | авто | авто | `VM` closedWithoutGotItShowsAgain, `EH` exits |
| Offline | Без мережі так само | нп | нп | нп | |
| Acknowledgement cannot be saved | AR відкривається; наступного разу знову | нп | 🟡 | 🟡 | Flutter: `local_flag_test` cannotBeSaved лише для прапорця; нативний: тесту немає |

## Розбіжності

**D-1. `localization` «Platform messages are not shown verbatim», сценарій «Unexpected system error» (нативний і Flutter Android).** `android/core/ar/src/main/kotlin/com/roomplannerar/core/ar/capability/DeviceCapabilityChecker.kt:36` і `ArServicesInstaller.kt:52` передають у `Log.w` увесь `Throwable` (виклики: `:60`, `:73` і `:72`). `proguard-rules.pro` логів не вирізає, тож у release-лог потрапляють текст системного винятку і стек. На екрані користувач цього не бачить; наслідок — довільний системний текст у діагностичному лозі, що вимога забороняє. Release-збірку не запускали, висновок за кодом. Баг у Jira не створено.

## Чому рядки матриці не ✅

| Рядок | A | I | F |
|---|---|---|---|
| AS-1; AS-4 | офлайн | офлайн | офлайн |
| AS-2 | зайнята камера, «Retry» | те саме | те саме |
| AS-8 | підказки на телефоні не бачили; `uk-UA` | `uk-UA`, зникнення | як A |
| AS-9 | галерея телефона, смерть процесу | галерея | як A |
| AS-10 | ✅ | дзвінок | ✅ |
| AS-11 | помилку сесії на телефоні не бачили; офлайн | те саме | те саме |
| AS-12 | тайм-аут 30 с | тайм-аут, вихід | тайм-аут 30 с |
| AS-13 | TalkBack | VoiceOver | TalkBack |
| PR-1 | перший запуск, офлайн | те саме | те саме |
| PR-2 | «Назад» на поясненні: ні тесту, ні прогону | ✅ | ✅ |
| PR-3 | на телефоні: закриття запиту, вимкнена камера | ✅ | як A |
| PR-4 | офлайн | офлайн | офлайн |
| PR-5 | вручну не бачили | те саме | те саме |
| DS-1 | справжнього встановлення ARCore не було | — | як A |
| DS-2 | стан на пристрої не бачили | лише підроблений профіль: на iPhone вручну недосяжний | як A |
| DS-3 | ✅ | офлайн | ✅ |
| AN-1 | ❌ не реалізовано (механізм аналітики — зріз 5) | ❌ | ❌ |
| LC-1 | D-1, `uk-UA` | `uk-UA` | D-1, `uk-UA` |
| ON-1 | немає телефона без Depth API; офлайн; запис не вдається | немає iPhone без LiDAR; офлайн | як A |

У всіх трьох колонках ✅: PR-6, `gallery` CR, AS-3, AS-5, AS-6, AS-7.

## Прогін на телефонах (для техліда)

Pixel 6 — обидва застосунки; iPhone 16 Pro — Flutter. Результат кожного кроку записати окремо.

| № | Телефон | Крок → очікування | Закриває |
|---|---|---|---|
| 1 | обидва | Чисте встановлення, пройти до головного екрана: жодного запиту дозволу | PR-1 |
| 2 | обидва | Режим «літак»: новий дизайн → пояснення, запит, відмова, ще раз → шлях у Settings; дозволити, повний скан до «Ready» | PR-1, PR-4, AS-1, AS-4, DS-3 |
| 3 | обидва | Тримати камеру зайнятою іншим застосунком (напр. відеодзвінок у вікні), почати дизайн → помилка; звільнити, «Retry» | AS-2, AS-11 |
| 4 | обидва | Мова системи українська: різкий рух, темрява, біла стіна → англійські підказки, зникають після відновлення | AS-8, LC-1 |
| 5 | обидва | Тайм-аут екрана 30 с, 60 с не торкатись під час скану → не гасне; вийти → гасне | AS-12 |
| 6 | обидва | TalkBack / VoiceOver: дивитись повз сітку → підказку озвучено | AS-13 |
| 7 | обидва | Після сесії відкрити Фото: знімка немає. Pixel: фон під час скану, змахнути зі списку, запустити → головний екран | AS-9 |
| 8 | Pixel | Чисте встановлення: двічі поспіль закрити системний запит тапом поза ним (після першого знов пояснення, після другого Settings; «Cancel», повторити → пояснення). На поясненні натиснути «Назад» | PR-3, PR-2 |
| 9 | Pixel | Вимкнути камеру в Settings телефона, почати дизайн → пояснення, «Continue», діалог Settings (з першої чи другої спроби — записати) | PR-3 |
| 10 | iPhone | Прийняти дзвінок під час AR і завершити → сесія триває | AS-10 |
| 11 | обидва | Screen Time (iOS) / Test DPC (Android): камеру вимкнено → повідомлення без «Open Settings» | PR-5 |

Без іншого обладнання не закрити: DS-1 (телефон, де можна видалити чи застарити Google Play Services for AR — на Pixel 6 варто спробувати), DS-2 (пристрій без ARCore), ON-1 (телефон без Depth API, iPhone без LiDAR). Ніде не перевіряли також шрифт 200 %, зменшення анімації та release-збірку з R8.

## Прогалини в автотестах

- Нативний: «Назад» на поясненні камери; «Acknowledgement cannot be saved» на рівні входу в AR; release-лог без системного тексту.
- iOS: CI не запускає Swift-тести плагіна; `isIdleTimerDisabled` не покрито; зіставлення причин ARKit з підказками лише в незапущеному `ArSessionTests`.
- Flutter: «Cancel» після другого закритого запиту; «Acknowledgement cannot be saved» на рівні входу.
- Усі клієнти: офлайн-сценарії AR без власних тестів; E2E (Compose UI Test, Maestro, patrol) для AR-входу немає.
