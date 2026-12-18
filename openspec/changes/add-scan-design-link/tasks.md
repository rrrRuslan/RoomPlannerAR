# Tasks

Нових операцій API немає. Назви тестів — `scanDesignLink_<requirementLowerCamel>_<scenario>`, напр. `scanDesignLink_createDesignActionOnThePlan_createDesignOffline`. Тексти — з ресурсів (`localization`), події — з каталогу `analytics`.

## 1. architect

- [ ] 1.1 Доповнити формат збереженого дизайну (`design-persistence` 1.1): посилання на скан — непрозорий ідентифікатор (напр. UUID), не шлях: шукається лише серед сканів у приватному сховищі, значення з роздільниками шляху відкидаються; положення й поворот моделей у координатах моделі кімнати, розміри сліду. Правила читання: межі розміру файлу й значень — за `design-persistence` 1.1; координати скінченні й у діапазоні схеми моделі кімнати, розміри сліду додатні; поза межами — дизайн пошкоджений (`design_open_failed`, `file_corrupted`); посилання на відсутній скан — дизайн без скану, на наявний, але нечитабельний — привʼязка лишається. Якщо формат у `contracts/` — окремий PR. Перевірка: схема з прикладом дизайну на скані
- [ ] 1.2 Правки змерджених змін за розділом «Наслідки для змерджених змін» — KAN-42 (координатор). Перевірка: KAN-42 змерджено

## 2. ui-designer

- [ ] 2.1 Макети: «Create Design» на плані, розділ «Designs» (вміст, порожній стан, вибрана картка, «Open»), сліди моделей на плані, стан «Align with plan» (мініплан з підсвіченим і позначеними кутами, приціл, розбіжність, скасування позначки), повідомлення про неточне вирівнювання, «Re-align», попередження в діалозі видалення скану, повідомлення «план недоступний»; найбільший шрифт. Перевірка: фрейм на кожен стан, посилання в `docs/design/`

## 3. android-dev

- [ ] 3.1 Compose: «Create Design» і розділ «Designs» на плані, вибір дизайну й сліди моделей, порожній стан, «Open», повернення на план після збереження чи виходу; вибраний дизайн переживає фон і зміну конфігурації (`rememberSaveable`). Перевірка: Compose UI- і Roborazzi-тести `scanDesignLink_createDesignActionOnThePlan_*`, `scanDesignLink_designsListOnThePlan_*`, `scanDesignLink_linkedDesignFurnitureOnThePlan_*`, `scanDesignLink_returnToThePlanFromTheEditor_*`
- [ ] 3.2 Compose: стан «Align with plan», розбіжність в одиницях регіону, «Mark Again» / «Continue Anyway», «Re-align» без ознаки незбережених змін, доступність. Перевірка: тести `scanDesignLink_planAlignmentWhenCreatingADesign_*`, `scanDesignLink_alignmentMismatch_*`, `scanDesignLink_reAlignWithThePlan_*`, `scanDesignLink_scanDesignLinkAccessibility_*`
- [ ] 3.3 Сховище: привʼязка в дизайні, копія з привʼязкою, відвʼязування дизайнів разом з видаленням скану (атомарно щодо скану), попередження з кількістю дизайнів, дизайн з відсутнім чи пошкодженим сканом. Перевірка: unit- і інструментальні тести `scanDesignLink_linkedDesignContent_*`, `scanDesignLink_deletingAScanWithLinkedDesigns_*`, `scanDesignLink_unlinkingDesignsOnScanDeletion_*`, `scanDesignLink_designWhoseScanIsUnavailable_*`

## 4. flutter-dev

- [ ] 4.1 UI у Flutter (iOS і Android): «Create Design», розділ «Designs», сліди моделей, повернення на план, стан «Align with plan» поверх AR-перегляду з плагіна, розбіжність, «Re-align», попередження в діалозі видалення, доступність (VoiceOver, TalkBack); вибраний дизайн і позначки не скидаються autoDispose у фоні. Перевірка: widget- і golden-тести з назвами 3.1–3.2
- [ ] 4.2 Сховище з правилами 3.3 (iOS і Android). Перевірка: unit-тести з назвами 3.3

## 5. ar-dev

- [ ] 5.1 `android/core/ar`: позначення кутів на площині підлоги, обчислення перетворення між AR-сесією і планом за 2–3 кутами без дзеркалення, розбіжність, розстановка моделей за координатами плану, перерахунок при «Re-align», скидання позначок після втрати трекінгу; допуск — з ADR-006. Перевірка: unit-тести `scanDesignLink_markingPlanCorners_*`, `scanDesignLink_alignmentMismatch_*`, `scanDesignLink_restoreALinkedDesign_restoreByCorners`, `scanDesignLink_planAlignmentAcrossInterruptions_*`
- [ ] 5.2 Плагін AR-мосту: Android — через `android/core/ar`; iOS — те саме вирівнювання за кутами на ARKit, автоматичне відновлення — лише якщо його передбачить ADR-006; події для Dart (кут позначено, розбіжність, вирівнювання прийнято, моделі розставлено). Нефатальні звіти й логи — без координат, назв і шляхів. Перевірка: тести плагіна з назвами 5.1, `scanDesignLink_restoreALinkedDesign_iosAutomaticRestore`

## 6. qa

- [ ] 6.1 Паритетні кейси в `docs/qa/parity/scan-design-link.md` на фізичних пристроях (iPhone з LiDAR, Android з Depth API і без): створення з плану, вирівнювання за 2 і 3 кутами, кут за меблями, неточне вирівнювання, «Re-align», відновлення в тій самій і в іншій кімнаті, видалення скану з дизайнами, офлайн, фон і завершення процесу; похибка положення моделей відносно рулетки. Референсу немає — очікуваний результат з дельти. Перевірка: звіт прогону
- [ ] 6.2 Рядки `scan-design-link` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога дельти має рядок

## 7. docs-writer

- [ ] 7.1 Запис у `CHANGELOG.md` під час archive. Перевірка: запис посилається на KAN-36

## Залежності й блокери

- ADR-006 блокує допуск розбіжності в 5.1 і автоматичне відновлення на iOS у 5.2; до нього UI перевіряється з підробленими подіями AR.
- 1.1 блокує 3.3 і 4.2; KAN-42 (1.2) блокує 3.1–4.1. Реалізацію не мерджити до merge KAN-42.
- Передумови: `floor-plan` («Floor plan screen», «Details panel»), `ar-session-setup` («Restore session start»), `ar-placement` («Editor action panel», «Leave the editor»), `design-persistence` («Saved design content», «Save design on device»), `gallery` («Delete confirmation», «Open a saved design»).