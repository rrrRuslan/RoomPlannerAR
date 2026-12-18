# Proposal: add-scan-design-link

Тікет: KAN-36 (фаза 1, хвиля 5). Гілка реалізації: `feat/KAN-36-add-scan-design-link`. Залежить від `add-floor-plan` (KAN-31), `add-design-persistence` (KAN-35), `add-ar-session-setup` (KAN-30), `add-gallery` (KAN-28) і ADR-006 (ще не прийнято).

## Why

У референсі дизайни й скани — окремі сутності: меблі не можна побачити на плані кімнати, а дизайн відновлюється лише картою оточення ARKit, якої на Android немає. Перший реліз (docs/PROJECT.md, розділи 2 і 11.1) звʼязує їх: меблі розміщуються в координатах плану відсканованої кімнати, видні на 2D-плані й відновлюються в AR на Android за 2–3 кутами кімнати.

## What Changes

- Нова можливість `scan-design-link`: дія «Create Design» на екрані плану; стан «Align with plan» (позначення кутів, розбіжність, допуск, «Mark Again» / «Continue Anyway»); «Re-align» у редакторі; положення моделей у координатах плану; відновлення дизайну на скані; розділ «Designs» на плані й показ меблів вибраного дизайну; повернення на план із редактора; видалення скану з привʼязаними дизайнами; дизайн, чий скан недоступний; переривання; доступність.
- Вирівнювання за кутами при створенні й відновленні на Android і iOS; автоматичне відновлення на iOS — лише за ADR-006, нейтрально.
- Наскрізні правила не дублюються: стани AR-сесії, фон, збій, підказки трекінгу — `ar-session-setup`; панель і вихід з редактора — `ar-placement`; збереження, назва, мініатюра, відсутні моделі — `design-persistence`; картки, відкриття, видалення — `gallery`; план і метрики — `floor-plan`; камера — `permissions`; офлайн — `connectivity`; одиниці й тексти — `localization`; події — `analytics`.

## Capabilities

### New Capabilities
- `scan-design-link`: дизайн на плані скану, вирівнювання AR-сесії з планом за кутами, меблі на 2D-плані, відновлення й доля дизайнів після видалення скану.

### Modified Capabilities
- Немає (потрібні правки — у розділі «Наслідки для змерджених змін»).

## Рішення техліда

- 2026-12-07 (docs/PROJECT.md, розділ 11.1): меблі дизайну на скані — з позицією й поворотом у координатах моделі кімнати, показуються на 2D-плані; відновлення на Android — 2–3 кути, перетворення між AR-сесією і планом рахує клієнт; Cloud Anchors не використовуємо; автоматичний режим на iOS — ADR-006; дизайн без скану підтримується.
- 2026-12-12 (KAN-17, ADR-009): лише телефони, портрет, інтерфейс англійською; скани й дизайни — лише на пристрої; iPhone без LiDAR сканів не має, тож і дизайнів на скані.
- 2026-12-15 (хвиля 3): план лише для перегляду; Retry після збою відкидає незбережені моделі; Cancel до готовності — без підтвердження.
- 2026-12-17 (хвиля 4): `design_saved.linked_to_scan`; «Save» перезаписує, «Save as Copy» — копія; відновлення — «Restore session start» (`stage` = `restore_position`).
- 2026-12-18 (KAN-18, питання 1): дизайн на скані створюється з екрана плану дією «Create Design», дія в галереї лишається для дизайну без скану; до скану можна привʼязати кілька дизайнів, на плані — їх список; при видаленні скану дизайни лишаються без привʼязки, діалог видалення про це попереджає.

### Рішення техліда (2026-12-18, відкриті питання цієї зміни)

1. Мінімум 2 кути, третій необовʼязковий; понад допуск — попередження з «Mark Again» і «Continue Anyway» — «Marking plan corners», «Alignment mismatch».
2. З редактора, відкритого з плану, — на план цього скану з вибраним дизайном; з галереї — на головний екран — «Return to the plan from the editor».
3. У розділі «Designs» натискання на картку показує меблі на плані, «Open» відкриває дизайн в AR; спершу вибору немає — «Designs list on the plan», «Linked design furniture on the plan».
4. На iOS при створенні й відновленні теж позначаються кути; ADR-006 вирішує лише автоматичне відновлення на iOS — «Plan alignment when creating a design», «Restore a linked design».
5. Меблів у PDF немає, `export` не змінюється.
6. Дизайн на скані зберігає й власні дані відновлення без плану, щоб після видалення скану відновлюватися як дизайн без скану — «Linked design content», «Design whose scan is unavailable».

Аналітика (KAN-42): `ar_session_cancelled.stage` = `plan_alignment`, нова подія `plan_alignment_completed` (`mode`: `new`/`restore`/`realign`, `corner_count`, `within_tolerance`), `dialog_type` = `alignment_mismatch`.

## Свідомі відмінності від референсу

Шляхи відносно `reference/ios-app/Room planner/` (тег `AppStore-2.0(9)`). Знайдено аналітиком у коді, на пристрої не перевірено.

1. **Звʼязку скану й дизайну немає.** Збережений дизайн містить лише назву, превʼю, дату, карту оточення й налаштування моделей (`Entities/SessionsEntities/SessionEntity.swift`), без посилання на скан; екран плану має лише «назад» і PDF (`ViewControllers/FloorPlanViewController/FloorPlanViewController.swift`). Новий продукт додає «Create Design», список дизайнів і меблі на плані (ADR-007, новий продукт).
2. **Відновлення лише за картою оточення ARKit.** Без неї дизайн не відновлюється, а на Android її аналога немає. Новий продукт на Android відновлює дизайн на скані за кутами плану.
3. **Видалення скану не впливає на дизайни** — у референсі вони не повʼязані. Новий продукт відвʼязує дизайни й попереджає про це в діалозі.

## Наслідки для змерджених змін

Вносить координатор у KAN-42:

- `ar-session-setup`: «New design opens the AR session» — запуск з `source` = `scan` з плану; «Start position step», «Surroundings scan progress» — для дизайну на скані замінюються станом «Align with plan»; «Restore session start» — «Restore position» дизайну на скані є вирівнюванням за кутами (автоматичне на iOS — ADR-006); «Exit before the session is ready», «AR session failure» (Close) — вихід на план, якщо сесію відкрито з плану; Retry після збою дизайну на скані повертає в «Align with plan».
- `ar-placement`: «Editor action panel» — дія «Re-align» для дизайну на скані; «Leave the editor» — вихід на план, якщо редактор відкрито з плану; повторне вирівнювання — не незбережена зміна.
- `design-persistence`: «Save design on device» — після збереження дизайну, відкритого з плану, — план, а не вкладка Designs; «Saved design content» — посилання на скан і положення в координатах плану («Linked design content»).
- `floor-plan`: «Details panel» — розділ «Designs»; «Floor plan drawing» — сліди моделей вибраного дизайну; «Floor plan is view-only» — натискання на картку дизайну вибирає її, «Open» відкриває дизайн; «Floor plan state across backgrounding» — вибраний дизайн; «Floor plan accessibility» — опис вибраного дизайну.
- `gallery`: «Delete confirmation» — попередження про дизайни на скані; «Deleted items are removed completely» — видалення скану відвʼязує, а не видаляє дизайни.
- `analytics`: «AR session and design events» — `stage` = `plan_alignment`, `plan_alignment_completed`; «Dialog events» — `dialog_type` = `alignment_mismatch`.

## Відкриті питання

Немає: питання 1–5 і дані відновлення без плану закрито рішеннями техліда 2026-12-18.

## Межі й залежності

- ADR-006 визначає: допуск розбіжності, автоматичне відновлення на iOS, відновлення дизайну без скану (зокрема після видалення скану) і потрібні для цього дані. До ADR-006 вимоги перевіряються на рівні станів, а вирівнювання — з підробленими подіями AR.
- Приватність: посилання на скан, положення моделей і позначки кутів лише в приватному сховищі застосунку (`design-persistence`, «Saved designs stay private on the device»); позначки кутів і перетворення не зберігаються після сесії; в аналітику, нефатальні звіти й логи не потрапляють назви, шляхи, координати чи розбіжність у метрах.
- Поза обсягом: редагування плану, меблі в PDF (рішення 5), кілька кімнат на скані, перенесення дизайну на інший скан, привʼязка наявного дизайну до скану, синхронізація, Cloud Anchors.

## Impact

- Компоненти: `android` (дія «Create Design», розділ «Designs», сліди моделей на плані, стан вирівнювання, «Re-align», діалог видалення, навігація), `flutter` (те саме для iOS і Android), `ar` (`android/core/ar` і плагін AR-мосту: позначення кутів на підлозі, обчислення перетворення й розбіжності, розстановка моделей за координатами плану). Бекенд не змінюється: скани й дизайни лише на пристрої.
- API-контракт (`contracts/openapi.yaml`) не змінюється. `architect` фіксує посилання на скан і координати плану у форматі збереженого дизайну (задача 1.1, `design-persistence` 1.1).
- `analytics`: наявні `design_create_started` (`source` = `scan`), `design_saved` і `design_opened` (`linked_to_scan`), `ar_session_ready`, `ar_session_cancelled` (`restore_position`), `design_open_failed`, `dialog_shown` / `dialog_action` (`delete_item`, `delete_all`); нові — `plan_alignment_completed`, `stage` = `plan_alignment`, `dialog_type` = `alignment_mismatch` (KAN-42).
