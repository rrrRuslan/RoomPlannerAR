# Tasks: add-gallery

Тікет: KAN-28. Гілка реалізації: `feat/KAN-28-add-gallery` (пропозиція — окремий PR з `docs/KAN-28-add-gallery`). API-контракт не змінюється, бекенд і AR-модуль не зачеплено, тому груп `architect`, `backend-dev` і `ar-dev` немає. Вимоги — `specs/gallery/spec.md`. Назви тестів: `<capabilityLowerCamel>_<requirementLowerCamel>_<scenario>`, напр. `gallery_selectionMode_searchIsUnavailableInSelectionMode`, `gallery_searchByName_noResults`. Тексти — за `localization`, події — за `analytics` («Gallery events», «Screen view events» з `screen_name` = `gallery`), нових подій не потрібно.

## Залежності й блокери

- Рішення техліда й координатора 2026-12-14 (proposal.md): група «Older» і включна межа 7 днів, «Delete All» під час пошуку лише для знайдених, скрізь «Designs», лічильник «N items», пошук недоступний у режимі вибору, пріоритет порожнього стану над «немає результатів», вміст лишається при збої оновлення — обовʼязкові для 1.1 і задач груп 2–3.
- `device-support` (профіль: чи є вкладка Scans), `permissions` (камера перед відкриттям дизайну), `connectivity`, `localization`, `analytics`, `app-launch` («Launch routing») — зміни хвилі 1.
- Локальне сховище дизайнів, превʼю й відновлення дизайну — `design-persistence` (хвиля 4); дані й превʼю скану — `room-scan`; план кімнати — `floor-plan`. До їх появи галерея тестується з підробленим сховищем, а відкриття — до заглушки екрана призначення.
- Привʼязані до видаленого скану дизайни лишаються без привʼязки, діалог попереджає про це (`scan-design-link`, «Deleting a scan with linked designs»; KAN-42, задачі 2.9 і 3.9).
- Посилання хвилі 1 на `session-gallery` замість `gallery` виправляє окремий PR KAN-39; його merge потрібен до archive цієї зміни.

## 1. ui-designer — опис екранів

- [x] 1.1 Опис у `docs/design/screens/` (рішення техліда 2026-12-18: замість макетів у Figma). Головний екран у станах: завантаження, вміст списком і сіткою з групами за датою, порожні Designs і Scans, немає результатів пошуку, помилка сховища з «Retry», режим вибору з «Delete All» / «Delete», діалог підтвердження видалення, повідомлення про помилку відкриття; варіанти з вкладками і без (iPhone без LiDAR), з найбільшим шрифтом. Перевірка: кожен стан вимог «Gallery content loading», «Empty tab state», «Search by name», «Selection mode», «Delete confirmation» описано, для станів із макетом є посилання на фрейм, опис затвердив техлід. Виконано: KAN-77 (PR #81), `docs/design/screens/gallery.md`; затвердив техлід 2026-12-23.

## 2. android-dev — нативний Android (`android/`)

- [ ] 2.1 Головний екран: заголовок, пошук, кнопка гайду, меню, лічильник, вкладки Designs і Scans за профілем `device-support`, вибір «Add new design» / «Add new scan» із захистом від подвійного запуску. Перевірка: Compose UI-тести вимог «Gallery main screen», «Designs and Scans tabs», «Create actions on the main screen». Стан (KAN-78): екран, пошук, гайд, меню, лічильник, вкладки й «Add new design» / «Add new scan» із захистом від подвійного запуску є, з Compose UI-тестами; дії ведуть на заглушку «Not available yet». Повну звірку зі сценаріями трьох вимог не проведено.
- [ ] 2.2 Читання елементів з локального сховища: завантаження, вміст, помилка з «Retry», оновлення при поверненні на екран; картка з превʼю чи заглушкою, назвою й датою. Перевірка: unit- і UI-тести вимог «Gallery content loading» і «Gallery item card» з підробленим сховищем (зокрема зіпсоване превʼю й нечитабельний список). Стан (KAN-78): модель, репозиторій (спостереження за видом, повторне читання), demo-сховище в debug; список і сітка обох вкладок, картка з превʼю чи заглушкою, завантаження, порожня вкладка, помилка з «Retry», Snackbar невдалого оновлення й оновлення при поверненні є, з unit- і UI-тестами.
- [x] 2.3 Групування за календарними днями в часовому поясі пристрою і сортування за повною датою й часом. Перевірка: unit-тести вимоги «Grouping by date» з фіксованим годинником і часовими поясами, зокрема межі 7/8 і 30/31 днів та дата в майбутньому. Перевірено (KAN-78): `groupByDate` у `core:data`, `DateGroupsTest`; на екрані групи зʼявляться разом з версткою (2.1–2.2)
- [ ] 2.4 Пошук, лічильник «M/N items matched your search», стан «немає результатів» для кожної вкладки; список і сітка. Перевірка: UI-тести вимог «Search by name», «Empty tab state», «List and grid views». Стан (KAN-78): `searchByName` з unit-тестами, поле пошуку, лічильник, «немає результатів», порожня вкладка (також після видалення), список і сітка є, з UI-тестами. Повну звірку зі сценаріями трьох вимог не проведено.
- [ ] 2.5 Відкриття дизайну (камера за `permissions`, далі відновлення) і скану (план кімнати), повідомлення про помилку відкриття, блокування повторних натискань. Перевірка: UI-тести вимог «Open a saved design» і «Open a saved scan» з пошкодженими файлами й відхиленим дозволом.
- [ ] 2.6 Режим вибору, діалог підтвердження з ролями кнопок, закриття системною «Назад», повне видалення з превʼю, часткова помилка. Перевірка: UI-тести вимог «Selection mode», «Delete confirmation» і «Gallery updates after deletion»; інструментальний тест вимоги «Deleted items are removed completely» перевіряє, що в каталозі застосунку не лишилося файлів елемента. Стан (KAN-78): є `GalleryRepository.delete` з переліком невдалих id; режим вибору, діалог з фіксованим переліком id, видалення, часткова помилка й UI-тести є; інструментальний тест «не лишилося файлів» — разом зі сховищами превʼю
- [ ] 2.7 Описи для TalkBack, тексти станів з ресурсів, найбільший шрифт. Перевірка: Compose UI-тести вимоги «Gallery accessibility» і перевірка доступності Accessibility Scanner через adb-mcp (звіт у PR). Стан (KAN-78): описи, тексти з ресурсів, найбільший шрифт, порядок обходу, зони дотику й фокус на лічильнику після видалення є, з Compose UI-тестами; перевірка TalkBack і Accessibility Scanner на емуляторі не виконана.
- [ ] 2.8 (KAN-41) Видалення скану (одного, вибраних, «Delete All») прибирає його тимчасовий PDF експорту. Перевірка: інструментальний тест `gallery_deletedItemsAreRemovedCompletely_exportPdfRemovedWithTheScan`.
- [ ] 2.9 (KAN-42) Видалення скану з привʼязаними дизайнами: попередження в діалозі, дизайни лишаються без привʼязки, з них прибрано посилання на скан і положення в координатах плану, власні дані відновлення лишаються. Перевірка: UI-тест `gallery_deleteConfirmation_scanWithLinkedDesigns` і інструментальний тест `gallery_deletedItemsAreRemovedCompletely_linkedDesignsKeptAfterScanDeletion`.

## 3. flutter-dev — Flutter iOS і Android (`flutter_app/`)

- [ ] 3.1 Головний екран і вкладки: на iPhone без LiDAR без вкладок і з прямим запуском нового дизайну, на Android і iPhone з LiDAR — вибір «Add new design» / «Add new scan». Перевірка: widget-тести вимог «Gallery main screen», «Designs and Scans tabs», «Create actions on the main screen» з підробленим профілем пристрою.
- [x] 3.2 Читання сховища, стани екрана, картки. Перевірка: unit- і widget-тести вимог «Gallery content loading» і «Gallery item card». Виконано в KAN-79 (Flutter): читання за вкладкою з перечитуванням при поверненні на екран і в застосунок, стани завантаження, порожньо, помилка, повідомлення про невдале оновлення, картка; unit- і widget-тести, golden. Справжнього сховища ще немає (`design-persistence`, `room-scan`): у debug-збірці підроблені дані, у release порожньо. Натискання картки входить у 3.5.
- [x] 3.3 Групування й сортування. Перевірка: unit-тести вимоги «Grouping by date», як у 2.3. Виконано в KAN-79: чисті функції `groupByDate` і `calendarAgeInDays`, unit-тести в `gallery_grouping_test.dart`; показ груп на екрані входить у верстку 3.4.
- [x] 3.4 Пошук, лічильник, «немає результатів», список і сітка. Перевірка: widget- і golden-тести вимог «Search by name», «Empty tab state», «List and grid views». Виконано в KAN-79 (Flutter): поле пошуку з «Cancel» і очищенням, лічильник, стан «немає результатів», порожня вкладка під час пошуку, меню «More» з «View as Grid» / «View as List», сітка; widget- і golden-тести. Пункт меню «Select Items» входить у 3.6.
- [ ] 3.5 Відкриття дизайну й скану з повідомленням про помилку. Перевірка: integration_test вимог «Open a saved design» і «Open a saved scan» на iOS-симуляторі й Android-емуляторі.
- [ ] 3.6 Режим вибору, діалог видалення (iOS: закриття без вибору нічого не видаляє; Android: «Назад»), повне видалення. Перевірка: widget- і integration-тести вимог «Selection mode», «Delete confirmation», «Deleted items are removed completely», «Gallery updates after deletion». Стан (KAN-79): є вибір id для «Delete» / «Delete All», видалення з переліком невдач і оновлення після нього (unit-тести); режим вибору, діалог, widget- і integration-тести чекають на макет, видалення файлів — на справжнє сховище (`design-persistence`, `room-scan`).
- [ ] 3.7 Доступність: VoiceOver і TalkBack, найбільший шрифт. Перевірка: widget-тести семантики вимоги «Gallery accessibility» і ручний прогін VoiceOver на iPhone (звіт у PR).
- [ ] 3.8 (KAN-41) Те саме, що 2.8, для iOS і Android. Перевірка: integration-тест `gallery_deletedItemsAreRemovedCompletely_exportPdfRemovedWithTheScan`.
- [ ] 3.9 (KAN-42) Те саме, що 2.9, для iOS і Android. Перевірка: widget-тест `gallery_deleteConfirmation_scanWithLinkedDesigns` і integration-тест `gallery_deletedItemsAreRemovedCompletely_linkedDesignsKeptAfterScanDeletion`.

## 4. qa — паритетні кейси

- [ ] 4.1 Кейси в `docs/qa/parity/gallery.md` для кожної вимоги; для «Свідомих відмінностей» з proposal кейси підтверджують нову поведінку, а не референс. Перевірка: кожен кейс посилається на вимогу.
- [ ] 4.2 Ручний прогін на iPhone з LiDAR, iPhone без LiDAR і Android-телефоні з ARCore (adb-mcp): вкладки, групи, пошук, видалення, офлайн. Перевірка: звіт прогону в PR.
- [ ] 4.3 Оновити `docs/qa/parity-matrix.md` рядками вимог `gallery`. Перевірка: кожна вимога дельти має рядок з точною назвою.

## 5. docs-writer — документація

- [ ] 5.1 Запис `KAN-28` у `CHANGELOG.md`, `[Unreleased]` → `Added`. Перевірка: запис є в diff PR.

## Workflow follow-up

- Після merge архівувати зміну (`/openspec-archive-change add-gallery`), і `gallery` зʼявиться в `openspec/specs/`.
