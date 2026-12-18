# Proposal: add-ar-session-setup

Тікет: KAN-30 (фаза 1, хвиля 3). Гілка реалізації: `feat/KAN-30-add-ar-session-setup`.

## Why

Перш ніж ставити меблі, AR-сесія має «побачити» оточення: у референсі новий дизайн починається з кроку «стань у центр кімнати» і сканування сітки перед користувачем з прогресом у відсотках, а вже потім відкривається редактор. Також потрібна однакова поведінка при обмеженому трекінгу, переході у фон і збої сесії. У референсі збій сесії лише друкується в лог, а під час втрати трекінгу користувач не може навіть вийти. `ar-placement` починається зі стану «Ready for placement», який визначає ця зміна.

## What Changes

- Нова можливість `ar-session-setup`: вхід у новий дизайн після передумов, стани запуску сесії, крок стартової позиції, сканування оточення по сітці з прогресом, підказка при погляді поза сітку, вихід до готовності.
- Стан «Ready for placement»: межа з `ar-placement` (з нього стартують розміщення й підказки редактора `onboarding`).
- Спільні стани AR-сесії дизайну: підказки трекінгу з ресурсів застосунку, обмежений трекінг у редакторі (моделі й елементи сховано, вихід доступний, підказка повернутися на стартову позицію), перехід у фон і повернення, збій сесії, екран не гасне, доступність підказок.
- Ці стани діють для кожної AR-сесії дизайну: нового, відновленого (`design-persistence`) і на плані скану (`scan-design-link`). Екран сканування кімнати має власні стани в `room-scan` («Scan session start states», «Scanning guidance hints», «Scan interruption»); ця зміна їх не дублює й до сканування не застосовується.
- Наскрізні правила не дублюються: AR-підтримка, сервіси ARCore, оклюзія, орієнтація — `device-support`; попередження про нижчу точність — `device-support`, `onboarding`; камера — `permissions` («AR and room scanning require only the camera»); офлайн — `connectivity` («On-device features work without connection»); тексти й формат відсотків — `localization`; події й нефатальні звіти — `analytics`.

## Capabilities

### New Capabilities
- `ar-session-setup`: підготовка AR-середовища для дизайну (стартова позиція, сканування оточення з прогресом), стан «Ready for placement» і спільні стани AR-сесії дизайну: підказки трекінгу, втрата й відновлення трекінгу, фон, збій.

### Modified Capabilities
- Немає.

## Рішення техліда

- 2026-12-12, KAN-17: Android — усі пристрої з ARCore; iPhone без LiDAR — лише дизайни з одноразовим попередженням; варіант B і відновлення дизайну за кутами на Android — лише за ADR-006.
- 2026-12-14, ADR-009: лише телефони, портрет; інтерфейс англійською; без certificate pinning (ADR-010).
- 2026-12-15, хвиля 3: фізики немає; оклюзія — лише там, де пристрій її підтримує (`device-support`), на інших — без оклюзії й без помилки; збереження й відновлення дизайну — `design-persistence` (хвиля 4); фото й відео — `media-capture` (хвиля 4).

### Рішення техліда (2026-12-15)

1. Якщо трекінг у редакторі не відновлюється — лише вихід за `ar-placement`, без дії перезапуску сесії (у першому релізі).
2. Retry після збою сесії в редакторі відкидає розміщені моделі; стан помилки попереджає про це до натискання Retry.
3. Екран не вимикається і під час сканування кімнати — це вимога `add-room-scan`; вимога «Screen stays on during AR design sessions» лише посилається на неї.
4. Значення аналітики: `ar_tracking_hint_shown.hint` = `low_light`, `low_features`, `off_grid`; подія `ar_session_cancelled` (`mode` = `new`/`restore`, `stage` = `starting`/`start_position`/`surroundings_scan`) на Cancel чи «назад» на Android до «Ready for placement»; `error_code` = `ar_session_runtime_failed` в `ar_session_failed` для збою запущеної сесії.

Пункти 3 і 4 вносить один тікет KAN-40 одним PR #33, що змінює `add-analytics` і `add-room-scan`.

### Оновлення 2026-12-17 (KAN-41)

Рішення техліда 2026-12-17 (хвиля 4), узгодження з `add-design-persistence` і `add-media-capture`:

1. Нова вимога «Restore session start»: режим `mode` = `restore` — «Starting» → «Restore position» (спосіб повернення на місце — ADR-006, нейтрально) → «Ready for placement» з відновленими моделями; Cancel чи «назад» на Android до готовності з `ar_session_cancelled` (`mode` = `restore`, `stage` = `restore_position`); збій і Retry. Межа: тут — стани AR-сесії, у `design-persistence` («Restore a saved design in AR») — дані дизайну й моделі.
2. «Start view snapshot stays private»: якщо ADR-006 вимагатиме знімок для відновлення, він зберігається приватно разом з дизайном (`design-persistence`); інакше — як раніше.
3. «Limited tracking in the editor»: під час запису відео (`media-capture`) замість дії виходу доступна зупинка запису.
4. «AR session failure»: у режимі `restore` Retry повертає до «Restore session start».

### Оновлення 2026-12-18 (KAN-42)

Рішення техліда 2026-12-18 (хвиля 5), узгодження з `add-scan-design-link`. Межа: стани AR-сесії — тут; кути, мініплан, допуск і «Alignment mismatch» — `scan-design-link`.

1. «New design opens the AR session»: дизайн на скані запускається з плану («Create Design action on the plan») з `design_create_started` `source` = `scan`.
2. «Start position step», «Surroundings scan progress», «Ready for placement state»: для дизайну на скані замість стартової позиції й сканування оточення — «Align with plan» за кутами на Android і iOS («Plan alignment when creating a design»).
3. «Restore session start»: для дизайну на скані «Restore position» — вирівнювання за кутами («Restore a linked design»); автоматичний режим iOS — ADR-006.
4. «Exit before the session is ready»: `stage` = `plan_alignment`; сесія, відкрита з плану, повертає на план («Return to the plan from the editor»).
5. Нова вимога «Plan alignment session states» (ревʼю PR #44): стани сесії дизайну на скані зведено в одну вимогу; для сесії з плану Close після збою веде на план, Retry — знову до вирівнювання («Return to the plan from the editor», «Plan alignment across interruptions»). «AR session failure» посилається на неї.
6. Нова вимога «AR session failure while recording»: правило збою під час запису відео (рішення координатора 2026-12-17) винесено з «AR session failure» без змін змісту, щоб вимоги вкладалися в 500 символів; тести перейменовано на `arSessionSetup_arSessionFailureWhileRecording_*`.
7. Повернуто зміст, втрачений під час скорочень: у «Restore session start» — «до готовності» й підказку повернутися на місце збереження; в «AR session failure» — попередження «до Retry»; у «Start view snapshot stays private» — межу з мініатюрою (`design-persistence`). Виправлено формулювання про заміну сканування оточення в «Surroundings scan progress».

## Свідомі відмінності від референсу

Шляхи відносно `reference/ios-app/Room planner/` (теґ `AppStore-2.0(9)`).

1. **Збій AR-сесії не показується (KAN-18, №10).** `ViewControllers/RealityViewController/RealityViewController+ARSession.swift` при збої лише друкує помилку (`TODO: show error as an alert`), а на екрані відновлення показує налагоджувальний текст «Mapping: … Tracking: …» і системні тексти помилок і трекінгу. Новий продукт показує стан помилки з Retry і Close і лише власні тексти, без налагоджувальної інформації.
2. **AR без доступу до галереї (KAN-18, №7).** Референс не відкриває AR без дозволу на фото. Новий продукт вимагає лише камеру (`permissions`, уже виправлено там).
3. **Вихід заблоковано під час втрати трекінгу (знайдено аналітиком).** У редакторі при обмеженому трекінгу ховається весь інтерфейс, разом з кнопкою виходу, а системна дія «Start Over» підказки нічого не робить. Новий продукт лишає вихід доступним.
4. **«Tracking lost» замість «дивись на сітку» (знайдено аналітиком).** Під час сканування оточення референс пише «Tracking lost!», коли користувач просто відвів камеру від сітки, а справжню втрату трекінгу не помічає, і прогрес може рахуватися зі зсувом. Новий продукт розрізняє ці випадки й не рахує прогрес без трекінгу.
5. **Skip ставить сітку від точки відкриття екрана (знайдено аналітиком).** Після Skip сітка привʼязується до місця, де сесія почалася, а не до поточного положення, і може опинитися поза полем зору. Новий продукт ставить сітку від поточного положення і для Scan, і для Skip.
6. **Фіксована затримка 2 с (знайдено аналітиком).** Scan і Skip активуються за таймером, а не за готовністю трекінгу. Новий продукт активує їх, коли трекінг встановлено.
7. **Системні підказки трекінгу.** Референс показує системний оверлей iOS і тексти трекінгу мовою ОС. Новий продукт показує власні підказки з ресурсів однаково на iOS і Android (`localization`, «Platform messages are not shown verbatim»).

Параметри референсу для калібрування (`ar-dev`, tasks 5.1): сітка 4 × 4 м вертикально, 2,5 м перед камерою, центр на 0,5 м нижче камери; сканування завершується при покритті ≈97 %; інструкція перед сіткою — 5 с.

## Відкриті питання

- Немає.

## Impact

- Компоненти: `android` (`core/ar`, екран сесії дизайну), `flutter` (екрани й стани поверх AR-перегляду з плагіна AR-мосту, iOS і Android), `ar`. Бекенд не зачеплено.
- API-контракт не змінюється.
- `analytics`: використовуються `screen_view` (`ar_session_setup`, `ar_editor`), `design_create_started` (`source` = `blank`, у момент відкриття екрана AR-сесії нового дизайну), `ar_session_ready`, `ar_session_failed`, `ar_tracking_hint_shown`, `ar_session_cancelled`; значення з пункту 4 рішень — KAN-40 (PR #33).
- Знімок стартового виду — лише в памʼяті чи приватному кеші, видаляється при виході з AR-сесії (вимога «Start view snapshot stays private»).

## Поза обсягом

- Розміщення, вибір, переміщення, заміна, видалення моделей, вихід з редактора з підтвердженням — `ar-placement`; каталог — `model-catalog`.
- Збереження, відновлення дизайну, готовність сесії до збереження, мініатюра — `design-persistence` (хвиля 4, ADR-006); фото й відео — `media-capture` (хвиля 4); дизайн на плані скану — `scan-design-link` (хвиля 5).
- Стани сканування кімнати — `room-scan`.
