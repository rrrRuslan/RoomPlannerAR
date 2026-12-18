# Proposal: add-ar-spike

Тікет: KAN-44 (фаза 2, потік AR, епік KAN-43). Гілка зміни: `docs/KAN-44-add-ar-spike`. Підзадачі: KAN-45, KAN-46, KAN-47 (`ar-dev`), KAN-48 (`architect`, ADR-006). Ворота G3 вимагають прийнятого ADR-006.

## Why

Сім змін фази 1 залишили нейтральними рішення, які залежать від ADR-006 «Стратегія сканування кімнати і відновлення дизайну на Android» (docs/PROJECT.md, розділ 11.1, «Ролі й етапи»). Прийняти ADR-006 без вимірювань на реальних пристроях і в реальних кімнатах не можна: точність ARCore без LiDAR, поведінка Depth API на однотонних стінах і надійність ARWorldMap невідомі. Spike збирає дані для пʼяти рішень:

1. Чи пропонується автоматичне сканування з глибини (варіант B) на Android з Depth API у першому релізі (`device-support`, «Scan method by device capability», відкрите питання 1; `room-scan`).
2. Чи робимо автоматичне відновлення на iOS через ARWorldMap і як воно поєднується з вирівнюванням за кутами (`scan-design-link`, «Restore a linked design»; `ar-session-setup`, «Plan alignment session states»).
3. Допуск розбіжності вирівнювання за кутами (`scan-design-link`, «Alignment mismatch») і допуск точності сканування (`room-scan`, «Measured accuracy»).
4. Як відновлювати в AR дизайн без скану на Android, зокрема після видалення скану (`design-persistence`, «Restore a saved design in AR»; `scan-design-link`, «Design whose scan is unavailable»).
5. Які дані відновлення й чи опорний знімок зберігаються з дизайном, і критерій готовності до збереження (`design-persistence`, «Save design action», «Saved design content»; `ar-session-setup`, «Start view snapshot stays private»).

## What Changes

- `design.md` цієї зміни: що прототипуємо, метрики й пропоновані пороги рішення для кожного з пʼяти питань, протокол вимірювань у 3–5 реальних кімнатах, пристрої, шаблони таблиць результатів, ризики й межі spike.
- Три прототипи (KAN-45, KAN-46, KAN-47) у гілках `spike/KAN-<n>-add-ar-spike`. Код прототипів не потрапляє в `main` і не стає основою продакшн-коду фази 3.
- Результати вимірювань і рекомендації — у `results.md` цієї зміни і в ADR-006 (KAN-48, апрув техліда).
- Поведінка продукту не змінюється: дельт специфікацій немає (`skip_specs: true`). Вимоги, які ADR-006 додасть чи уточнить (варіант B, автоматичне відновлення на iOS, допуски), оформлюються окремими змінами після ADR-006.

## Capabilities

### New Capabilities
- Немає.

### Modified Capabilities
- Немає. Spike не додає й не змінює вимог; `skip_specs: true` у `.openspec.yaml`.

## Рішення техліда

- 2026-12-07 (розділ 11.1): варіант A — базовий на всіх пристроях з ARCore; B — лише з Depth API, за результатами прототипу; C (комерційний SDK) — запасний варіант. Відновлення на Android — привʼязка до плану за 2–3 кутами; Cloud Anchors не використовуємо. Дизайн без скану підтримується.
- 2026-12-12 (ADR-009, KAN-17): iOS 17+, Android 10+ (`minSdk 29`), лише телефони, портрет; iPhone без LiDAR — лише дизайни, без сканів.
- 2026-12-18 (KAN-36, рішення 6): дизайн на скані зберігає й власні дані відновлення без плану.
- 2026-12-18 (фаза 2): для тестів доступні всі чотири класи пристроїв — Android з Depth API, Android з ARCore без Depth API, iPhone з LiDAR, iPhone без LiDAR.

## Поза обсягом

- Текст ADR-006 (KAN-48 — окремий PR у `docs/adr/`), схема `RoomModel` у `contracts/` (окремий тікет фази 2), зміни `contracts/openapi.yaml`.
- Продакшн-реалізація сканування, вирівнювання й відновлення (фаза 3, зміни `add-room-scan`, `add-scan-design-link`, `add-design-persistence`).
- Варіант C, розпізнавання меблів, Cloud Anchors, перенесення сканів і дизайнів між пристроями, iPad, Flutter UI.

## Impact

- Компоненти: `ar` (прототипи в `android/core/ar`, `android/feature/room-scan`, `flutter_app/packages/ar_bridge/ios` — лише в гілках spike). `backend`, `android` і `flutter` (застосунки) не змінюються.
- API-контракт не змінюється.
- Після ADR-006 оновлюються: `room-scan` («Measured accuracy»), `scan-design-link` (допуск, автоматичне відновлення на iOS), `design-persistence` (критерій готовності, дані відновлення), `device-support` (варіант B, задача 1.7), `ar-session-setup` (опорний знімок), docs/PROJECT.md розділ 11.1.
