# Tasks

`openapi.yaml` не змінюється, бекенд не зачеплено: скани лише на пристрої. Назви тестів — `roomScan_<requirementInLowerCamel>_<scenario>`, напр. `roomScan_guidedCornerCapture_closedOutline`. Тексти — з ресурсів (`localization`), події — за каталогом `analytics`.

## 1. architect

- [x] 1.1 `contracts/room-model.schema.json` за вимогою «Saved scan content»: стіни з висотою, отвори (тип, ширина, висота, положення, висота підвіконня), обʼєкти (категорія з «інше», габарити, положення, поворот), метри, площина підлоги, напрямок осей; товщина стіни опційна. Окремий PR перед іншими задачами. Перевірка: приклади iOS-скану з обʼєктами й Android-скану без обʼєктів проходять валідацію
- [ ] 1.2 Значення `scan_mode` для керованого сканування, `error_code` для обробки й переривання, `dialog_type` для підтвердження відкинути скан — у `add-analytics`, KAN-39 (окремий PR). Перевірка: KAN-39 змерджено, клієнти беруть значення з каталогу

## 2. ui-designer

- [ ] 2.1 Макети: поради, завантаження й помилка запуску, автоматичне сканування (iOS), кероване сканування з прицілом, кутами, довжинами, полем висоти й отворами (Android), підказки, підтвердження відкинути скан, переривання, обробка, «Scan preview», помилка обробки, діалог назви з помилкою, збереження й брак місця. Перевірка: фрейм на кожен стан, посилання в `docs/design/`

## 3. android-dev

- [ ] 3.1 Локальне сховище сканів у приватному внутрішньому сховищі застосунку (не спільному чи зовнішньому); файли називаються згенерованим ідентифікатором, назва скану — лише поле даних; поведінка бекапу — за `design-persistence`. Атомарний запис моделі, назви, дати й мініатюри; без мініатюри — збереження все одно; брак місця чи інша помилка запису — помилка без часткового запису. Перевірка: тести `roomScan_saveScanOnDevice_*` (зокрема `doubleTapOnSave`, `savedScanSurvivesRestart`, `saveOffline`, `notEnoughStorage`, `writeError`), `roomScan_savedScanContent_*`
- [ ] 3.2 Навігація: вкладка Scans → передумови (`device-support`, `permissions`) → екран сканування; після збереження — план, «назад» — вкладка Scans; результат і назва переживають перехід у фон, а після завершення процесу до збереження відкидаються. Перевірка: тести `roomScan_startANewScan_*`, `roomScan_saveScanOnDevice_scanSaved`, `roomScan_unsavedResultAcrossBackgrounding_*` (зокрема `appSentToBackgroundInPreviewOrNaming`, `processKilledBeforeSave`)
- [ ] 3.3 Екран не гасне за тайм-аутом від старту сесії сканування до «Scan preview» чи виходу, далі — системна поведінка (KAN-40). Використовувати прапорець вікна `FLAG_KEEP_SCREEN_ON` або `Modifier.keepScreenOn`, а не `WakeLock`, без дозволу `WAKE_LOCK`. Прапорець знімається при виході і переході в «Scan preview». Перевірка: тест `roomScan_startANewScan_screenStaysOnWhileScanning`; у злитому маніфесті немає `WAKE_LOCK`

## 4. flutter-dev

- [x] 4.1 Екрани порад, станів запуску, перегляду (Close з підтвердженням відкинути скан на iOS і Android; жест «назад» на iOS не закриває, на Android — підтвердження), помилки обробки (Restart і Close без підтвердження), діалогу назви (3–30 графем, обрізання пробілів, ліміт 30), збереження й помилок; AR — з плагіна AR-мосту. Перевірка: widget-тести `roomScan_scanName_*`, `roomScan_scanResultPreview_*`, `roomScan_scanSessionStartStates_*`, `roomScan_preScanTips_*` Стан (KAN-116): готово (`features/room_scan`); події аналітики відкладено (немає Firebase).
- [x] 4.2 Локальне сховище сканів (приватне сховище застосунку, файли за згенерованим ідентифікатором, як 3.1), навігація і збереження стану при переході у фон, як 3.1–3.2. Перевірка: тести `roomScan_saveScanOnDevice_*`, `roomScan_startANewScan_*`, `roomScan_unsavedResultAcrossBackgrounding_*` Стан (KAN-116): сховище, збереження й вхід з вкладки Scans на iOS та Android готові; після збереження відкривається вкладка Scans, бо екрана плану (`floor-plan`) ще немає. Текст діалогу переходу в Settings на шляху до скану (обидві платформи, формулювання техліда): «To scan a room, allow camera access in Settings.»; для дизайну без змін. Додати в `docs/design`.
- [x] 4.3 UI сканування у Flutter поверх AR-перегляду з плагіна. Android: приціл і кути, скасування кута, повідомлення про відхилений кут (стіни перетинаються або стіна коротша за 0,10 м), поле висоти (1,50–6,00 м з точністю 1 см; 59–236 in з округленням до дюйма), Finish лише із замкненим контуром і валідною висотою, отвори (лише після замикання, видалення, без перекриття), підказки, Cancel і «назад» з підтвердженням за наявності кутів, переривання, Restart. iOS: автоматичне сканування, Get Scan після першої стіни, Cancel без підтвердження. Перевірка: widget-тести `roomScan_guidedCornerCapture_*`, `roomScan_wallHeightInGuidedCapture_*`, `roomScan_openingsInGuidedCapture_*`, `roomScan_scanningGuidanceHints_*`, `roomScan_cancelScanning_*`, `roomScan_scanInterruption_*`, `roomScan_restartScan_*`, `roomScan_automaticRoomCaptureOnIPhoneWithLidar_*` Стан (KAN-116): iOS і Android готові, перевірено на фейках; на телефоні — у 6.1.
- [ ] 4.4 Екран не гасне за тайм-аутом від старту сесії сканування до «Scan preview» чи виходу, далі — системна поведінка, на iOS і Android (KAN-40). Утримання екрана знімається при виході і переході в «Scan preview». Якщо для цього береться пакет (напр. `wakelock_plus`), треба перевірити дозволи, які він додає до злитого маніфесту Android. Перевірка: тест `roomScan_startANewScan_screenStaysOnWhileScanning`; у злитому маніфесті немає зайвих дозволів Стан (KAN-116): екран утримує плагін на обох платформах (пакета в застосунку немає); тесту `screenStaysOnWhileScanning` у Dart немає, перевірка на телефонах — у 6.1.

## 5. ar-dev

- [x] 5.1 Android (`android/core/ar`): кероване сканування — підлога, кути, замикання контуру (≥3 кути), відхилення кута чи замикання з причиною, якщо стіни перетинаються або стіна коротша за 0,10 м, скасування кута, висота стін (типово 2,5 м / 8 ft; 1,50–6,00 м з точністю 1 см або 59–236 in з округленням до дюйма; не нижче верху отворів), Finish лише із замкненим контуром і валідною висотою, отвори лише після замикання, у межах стіни, без перекриття, з видаленням; критерій і поріг остаточної втрати трекінгу для «Scan interruption» (фіксується в `docs/` модуля або ADR-006); результат — модель кімнати за 1.1. Перевірка: unit-тести `roomScan_guidedCornerCapture_*`, `roomScan_wallHeightInGuidedCapture_*`, `roomScan_openingsInGuidedCapture_*` на синтетичних точках
- [ ] 5.2 Android (`android/feature/room-scan`): поради, стани запуску, підказки, Cancel і «назад» з підтвердженням за наявності кутів, переривання без відновлення кутів, повідомлення про відхилений кут, обробка, помилка обробки з Restart і Close, перегляд з підтвердженням на Close і «назад», Restart, діалог назви. Перевірка: Compose UI-тести `roomScan_preScanTips_*`, `roomScan_scanSessionStartStates_*`, `roomScan_scanResultPreview_*`, `roomScan_cancelScanning_*`, `roomScan_scanInterruption_*`, `roomScan_scanningGuidanceHints_*`, `roomScan_restartScan_*`, `roomScan_scanName_*`
- [x] 5.3 Плагін AR-мосту, iOS: автоматичне сканування з LiDAR, Get Scan після першої стіни, Cancel без підтвердження, обробка й помилка (зокрема без стін), переривання, перетворення в модель кімнати (осі, категорія «інше»). Перевірка: тести плагіна `roomScan_automaticRoomCaptureOnIPhoneWithLidar_*`, `roomScan_savedScanContent_iosScanWithFurniture`. Стан (KAN-114): готово разом із Dart API скану й фейком для екранів; правила, числа й перелік перевірок на iPhone — `flutter_app/packages/ar_bridge/README.md`, «Room scan» і «Physical device only»; на iPhone з LiDAR ще не перевірено (6.1)
- [x] 5.4 Плагін AR-мосту, Android: те саме кероване сканування з `android/core/ar` для Flutter. Перевірка: тест плагіна, що для тих самих точок модель збігається з нативною

## 6. qa

- [ ] 6.1 Паритетні кейси в `docs/qa/parity/room-scan.md` на фізичних пристроях (розділ 11.1): iPhone з LiDAR, Android з Depth API і без; 3–5 реальних кімнат, порівняння з рулеткою й допуском з ADR-006. Перевірка: звіт прогону
- [ ] 6.2 Офлайн, брак місця, зайнята камера, переривання, підтвердження виходу — на пристроях (adb-mcp) або тестами з підробленими станами. Перевірка: кожен сценарій має тест із назвою вимоги
- [ ] 6.3 Рядки `room-scan` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога дельти має рядок

## 7. docs-writer

- [ ] 7.1 Запис у `CHANGELOG.md` під час archive. Перевірка: запис посилається на KAN-29

## Залежності й блокери

- `architect` 1.1 (схема моделі кімнати) блокує 3.1, 4.2, 5.1, 5.3.
- KAN-39 (значення аналітики) блокує надсилання подій сканування й діалогу підтвердження в 3.x–5.x.
- ADR-006 визначає лише допуск точності (6.1, сценарій «Measured accuracy») і варіант B — окремою зміною. До прийняття ADR-006 «Measured accuracy» не блокує archive; решта 5.1–5.2 не заблокована.
- `onboarding` (екран попередження, ще не змерджено) блокує тест `roomScan_startANewScan_scanStartsOnAndroidWithoutDepthApi` у 3.2 і 4.2.
- Залежить від `device-support`, `permissions`, `localization`, `analytics`, `connectivity`; ціль навігації після збереження — `floor-plan` (хвиля 3), список і мініатюри — `gallery`.
