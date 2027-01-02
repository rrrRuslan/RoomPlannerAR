# Tasks

`openapi.yaml` не змінюється, бекенд не зачеплено: скани лише на пристрої. Назви тестів — `floorPlan_<requirementLowerCamel>_<scenario>`, де вимога — повна назва, напр. `floorPlan_floorPlanMetrics_lShapedRoom`. Тексти, одиниці й формати — за `localization`, подія показу екрана — за `analytics` («Screen view events»).

## 1. architect

- [x] 1.1 Перевірити, що схема моделі кімнати (`room-scan`, задача 1.1) однозначно дає контур стін (Android — кути за порядком), стіну кожного отвору і необовʼязковий контур підлоги з автоматичного сканування для iOS, а осі не дзеркальні; задати в схемі верхні межі: розмір файлу скану, кількість стін, отворів і обʼєктів, діапазон координат і розмірів у метрах (вимога «Floor plan loading and error states»); за потреби — доповнити в тому самому PR. Перевірка: ревʼю техліда. Виконано (KAN-122): схема v1 дає все це без змін; правила обчислення — `contracts/room-model/README.md`, «Метрики плану»
- [x] 1.2 Спільні приклади моделей для тестів метрик обох клієнтів: L-подібна кімната з дверима й вікном, прямокутна з прорізом, iOS зі стінами різної висоти, iOS з двома стінами з контуром підлоги і без нього, iOS з розривом між стінами 0.8 см і 3 см, iOS з отворами, що перекриваються, iOS з обʼєктами (зокрема «інше»), модель без стін, модель понад ліміти 1.1. Перевірка: приклади проходять валідацію схеми. Виконано (KAN-122): моделі — `contracts/examples/room-model/` (хибні — в `invalid/`), очікувані значення — `contracts/examples/floor-plan/metrics.json`; до них додано двері без висоти

## 2. ui-designer

- [ ] 2.1 Макети: екран плану із заголовком-назвою скану (зокрема довга назва) з планом і панеллю «Details» (згорнута, розгорнута), позначки стін, дверей, вікон, прорізів і обʼєктів, підписи довжин, метрики з `—`, списки поверхонь (Walls, Doors, Windows, Openings) і обʼєктів, примітка про нерозпізнані меблі на Android, завантаження, повідомлення про помилку відкриття, найбільший шрифт; перевірити межі масштабу 1×–8× і зсуву з рішення координатора — інші числа пропонувати з оновленням дельти. Перевірка: фрейм на кожен стан, посилання в `docs/design/`

## 3. android-dev

- [ ] 3.1 Обчислення метрик з моделі кімнати: замкненість контуру стін з допуском 1 см, площа многокутника контуру стін (для iOS-скану з незамкненим контуром — контуру підлоги, без нього — `—`), площа стін без отворів у межах своєї стіни з обмеженням нулем для кожної стіни, обʼєм за середньою висотою, зваженою за довжиною стін, периметр; лише неокруглені значення в метрах. Перевірка: unit-тести `floorPlan_floorPlanMetrics_*`, `floorPlan_closedWallOutline_*`, `floorPlan_metricsUnitsAndRounding_*` на прикладах 1.2
- [ ] 3.2 Екран плану: відкриття з галереї й після збереження, «назад» на вкладку Scans, завантаження й помилка (екран закривається, вкладка Scans з повідомленням; модель понад ліміти 1.1 відкидається до обчислень), подія `screen_view` з `screen_name` = `floor_plan`, малювання плану з вписуванням по центру, підписи довжин (без підписів прорізів), зум 1×–8×, зсув у габаритах плану і поворот, панель «Details», списки, примітка про нерозпізнані меблі, лише перегляд; стан вигляду переживає фон, після завершення процесу — звичайний запуск. `scan_open_failed` і логи помилки відкриття містять лише `error_code` (`file_corrupted`), без назви скану, шляху, вмісту файлу й тексту винятку (`analytics` «No personal data in analytics and crash reports»). Перевірка: Compose UI-тести й скріншот-тести `floorPlan_floorPlanScreen_*` (зокрема `floorPlan_floorPlanScreen_screenViewEvent`), тест, що `scan_open_failed` не містить назви скану, `floorPlan_floorPlanLoadingAndErrorStates_*`, `floorPlan_floorPlanDrawing_*`, `floorPlan_wallLengthLabels_*`, `floorPlan_planZoomPanAndRotation_*`, `floorPlan_surfacesList_*`, `floorPlan_objectsList_*`, `floorPlan_detailsPanel_*`, `floorPlan_floorPlanIsViewOnly_*`, `floorPlan_floorPlanStateAcrossBackgrounding_*`, `floorPlan_floorPlanAccessibility_*`

- [ ] 3.3 Оновлення KAN-42: на екрані плану місце для дії «Create Design» і розділу «Designs» у панелі, шар слідів меблів вибраного дизайну поверх плану, вибраний дизайн у збереженому стані екрана й в описі плану для скрінрідера; поведінку реалізує `scan-design-link`, задача 3.1. Перевірка: Compose UI-тести `floorPlan_floorPlanDrawing_furnitureOfTheSelectedDesign`, `floorPlan_detailsPanel_designsSectionAndCreateDesign`, `floorPlan_floorPlanIsViewOnly_selectingADesignDoesNotModifyData`, `floorPlan_floorPlanStateAcrossBackgrounding_selectedDesignKeptAfterBackground`, `floorPlan_floorPlanAccessibility_planDescriptionWithASelectedDesign`

## 4. flutter-dev

- [ ] 4.1 Обчислення метрик у Dart, як 3.1 (той самий допуск 1 см), на тих самих прикладах 1.2. Перевірка: unit-тести `floorPlan_floorPlanMetrics_*`, `floorPlan_closedWallOutline_*`, `floorPlan_metricsUnitsAndRounding_*` дають ті самі значення, що й нативний Android
- [ ] 4.2 Увесь UI екрана плану для iOS і Android, як 3.2: план, підписи, жести з межами, панель «Details», метрики, списки (на iOS — з обʼєктами, на Android — з приміткою про нерозпізнані меблі), заголовок-назва скану, стани й ліміти моделі, навігація, збереження вигляду при переході у фон, доступність, подія `screen_view` (`floor_plan`), `scan_open_failed` лише з `error_code`, як 3.2. Перевірка: widget- і golden-тести з тими самими назвами, що в 3.2 (зокрема `floorPlan_floorPlanScreen_screenViewEvent`), для iOS- і Android-скану

- [ ] 4.3 Оновлення KAN-42 для iOS і Android, як 3.3; поведінку реалізує `scan-design-link`, задача 4.1. Перевірка: widget-тести з назвами 3.3

## 5. ar-dev

- [ ] 5.1 Плагін AR-мосту, iOS: перетворений скан переносить контур підлоги з автоматичного сканування (iOS 17), стіну кожного отвору, обʼєкти з категорією «інше» для невідомих і не дзеркальні осі (доповнення до `room-scan`, задача 5.3). Перевірка: тести плагіна `floorPlan_floorPlanDrawing_notMirrored` і `floorPlan_floorPlanMetrics_iosWallsNotClosedFloorOutlinePresent` на записаних сканах
- [ ] 5.2 Android (`android/core/ar`): довжини стін моделі збігаються з показаними під час керованого сканування, стіни йдуть за порядком кутів. Перевірка: unit-тести `floorPlan_wallLengthLabels_androidLengthsMatchCapture`, `floorPlan_surfacesList_androidWallOrder`

## 6. qa

- [ ] 6.1 Паритетні кейси в `docs/qa/parity/floor-plan.md`: прямокутна кімната з однаковою висотою стін — метрики збігаються з референсом; L-подібна і кімната з отворами — очікувані значення з вимог, а не з референсу; метрична й імперська системи; офлайн; пошкоджений скан. Перевірка: звіт прогону на iPhone з LiDAR і Android
- [ ] 6.2 Рядки `floor-plan` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога дельти має рядок

## 7. docs-writer

- [ ] 7.1 Запис у `CHANGELOG.md` під час archive. Перевірка: запис посилається на KAN-31

## Залежності й блокери

- Схема моделі кімнати (`room-scan`, задача 1.1) і 1.1–1.2 блокують 3.1, 4.1, 5.1.
- Текст примітки про нерозпізнані меблі на Android додається в ресурси за `localization` у межах 3.2 і 4.2.
- Відкриття плану залежить від `gallery` (KAN-28) і `room-scan` (KAN-29); формати й одиниці — від `localization`; подія показу екрана — від `analytics`.
- Дії PDF і «Поділитися» на цьому екрані додає `export` (хвиля 4); дизайни на плані — `scan-design-link` (хвиля 5): 3.3 і 4.3 робляться разом із задачами 3.1 і 4.1 `add-scan-design-link`.
