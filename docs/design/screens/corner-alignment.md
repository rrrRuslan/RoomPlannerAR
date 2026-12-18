# Вирівнювання за кутами (Align with plan)

## Мета й вимоги OpenSpec
- `scan-design-link`: «Plan alignment when creating a design», «Marking plan corners», «Alignment mismatch», «Re-align with the plan», «Restore a linked design», «Plan alignment across interruptions», «Scan-design link accessibility».
- `ar-session-setup`: «Plan alignment session states», «Tracking guidance hints», «Exit before the session is ready», «Ready for placement state».
- ADR-006 (допуск і режим iOS) лишаємо нейтральним: допуск і автоматичне відновлення не фіксуються в дизайні.

## Структура екрана (AR-камера на весь екран)
- Верх: підказка-плашка `glass` («Mark corner 2 of 4», `labelLarge`, `onImage`), поряд лічильник позначок.
- Центр: приціл (коло 48 з перехрестям, `primary`; сірий, поки підлогу не розпізнано).
- Мініплан зверху зліва або внизу праворуч (160×160, `glass`, радіус `lg`): контур стін плану; наступний кут підсвічений `primary`, позначені кути заповнені `primary` з номером, решта кутів торкаються для вибору (зона 48). Дія «Undo» (іконка + підпис).
- Низ: панель як у сканері (Tool Bar): Cancel ліворуч, «Mark corner» (Primary, по центру), «Confirm alignment» (стає доступною після двох кутів). Розбіжність показується числом `0.03 m` (одиниці за локаллю: «2 in») у плашці.
- Тривале попередження про неточне вирівнювання: Dialog з «Mark Again» (Secondary) і «Continue Anyway» (Primary), `dialog_type = alignment_mismatch`.

## Стани
- Starting, Align (підлогу не розпізнано: підказка «Move the phone slowly to scan the floor», дія «Mark corner» неактивна), Marking (1, 2, 3 кути), Mismatch within tolerance (підтвердження доступне), Mismatch above tolerance (діалог), Ready for placement.
- Single wall (iOS): тільки два кути, третій не пропонується.
- Cancel без підтвердження; на Android також системне «Back». Re-align: ті самі екрани, Cancel лишає попереднє вирівнювання.
- Interruptions: після фону позначки лишаються, якщо трекінг відновився; інакше скидаються до першого кута (показати Snackbar «Alignment was reset»).
- Offline: без змін; банер зʼєднання за потреби (не закриває Cancel і основні дії).
- Largest font: плашки переносять текст, дії досяжні; мініплан не зменшується нижче 120.
- Доступність: скрінрідер «Corner 2 of 4, 1 marked», розбіжність з повною назвою одиниць («0.03 meters»); кути мініплану мають назви.

## Тексти (англійська)
Дії зі специфікацій: «Cancel», «Mark Again», «Continue Anyway», «Re-align», «Create Design». Підказки (пропозиції): «Align with plan», «Mark corner 1 of 4», «Point at the spot where the walls meet the floor», «Alignment is not accurate. Mark the corners again or continue anyway.».

## Компоненти й токени
Plate (`glass`), Dialog, Button Primary/Secondary, мініплан (новий компонент), приціл. Відступи `lg`/`sm`; радіуси `lg`; текст `labelLarge`/`bodyMedium`; `primary`, `error` для невідповідності.

## Аналог у Figma
Сканер: Scans `3883:22799` (Frame 13972, «Point camera at top edge of wall»), `3883:20750`; підказки трекінгу й Tool Bar у New session `489:13756`; 2D-план у Scan report `3684:18754`. Окремого екрана кутів немає.

## Відкриті питання
1. Положення мініплану (зверху зліва чи внизу) залежить від розташування кнопок керування: затвердити під час етапу AR-спайку (ADR-006).
2. Чи показувати розбіжність завжди чи лише після двох кутів (рекомендація: після кожного обчислення, як у специфікації).
3. Анімація приціла при розпізнаванні підлоги: потрібна?
