# Паритетні кейси: галерея (зріз 3, KAN-80, `add-gallery` 4.1)

Вимоги: [`add-gallery`](../../../openspec/changes/add-gallery/specs/gallery/spec.md) і три наскрізні вимоги зрізу 3 з `add-device-support` та `add-localization`. Тут лишаються також кейси двох рядків, які рішенням техліда 2026-12-24 перейшли в пізніші зрізи: числа (NM, зріз 9) і повне видалення (RM, зріз 8); вони знадобляться там. Правила закриття — [ADR-011](../../adr/ADR-011-phase-3-slices.md), вигляд — [`gallery.md`](../../design/screens/gallery.md).

## Як заповнюється матриця

За [ADR-011](../../adr/ADR-011-phase-3-slices.md) п. 3 (рішення техліда 2026-12-24); сценарії, що чекають на фічу пізнішого зрізу (п. 1.2), у таблицях позначено «зріз N».

## Прогін 2026-12-24

- Код: `main` на `3b7b09b`, debug-збірки з демо-даними. Нативний Android `com.roomplannerar.native`, Flutter `com.roomplannerar.flutter`.
- Пристрій: емулятор `roomplanner_claude` (API 36, 1080×2400, 420 dpi), без сервісів ARCore і без TalkBack. Світла тема. API — локальний тестовий сервер.
- Результат у таблицях — ручна перевірка за деревом доступності та знімками екрана; «авто» — сценарій пройдено лише автотестом. Автотести перелічено під таблицями.
- Flutter iOS: прогін координатора того ж дня. Симулятор iPhone 17 без LiDAR, `flutter_app` ідентичний `main` `3b7b09b`, debug, регіон uk_UA, 24 години; інший регіон і формат годин передано параметрами запуску. VoiceOver не вмикали, мережу симулятора окремо від Mac не вимкнути.
- Фізичні телефони (`add-gallery` 4.2) не проганялись.

Позначки: ✅ пройдено вручну · «авто» — пройдено лише автотестом, перелік під таблицею · 🟡 частково (причина поруч) · «не перевірено» (причина поруч) · «зріз N» — чекає функції зрізу N і не рахується. Колонки клієнтів тут ідуть у порядку Android, Flutter Android, Flutter iOS, а в матриці паритету — Android, Flutter iOS, Flutter Android.

Демо-дані в клієнтах різні (нативний: 7 дизайнів і 3 скани; Flutter: 6 і 3), тому числа в результатах відрізняються від прикладів специфікації. Помилку видалення викликано так: каталог демо-превʼю зроблено лише для читання (`run-as … chmod 500`). Зіпсоване й відсутнє превʼю — перезапис і видалення файла там само.

Скорочення в автотестах. Android: `VM` = `GalleryViewModelTest.kt`, `DVM` = `GalleryDeletionViewModelTest.kt`, `UI` = `GalleryScreenInteractionTest.kt`, `Shot` = `GalleryScreenScreenshotTest.kt`, `Dlg` = `GalleryDeleteDialogTest.kt`, `Card` = `GalleryCardTest.kt` (усі в `android/feature/gallery/src/test/`). Flutter: файли з `flutter_app/test/features/gallery/`, без префікса `gallery_` і суфікса `_test.dart` (напр. `search` = `gallery_search_test.dart`). Це тести на JVM і widget-тести: E2E на пристрої (Compose UI Test, Maestro, integration_test, patrol) для галереї ще немає.

## gallery / Gallery main screen

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| MS-1 | 1 item | Лишити на вкладці один елемент; потім два | «1 item», «2 items»; заголовок «Designs», без «Sessions» | ✅ «1 item» (Scans); «2 items» — авто | ✅ «1 item», «2 items» | ✅ «1 item», «3 items» |
| MS-2 | Main screen with scans available | Холодний старт | «Designs», «Search», гайд, меню, лічильник, вкладки Designs і Scans, «+» | ✅ на емуляторі: вкладки на Android є завжди | ✅ так само | не перевірено зі сканами: потрібен iPhone з LiDAR |
| MS-3 | Guide button | Ввести запит, перейти на Scans, натиснути гайд, повернутись | Відкривається гайд; вкладка й запит збережені | ✅ вкладка й запит «room»; гайд — зріз 4 | ✅ так само | ✅ запит «Kit» збережено; гайд — зріз 4 |
| MS-4 | Main screen offline | Вимкнути Wi-Fi й дані, перезапустити | Ті самі елементи, лише банер «Internet connection lost» | ✅ | ✅ | не перевірено: потрібен iPhone |

Автотести:

- MS-1: Android — `UI` `gallery_galleryItemCard_cardContent` перевіряє «2 items»; Flutter `screen`: `gallery_galleryMainScreen_oneItemCounter`, `gallery_galleryMainScreen_twoItemsCounter`
- MS-2: `UI` `deviceSupport_scansModeAvailability_androidPhoneShowsBothTabs`; Flutter `view_golden`: `gallery_designsAndScansTabs_tabs${suffix}Golden`
- MS-3: `UI` `gallery_galleryMainScreen_guideButton`, `GalleryRouteTest.kt` `gallery_galleryMainScreen_doubleTapOnTheGuideOpensOneScreen`; Flutter `header`: `gallery_galleryMainScreen_guideButtonOpensStub`, `search`: `gallery_galleryMainScreen_queryKeptAfterReturning`
- MS-4: немає (банер перевіряється в `connectivity`)

## gallery / Designs and Scans tabs

Android завжди має вкладки (`gallery.md` §1.4), тому їх поведінка не залежить від обладнання.

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| TB-1 | Switch to Scans | Натиснути вкладку Scans; перезапустити застосунок | Заголовок «Scans», список і лічильник лише сканів; після холодного старту Designs | ✅ | ✅ | не перевірено: потрібен iPhone з LiDAR |
| TB-2 | iPhone without LiDAR | Відкрити головний екран на iPhone без LiDAR | Лише дизайни, без вкладок і дій зі сканами | — | — | ✅ вкладок, лічильника й дій зі сканами немає |
| TB-3 | Tab kept after returning | Scans → відкрити скан → назад | Вибрана вкладка Scans | ✅ (екран скану — заглушка, зріз 9) | ✅ так само | не перевірено: потрібен iPhone з LiDAR |

Автотести:

- TB-1: `UI` `gallery_designsAndScansTabs_switchingTabs`, `VM` `gallery_designsAndScansTabs_everyTabShowsItsOwnItems`; Flutter `tabs`: `gallery_designsAndScansTabs_switchToScans`
- TB-2: Flutter `tabs`: `deviceSupport_scansModeAvailability_iPhoneWithoutLidar`, `view_golden`: `deviceSupport_scansModeAvailability_noTabsGolden`
- TB-3: Flutter `tabs`: `gallery_designsAndScansTabs_tabKeptAfterReturning`; Android — немає

## gallery / Create actions on the main screen

Рядок зрізу 6. Прогін на телефонах 2026-12-24/25 (Pixel 6, iPhone 16 Pro); докази — [`ar-session-setup.md`](ar-session-setup.md).

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| CR-1 | Scans available | «+» → «Add new design»; «+» → «Add new scan» | Меню з двома пунктами; пункт запускає потік | ✅ меню, дизайн відкриває AR; потік скану — зріз 8 | ✅ так само | ✅ дизайн з «+» (слова техліда, меню окремо не фіксували); скан — зріз 8 |
| CR-2 | iPhone without LiDAR | «+» на iPhone без LiDAR | Одразу новий дизайн | — | — | ✅ симулятор 2026-12-24 (тоді заглушка) |
| CR-3 | Double tap while starting | Двічі поспіль натиснути пункт меню | Один екран; «+» показує стан виконання | ✅ один екран; спінер — авто | ✅ так само | авто |
| CR-4 | Start fails before AR opens | Відхилити камеру, почати дизайн | Поведінка `permissions` і `device-support`, «+» знову доступна | ✅ | ✅ | ✅ слова техліда |

Автотести:

- CR-1: `UI` `gallery_createActionsOnTheMainScreen_menuOffersDesignAndScan`; Flutter `create`: `gallery_createActions_menuItemOpensStub_$item`
- CR-2: Flutter `create`: `gallery_createActions_iPhoneWithoutLidarStartsAtOnce`
- CR-3: `VM` `gallery_createActionsOnTheMainScreen_onlyOneLaunchUntilTheScreenIsShownAgain`, `UI` `gallery_createActionsOnTheMainScreen_nothingReactsWhileStarting`; Flutter `create`: `gallery_createActions_doubleTapOpensOneScreen`
- CR-4: Flutter `ar_entry_host_test.dart` `gallery_createActions_progressWhileTheStepsRun` (відмова від сервісів ARCore, далі «+» доступна)

## gallery / Gallery item card

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| CD-1 | Card content | Регіон US, 12 годин; переглянути картки | Превʼю, назва, дата виду `Saturday, December 12, 2026 at 3:05 PM` | ✅ формат дати такий самий (інші дати) | ✅ так само | ✅ (en_US) `Thursday, December 24, 2026 at 11:57 AM` |
| CD-2 | Missing preview | Видалити й зіпсувати файл превʼю, відкрити вкладку | Заглушка замість превʼю, назва й дата на місці | ✅ дизайни: видалене й зіпсоване; скани: картки без превʼю | ✅ скани: видалене й зіпсоване | 🟡 заглушка елемента без превʼю є; зіпсований файл — авто |
| CD-3 | Long name | Переглянути довгу назву списком і сіткою | Трикрапка; у дереві доступності повна назва | ✅ | ✅ | ✅ два рядки з трикрапкою, повна назва в дереві |

Автотести:

- CD-1: `UI` `gallery_galleryItemCard_cardContent`; Flutter `card`: `gallery_galleryItemCard_cardContent`
- CD-2: `Card` `gallery_galleryItemCard_placeholderOnlyWithoutAReadablePreview`, `GalleryPreviewLoaderTest.kt` `gallery_galleryItemCard_missingOrCorruptedPreview`; Flutter `card`: `gallery_galleryItemCard_missingPreview`, `gallery_galleryItemCard_corruptedPreview`
- CD-3: `UI` `gallery_galleryItemCard_longName`, `Card` `gallery_galleryItemCard_longNameIsCut`; Flutter `card`: `gallery_galleryItemCard_longName`

## gallery / Grouping by date

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| GR-1 | Three groups | Відкрити вкладку з елементами різного віку | «Previous 7 Days», «Previous 30 Days», «Older»; межі 7/8 і 30/31 днів. Референс: лише дві групи, все старше 7 днів у «Previous 30 Days» (свідома відмінність 1) | ✅ 7/8 і 30/31 днів | ✅ 7 днів у «Previous 7 Days», 45 і 400 днів у «Older» | ✅ |
| GR-2 | Same minute | Два дизайни о 15:05:10 і 15:05:40 | Пізніший перший (референс сортує з точністю до хвилини) | авто | авто | авто |
| GR-3 | Date in the future | Запустити, перевести годинник назад, вийти на екран і повернутись | Елемент перший у «Previous 7 Days», без падіння | ✅ | ✅ | авто |

Автотести:

- GR-1: `core/data` `DateGroupsTest.kt` `gallery_groupingByDate_threeGroups`, `gallery_groupingByDate_boundariesAreCalendarDays`; Flutter `grouping`: `gallery_groupingByDate_threeGroups`, `gallery_groupingByDate_boundaries`; `list`: `gallery_groupingByDate_threeGroupsWithHeaders`
- GR-2: `DateGroupsTest.kt` `gallery_groupingByDate_sameMinute`; Flutter `grouping`: `gallery_groupingByDate_sameMinute`
- GR-3: `DateGroupsTest.kt` `gallery_groupingByDate_dateInTheFuture`; Flutter `grouping`: `gallery_groupingByDate_dateInTheFuture`

## gallery / Gallery content loading

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| LD-1 | New item after saving | Зберегти скан, повернутись | Скан першим у «Previous 7 Days», лічильник більший | зріз 8 | зріз 8 | зріз 8 |
| LD-2 | Storage cannot be read | Зробити сховище нечитабельним | Помилка з «Retry», не порожній стан (свідома відмінність 4) | авто | авто | авто |
| LD-3 | Refresh fails after content was shown | Збій повторного читання | Вміст лишається, повідомлення з повтором | авто | авто | авто |
| LD-4 | Refresh fails on an empty tab | Збій повторного читання порожньої вкладки | Порожній стан і повідомлення | авто | авто | авто |
| LD-5 | Loading offline | Без мережі перезапустити | Вміст не залежить від мережі | ✅ | ✅ | 🟡 лише автотест; потрібен iPhone офлайн |

Автотести:

- LD-1: `VM` `gallery_contentLoading_readsAgainWhenTheScreenIsShown`; Flutter `refresh`: `gallery_galleryContentLoading_newItemAfterSaving`
- LD-2: `VM` `gallery_contentLoading_storageFailureBeforeContentShowsErrorAndRetryRecovers`, `UI` `gallery_contentLoading_storageCannotBeRead`; Flutter `controller`: `gallery_galleryContentLoading_storageCannotBeReadGivesError`, `screen`: `gallery_galleryContentLoading_retryButtonRereads`
- LD-3: `UI` `gallery_contentLoading_refreshFailsAfterContentWasShown`; Flutter `refresh`: `gallery_galleryContentLoading_refreshFailsAfterContentShown`
- LD-4: `UI` `gallery_contentLoading_refreshFailureOfAnEmptyTabKeepsTheEmptyState`; Flutter `controller`: `gallery_galleryContentLoading_failedRereadKeepsEmptyTab`
- LD-5: Flutter `controller`: `gallery_galleryContentLoading_loadingOfflineKeepsItems`; Android — немає

## gallery / Empty tab state

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| EM-1 | No designs | «Delete All» на Designs | «0 items», «There are no designs here!» з підказкою, «+» доступна. Референс: текст вшитий у картинку (свідома відмінність 5) | ✅ | ✅ | ✅ |
| EM-2 | No scans | Спорожнити Scans | Порожній стан саме про скани | ✅ | ✅ | 🟡 лише автотест; потрібен iPhone з LiDAR |
| EM-3 | Last item deleted | На Scans лишити один елемент і видалити | Порожній стан цієї вкладки | ✅ | ✅ | ✅ «Delete All» |

Автотести:

- EM-1: `UI` `gallery_emptyTabState_noDesigns`; Flutter `list`: `gallery_emptyTabState_noDesigns`
- EM-2: `Shot` `gallery_emptyTabState_noScans`; Flutter `list`: `gallery_emptyTabState_noScans`
- EM-3: Flutter `search`: `gallery_emptyTabState_lastItemDeleted`, `controller`: `gallery_galleryUpdatesAfterDeletion_lastItemsDeleted`; Android — немає

## gallery / Search by name

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| SR-1 | Matching items | Ввести «KITCH» | «Kitchen», «Old kitchen», лічильник M/N однаковий на всіх пристроях (свідома відмінність 6) | ✅ 2/7 | ✅ 2/6 | ✅ «Kit», 2/6 |
| SR-2 | Single item in the tab | Один скан, ввести частину назви | «1/1 item matched your search» | ✅ | ✅ | авто |
| SR-3 | No results | На Scans ввести «zzz» | «0/N …», «No scans found» і підказка | ✅ | ✅ | ✅ на Designs: «0/4 …», «No designs found» |
| SR-4 | Query kept across tabs | Ввести «room», перейти на Scans | Запит і фільтр лишаються | ✅ | ✅ | 🟡 лише автотест; потрібен iPhone з LiDAR |
| SR-5 | Query kept, target tab empty | Спорожнити Scans, ввести «room» на Designs, перейти | Порожній стан вкладки, не «немає результатів» | ✅ | ✅ | 🟡 лише автотест; потрібен iPhone з LiDAR |
| SR-6 | Back on Android during search | «Назад» двічі | Перше ховає клавіатуру, друге очищає запит | ✅ | ✅ | — |
| SR-7 | Scrolling the results | Прокрутити список з клавіатурою | Клавіатура ховається, запит лишається | ✅ | ✅ | ✅ |
| SR-8 | Query typed in a scrolled list | Прокрутити донизу, ввести «kit» | Список з початку: лічильник і перші збіги | ✅ | ✅ | ✅ (2026-12-23, попередня збірка; сьогодні авто) |
| SR-9 | Search offline | Без мережі шукати | Працює | ✅ | ✅ | 🟡 лише автотест; потрібен iPhone офлайн |

Автотести:

- SR-1: `core/data` `NameSearchTest.kt` `gallery_searchByName_matchingItems`, `UI` `gallery_searchByName_matchingItemsCounter`; Flutter `search`: `gallery_searchByName_matchingItems`
- SR-2: `UI` `gallery_searchByName_singleItemInTheTab`; Flutter `search`: `gallery_searchByName_oneItemCounter`
- SR-3: `UI` `gallery_searchByName_noResults`; Flutter `search`: `gallery_searchByName_noResults`
- SR-4, SR-5: `VM` `gallery_searchByName_queryIsKeptAcrossTabsAndAnEmptyTabStaysEmpty`; Flutter `search`: `gallery_searchByName_queryKeptAcrossTabs`, `gallery_searchByName_emptyTargetTabShowsEmptyState`
- SR-6: `UI` `gallery_searchByName_listDragHidesTheKeyboardAndBackClearsTheQuery`, `gallery_searchByName_backOnlyHidesAShownKeyboard`; Flutter `search`: `gallery_searchByName_backOnlyHidesOpenKeyboard`
- SR-7: `UI` `gallery_searchByName_listDragHidesTheKeyboardAndBackClearsTheQuery`; Flutter `search`: `gallery_searchByName_scrollHidesKeyboard`
- SR-8: `UI` `gallery_searchByName_newQueryGoesToTheStartOfTheList`; Flutter `search`: `gallery_searchByName_listStartsOver_$scenario`
- SR-9: Flutter `search`: `gallery_searchByName_offline`; Android — немає

## gallery / List and grid views

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| VW-1 | Switch to grid | Меню → «View as Grid» | Сітка з тими самими групами; пункт стає «View as List» і навпаки | ✅ | ✅ | ✅ сітка, пункт стає «View as List»; назад — авто |
| VW-2 | View kept across tabs | Увімкнути сітку, перейти на іншу вкладку | Теж сітка | ✅ | ✅ | 🟡 лише автотест; потрібен iPhone з LiDAR |

Автотести:

- VW-1: `UI` `gallery_listAndGridViews_moreMenuSwitchesTheView`; Flutter `grid`: `gallery_listAndGridViews_switchToGridAndBack`
- VW-2: `VM` `gallery_listAndGridViews_oneChoiceForBothTabs`; Flutter `grid`: `gallery_listAndGridViews_viewKeptAcrossTabs`

## gallery / Open a saved design

Рядок зрізу 11: у матриці не оновлюється.

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| OD-1 | Design opens | Тап по дизайну | Відновлення саме цього дизайну | 🟡 відкривається заглушка | 🟡 так само | не перевірено (зріз 11) |
| OD-2 | Corrupted design | Тап по пошкодженому | Повідомлення про помилку, галерея реагує (свідома відмінність 3) | зріз 11 | зріз 11 | зріз 11 |
| OD-3 | Design offline | Без мережі відкрити | Не блокується | зріз 11 | зріз 11 | зріз 11 |
| OD-4 | Camera denied | Відхилити камеру, тап | Шлях у Settings, галерея реагує | зрізи 6, 11 | зрізи 6, 11 | зрізи 6, 11 |

Автотести:

- OD-1: `GalleryRouteTest.kt` `gallery_createActionsOnTheMainScreen_doubleTapOnACardOpensOneScreen`; Flutter `create`: `gallery_galleryItemCard_tapOpensStub`
- OD-2, OD-3, OD-4: немає

## gallery / Open a saved scan

Рядок зрізу 9: у матриці не оновлюється.

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| OS-1 | Scan opens | Тап по скану | План кімнати | 🟡 відкривається заглушка | 🟡 так само | зріз 9 |
| OS-2 | Corrupted scan | Тап по пошкодженому | Повідомлення про помилку | зріз 9 | зріз 9 | зріз 9 |
| OS-3 | Scan offline | Без мережі відкрити | План відкривається | не перевірено (зріз 9) | 🟡 офлайн відкривається заглушка | зріз 9 |

Автотести:

- OS-1: немає окремого для скану
- OS-2, OS-3: немає

## gallery / Selection mode

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| SL-1 | Search is unavailable in selection mode | Ввести «kitchen», «Select Items» | Поле зберігає запит і неактивне; видно лише 2 знайдені; замість гайду й меню «Done»; вкладок і «+» немає | ✅ | ✅ | ✅ |
| SL-2 | Select items | Натиснути два елементи | Обидва позначені, «Delete All» → «Delete», нічого не відкрилось | ✅ | ✅ | ✅ |
| SL-3 | Leave selection mode | Вибрати один, «Done», увійти знову | Позначки зняті, кнопки, вкладки й «+» повернулись | ✅ | ✅ | ✅ |

Автотести:

- SL-1: `UI` `gallery_selectionMode_cardsToggleAndTheRestIsUnavailable`, `VM` `gallery_selectionMode_onlyFoundItemsStaySelectedAndDoneDropsTheChoice`; Flutter `selection`: `gallery_selectionMode_searchQueryKept`
- SL-2: `UI` `gallery_selectionMode_selectItemsFromTheMenu`; Flutter `selection`: `gallery_selectionMode_enterAndPick`
- SL-3: `UI` `gallery_selectionMode_doneAndBackLeave`; Flutter `selection`: `gallery_selectionMode_leftBy_$leave`

## gallery / Delete confirmation

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| DC-1 | Delete selected | Вибрати 2 скани, «Delete», підтвердити | Діалог «Delete 2 scans?»; 2 зникають, режим вимкнено | ✅ | ✅ | ✅ дизайни, «Delete 2 designs?» |
| DC-2 | Cancel | «Cancel» у діалозі | Нічого не видалено, вибір лишається. Референс: ролі кнопок переплутані (свідома відмінність 2) | ✅ | ✅ | ✅ нічого не видалено; збереження вибору бачили 2026-12-23, сьогодні авто |
| DC-3 | Android back dismisses | Системна «Назад» | Діалог закрито без видалення | ✅ | ✅ | — |
| DC-4 | iOS dismiss outside | Тап поза діалогом на iOS | Нічого не видалено | — | — | ✅ тап поза діалогом нічого не робить |
| DC-5 | Delete All during search | Пошук, «Select Items», «Delete All» | Діалог називає лише знайдені; видаляються лише вони (свідома відмінність 7); подія `gallery_items_deleted` | ✅ поведінка; подія — зріз 5 | ✅ так само | ✅ «Delete 2 found designs?», 6 → 4; подія — зріз 5 |
| DC-6 | Scan with linked designs | Видалити скан з двома дизайнами | Попередження про привʼязані дизайни | зріз 13 | зріз 13 | зріз 13 |

Автотести:

- DC-1: `DVM` `gallery_deleteConfirmation_deleteSelected`, `Dlg` `gallery_deleteConfirmation_dialogNamesTypeCountAndScope`; Flutter `delete`: `gallery_deleteConfirmation_selected`, `gallery_deleteConfirmation_scans`
- DC-2: `DVM` `gallery_deleteConfirmation_cancelKeepsTheSelection`, `Dlg` `gallery_deleteConfirmation_cancelAndDelete`; Flutter `delete`: `gallery_deleteConfirmation_android_dismissedBy_$way`
- DC-3: `Dlg` `gallery_deleteConfirmation_androidBackDismisses`; Flutter `delete`: `gallery_deleteConfirmation_android_dismissedBy_$way`
- DC-4: Flutter `delete`: `gallery_deleteConfirmation_iOSDialog`
- DC-5: `DVM` `gallery_deleteConfirmation_deleteAllDuringSearchTakesOnlyTheItemsNamedWhenItOpened`; Flutter `delete`: `gallery_deleteConfirmation_onlyFound`, `query`: `gallery_deleteConfirmation_deleteAllDuringSearch`; подія — немає
- DC-6: немає

## gallery / Deleted items are removed completely

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| RM-1 | No leftovers after scan deletion | Видалити скан з превʼю, перевірити файли, перезапустити | Ні даних, ні превʼю; не зʼявляється після перезапуску. Референс лишає PNG (свідома відмінність 2) | 🟡 файл демо-превʼю видалено; перезапуск не перевіряється (дані в памʼяті) | 🟡 так само | не перевірено |
| RM-2 | Export PDF removed with the scan | Видалити скан з PDF у кеші | PDF видалено | зріз 12 | зріз 12 | зріз 12 |
| RM-3 | Linked designs kept after scan deletion | Видалити скан з дизайнами | Дизайни лишаються без привʼязки | зріз 13 | зріз 13 | зріз 13 |
| RM-4 | Partial failure | Вибрати 3, видалення одного зробити невдалим | 2 видалено, 1 лишився, «1 design could not be deleted» | ✅ | ✅ | не перевірено вручну; авто |
| RM-5 | Delete offline | Видалити без мережі | Працює | ✅ | ✅ | не перевірено: потрібен iPhone |

Автотести:

- RM-1: `core/data` `DemoGalleryRepositoryTest.kt` `gallery_deletedItemsAreRemovedCompletely_previewFileIsDeleted`; Flutter `repository`: `gallery_deletedItemsAreRemovedCompletely_previewFileRemoved`, `gallery_deletedItemsAreRemovedCompletely_notListedAgain`
- RM-2, RM-3: немає
- RM-4: `core/data` `LocalGalleryRepositoryTest.kt` `gallery_deletedItemsAreRemovedCompletely_partialFailure`; Flutter `controller`: `gallery_galleryUpdatesAfterDeletion_partialFailure`
- RM-5: немає

## gallery / Gallery updates after deletion

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| UP-1 | Counter after deletion | Вибрати 2 з 3 сканів, «Delete» | Режим вимкнено, «1 item», порожні групи зникли | ✅ | ✅ | ✅ 3 → «1 item», порожня група зникла |
| UP-2 | Counter after partial failure | Вибрати 3 дизайни, один не видаляється | Список і лічильник показують те, що лишилось; повідомлення | ✅ 7 → 5 | ✅ 4 → 2 | не перевірено вручну; авто (список і повідомлення) |
| UP-3 | Update offline | Видалити без мережі | Оновлення таке саме | ✅ | ✅ | не перевірено: потрібен iPhone, автотесту немає |

Автотести:

- UP-1: `UI` `gallery_galleryAccessibility_counterTakesTheFocusAfterADeletion`, `core/data` `DemoGalleryRepositoryTest.kt` `gallery_galleryUpdatesAfterDeletion_demoItemsDisappear`; Flutter `delete`: `gallery_galleryUpdatesAfterDeletion_$scenario`
- UP-2: `DVM` `gallery_galleryUpdatesAfterDeletion_counterAfterPartialFailure`; Flutter `delete`: `gallery_galleryUpdatesAfterDeletion_$scenario`
- UP-3: немає

## gallery / Gallery accessibility

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| A-1 | Screen reader on a card | TalkBack, режим вибору, фокус на вибраному | Назва, дата, «вибрано» | 🟡 у дереві: назва, дата, checkbox checked; TalkBack на слух не перевірено | 🟡 так само | 🟡 у дереві назва, дата, checkbox 0/1; VoiceOver не перевірено |
| A-2 | Empty state is readable | TalkBack на порожній вкладці | Текст озвучується | 🟡 тексти є в дереві; на слух не перевірено | 🟡 так само | 🟡 тексти в дереві; VoiceOver не перевірено |
| A-3 | Focus after deletion | TalkBack, видалити два | Фокус на лічильнику, озвучено кількість | не перевірено: потрібен TalkBack; відкрите спостереження щодо «Delete All» у KAN-80 | не перевірено: потрібен TalkBack | не перевірено: потрібен VoiceOver |
| A-4 | Focus after cancelling deletion | TalkBack, «Cancel» у діалозі | Фокус на дії видалення | не перевірено: потрібен TalkBack | не перевірено: потрібен TalkBack | не перевірено: потрібен VoiceOver |
| A-5 | Bottom bar is read last | TalkBack, гортати елементи | Нижня панель після карток | не перевірено: потрібен TalkBack | не перевірено: потрібен TalkBack | не перевірено: потрібен VoiceOver |
| A-6 | Largest font | Шрифт 200%: список, сітка, меню, вибір, діалог, пошук без результатів | Пошук, вкладки, «+», «Delete» доступні, текст не перекривається | ✅ | ✅ | ✅ найбільший розмір iOS, темна тема: сітка, меню, вибір, діалог; порожній стан і пошук без результатів не дивились |

Автотести:

- A-1: `Card` `gallery_galleryAccessibility_selectedCardTellsItsState`; Flutter `selection`: `gallery_galleryAccessibility_cardInSelection`
- A-2: немає окремого (тексти: `UI` `gallery_emptyTabState_noDesigns`, Flutter `list`: `gallery_emptyTabState_$scenario`)
- A-3: `GalleryCounterFocusTest.kt`, `UI` `gallery_galleryAccessibility_counterTakesTheFocusAfterADeletion`; Flutter `accessibility`: `gallery_galleryAccessibility_focusAfterDialog`
- A-4: Flutter `accessibility`: `gallery_galleryAccessibility_focusAfterDialog`; Android — немає
- A-5: `UI` `gallery_galleryAccessibility_bottomBarIsReadLast`; Flutter `accessibility`: `gallery_galleryAccessibility_focusOrder`
- A-6: `Shot` `gallery_galleryAccessibility_*LargestFont`; Flutter `accessibility`: `gallery_galleryAccessibility_largestFontAt$width`, `gallery_galleryAccessibility_largestFontEmptyAndError`

## device-support / Scans mode availability

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| SC-1 | iPhone with LiDAR shows scans | Головний екран, вкладка Scans, нове сканування | Вкладки є, сканування запускається | — | — | не перевірено: потрібен iPhone з LiDAR; сканування — зріз 8 |
| SC-2 | iPhone without LiDAR hides scans | Головний екран | Жодного елемента про скани | — | — | ✅ |
| SC-3 | Android phone without Depth API shows scans | Телефон без Depth API | Вкладки є, сканування запускається | не перевірено: потрібен телефон | не перевірено: потрібен телефон | — |
| SC-4 | Scans tab while ARCore services are missing | Емулятор без сервісів ARCore, «Add new scan» | Вкладка видима; запуск веде до встановлення ARCore | ✅ вкладка видима; встановлення ARCore — зріз 6 | ✅ так само | — |
| SC-5 | Scans tab offline | Без мережі відкрити Scans | Локальні скани, можна почати сканування | 🟡 скани видно (прогін координатора 2026-12-24, режим «літак» на емуляторі); сканування — заглушка | 🟡 скани видно; сканування — заглушка | не перевірено: потрібен iPhone з LiDAR |

Автотести:

- SC-1: Flutter `tabs`: `deviceSupport_scansModeAvailability_iPhoneWithLidar`
- SC-2: Flutter `tabs`: `deviceSupport_scansModeAvailability_iPhoneWithoutLidar`
- SC-3: `UI` `deviceSupport_scansModeAvailability_androidPhoneShowsBothTabs`; Flutter — немає окремого
- SC-4, SC-5: немає

## localization / Plural and parameterized strings

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| PL-1 | English singular and plural | Кількості 0, 1, 2+ у лічильнику, виборі, діалозі | Однина для 1, множина для 0 і 2 | ✅ «0 items», «1 item», «2 designs», «1 design» | ✅ так само | ✅ «0 items», «1 item», «3 items», «1 item selected», «2 items selected», «Delete 1 design?» |
| PL-2 | Category names come from resources | Назви категорій скану | Обидві форми з ресурсів | зріз 8 | зріз 8 | зріз 8 |
| PL-3 | Language with more plural forms | Тестова збірка з мовою one/few/many/other | Правильна форма без змін коду | авто | ✅ тестова збірка (нижче) | ✅ тестова збірка (нижче) |
| PL-4 | Missing plural form in a translation | Переклад без форми | Форма other або англійська | авто | ✅ тестова збірка (нижче) | ✅ тестова збірка (нижче) |
| PL-5 | Translation with mismatched placeholders | Зіпсовані параметри в перекладі | Перевірка ресурсів повідомляє; на екрані англійська | авто | авто | авто |

Автотести:

- PL-1, PL-3, PL-4, PL-5: `core/ui` `SafeStringsTest.kt`: `localization_PluralAndParameterizedStrings_englishSingularAndPlural`, `_languageWithMorePluralForms`, `_missingPluralFormUsesOther`, `_missingOtherFormShowsEnglish`, `_mismatchedPlaceholdersShowEnglish`; перевірка ресурсів перекладу — `app` `TranslationResourcesTest.kt`; `flutter_app/test/l10n/arb_check_test.dart`: `localization_pluralAndParameterizedStrings_englishSingularAndPlural`, `_languageWithMoreForms`, `_mismatchedPlaceholders`, `_strippedToEnglish`
- PL-2: немає

PL-3 і PL-4 для Flutter пройдено разовою тестовою збіркою 2026-12-24: у копії `flutter_app` поза репозиторієм додано `app_uk.arb` з формами one/few/many/other для лічильника й лише `other` для вибору, виконано `flutter gen-l10n` без змін коду; 1, 3, 5, 21 дали one, few, many, one, відсутня форма — `other`, відсутній рядок — англійський. Перевірка йде в Dart, тому зараховується обом платформам.

## localization / Locale-aware number formatting

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| NM-1 | US region | Показати 1234.5 | `1,234.5` | авто; на екранах не видно | авто; на екранах не видно | авто |
| NM-2 | Region with its own English locale data | `de-DE`, 3.25 і 1234.5 | `3,25`, `1.234,5` | авто | авто | авто |
| NM-3 | Region without English locale data | `uk-UA` | `3.25`, `1,234.5` | авто | авто | авто |
| NM-4 | Unknown or missing region | Локаль без регіону | `en-001` | авто | авто | авто |

Автотести:

- NM-1…NM-4: `core/ui` `DeviceFormatsTest.kt`: `localization_LocaleAwareNumberFormatting_usRegion`, `_regionWithItsOwnEnglishData`, `_regionWithoutEnglishData`, `_unknownOrMissingRegion`; `UI` `localization_LocaleAwareNumberFormatting_galleryCounterFollowsTheRegion`; `flutter_app/test/core/formats/device_formats_test.dart`: `localization_localeAwareNumberFormatting_$scenario`; `screen`: `localization_localeAwareNumberFormatting_itemCounter`

## localization / Locale-aware date and time formatting

| Кейс | Сценарій OpenSpec | Кроки | Очікуваний результат і перевірки | Android | Flutter Android | Flutter iOS |
|---|---|---|---|---|---|---|
| DT-1 | US region | `en-US`, 12 годин | `Thursday, December 24, 2026 at 11:17 AM` | ✅ | ✅ | ✅ |
| DT-2 | Device locale without English locale data | `uk-UA`, 24 години | `Thursday, 24 December 2026 at 11:31`, усе англійською | ✅ | ✅ | ✅ `Thursday, 24 December 2026 at 11:54` |
| DT-3 | Device locale with English locale data | `de-DE`, 24 години | День перед місяцем, 24-годинний час | ✅ | ✅ | ✅ de_DE |
| DT-4 | User chooses 12-hour time in a day-first region | `uk-UA`, 12 годин | `11:31 am` малими | ✅ | ✅ | ✅ uk_UA, 12 годин: `11:58 am` |
| DT-5 | User overrides 24-hour setting | `en-US`, 24 години | 24-годинний час | ✅ | ✅ | ✅ en_US, 24 години: `11:58` |
| DT-6 | Export date near midnight | Експорт PDF о 00:30 | Локальна дата | зріз 12 | зріз 12 | зріз 12 |
| DT-7 | Time zone changed after saving | Змінити пояс Київ → UTC, повернутись | Час на 2 години менший, порядок той самий | ✅ | ✅ | ✅ симулятор: 15:08 (Київ) → 13:08 (UTC), порядок той самий (обмеження під таблицею) |
| DT-8 | Unknown region | Локаль без регіону | `en-001`, без падіння | авто | авто | авто |

Автотести:

- DT-1…DT-5, DT-8: `core/ui` `DeviceFormatsTest.kt`: `localization_LocaleAwareDateAndTimeFormatting_usRegion`, `_deviceLocaleWithoutEnglishData`, `_deviceLocaleWithEnglishData`, `_twelveHourTimeInADayFirstRegion`, `_userOverrides24HourSetting`, `_unknownRegion`; Flutter `device_formats_test.dart`: `localization_localeAwareDateAndTimeFormatting_$scenario`
- DT-6: Flutter: `localization_localeAwareDateAndTimeFormatting_exportDateNearMidnight` (лише форматування дати); Android — немає
- DT-7: `DeviceFormatsTest.kt` `localization_LocaleAwareDateAndTimeFormatting_timeZoneChangedAfterSaving`, `RememberDeviceFormatsTest.kt` `_timeZoneChangedWhileRunning`; Flutter `…_timeZoneChangedAfterSaving`

DT-7 на Flutter iOS: прогін координатора 2026-12-24 на тому самому симуляторі iPhone 17, пояс передано процесу змінною `TZ`. Europe/Kyiv — «Thursday, 24 December 2026 at 15:08», UTC у ту саму хвилину — «… at 13:08»; порядок усіх 6 дизайнів однаковий (Kitchen, Bedroom, Old kitchen, Living room…, Office, Nursery). Обмеження: демо-дизайни створюються заново щозапуску, тож це не той самий збережений елемент; переклад часу збереженого моменту перевіряє автотест.

## Автотести, запущені 2026-12-24

- Android: `:feature:gallery`, `:core:data`, `:core:ui`, `:core:ar` `testDebugUnitTest` — 374 тести, 0 падінь; окремо `:app` `TranslationResourcesTest` (PL-5) — пройшов.
- Flutter: `test/features/gallery`, `test/core/formats`, `test/core/platform/device_settings_test.dart`, `test/l10n/arb_check_test.dart`, `test/l10n/localization_test.dart` — 261 тест, усі пройшли.

## Звірка з референсом (за кодом, iOS-застосунок не запускався)

Перевірено в `reference/ios-app/Room planner`:

| Референс | Де в коді | Нові клієнти |
|---|---|---|
| Дві групи; все старше 7 днів — «Previous 30 Days»; дата порівнюється після перетворення на рядок до хвилини | `MainScreenPresenter.filterSessions`, `DateFormatter+Extension` | три групи, повна дата (GR-1) |
| «Delete» / «Delete All» — заголовок кнопки скасування | `AlertType.cancelButtonTitle` | «Cancel» — скасування (DC-2) |
| Видалення скану прибирає лише `.dat`, PNG-превʼю лишається | `FileStorageManager.delete`, `CapturedRoomManager` | превʼю видаляється (RM-1) |
| «Delete All» видаляє всі елементи вкладки, зокрема приховані пошуком | `MainScreenPresenter.deleteAllItems` | лише знайдені (DC-5) |
| «Sessions» у назвах діалогів | `MainScreenPresenter.deletePopupConfig` | «Designs» |
| Лічильник: «item» + «s» склеюється в коді | `BottomContainerView.setupNumberLabel` | множина з ресурсів (PL-1) |
| Назви груп, «View as Grid/List», «Select Items», пошук без урахування регістру за входженням | `filterSessions`, `TopContainerView`, `search(with:)` | збігається |

Решту свідомих відмінностей (3, 4, 5) взято з proposal; окремо в коді референсу не перевірялись.

**Відкритий пункт для 4.2:** референс звірено лише за кодом, старий iOS-застосунок не запускали, тож скріншотів і станів із ним не порівнювали.

## Чому рядки матриці не ✅

| Вимога | Android | Flutter Android | Flutter iOS |
|---|---|---|---|
| Scans mode availability | SC-3: телефон без Depth API | SC-3: телефон без Depth API | SC-1, SC-5: iPhone з LiDAR |
| Gallery accessibility | A-1…A-5: TalkBack | A-1…A-5: TalkBack | A-1…A-5: VoiceOver |
| Gallery main screen | ✅ | ✅ | MS-2: iPhone з LiDAR; MS-4: офлайн на iPhone |
| Designs and Scans tabs | ✅ | ✅ | вкладки на iOS вручну ще не бачили: iPhone з LiDAR |
| Gallery updates after deletion | ✅ | ✅ | UP-3: офлайн на iPhone |
| Search by name | ✅ | ✅ | SR-4, SR-5: iPhone з LiDAR; SR-9: офлайн на iPhone |
| Gallery content loading | ✅ | ✅ | LD-5: офлайн на iPhone |
| List and grid views | ✅ | ✅ | VW-2: iPhone з LiDAR |
| Empty tab state | ✅ | ✅ | EM-2: iPhone з LiDAR |

**Перенесені рядки** (ADR-011 п. 1.3 і п. 2, рішення техліда 2026-12-24), у матриці лишаються 🟡 і в підсумок зрізу 3 не входять:

- `Locale-aware number formatting` — зріз 9: дробових і чотиризначних чисел на екранах галереї немає; NM-1…NM-4 проходять поки лише автотестами.
- `Deleted items are removed completely` — зріз 8: RM-1 потребує справжнього збереження, демо-сховище відновлює елементи щозапуску. RM-5 на iOS ще не перевірено; гілку для дизайнів перевіряє DoD зрізу 11.

**Чому «Gallery content loading» ✅ на Android і Flutter Android.** Читання, помилку й повторну спробу перевірено тестами з фейковим сховищем, а зріз 3 за ADR-011 — це галерея на фейковому сховищі; показ елементів і читання офлайн бачили вручну, LD-1 чекає збереження (зріз 8).

## Прогін на телефонах (для техліда)

Тільки те, чого не перевірити без телефона. Потрібні debug-збірки: демо-дані є лише в них. Flutter debug на iPhone відкривається тільки з `flutter run` по кабелю, не з іконки.

**Не перевірити зараз:** плавність прокрутки Flutter у release. У release і profile демо-сховища немає, галерея порожня; міряти можна, коли зʼявиться справжнє збереження.

### Android-телефон з ARCore (нативний і Flutter, `add-gallery` 4.2)

| № | Крок | Очікуваний результат | Нативний | Flutter |
|---|---|---|---|---|
| 1 | Увімкнути TalkBack, «Select Items», вибрати картку, навести на неї | Озвучено назву, дату і «вибрано» (A-1) | | |
| 2 | Спорожнити Scans, навести на порожній стан | Текст і підказка озвучуються (A-2) | | |
| 3 | Вибрати 2 дизайни, «Delete», «Cancel» | Фокус повертається на «Delete» (A-4) | | |
| 4 | Той самий вибір, «Delete», підтвердити | Фокус на лічильнику, озвучено нову кількість (A-3) | | |
| 5 | «Select Items», «Delete All», підтвердити | Фокус на лічильнику «0 items»; на нативному це відкрите спостереження KAN-80 (A-3) | | |
| 6 | Гортати екран свайпом до кінця | Нижню панель озвучено після карток (A-5) | | |
| 7 | Accessibility Scanner на списку, сітці, режимі вибору й діалозі | Немає зауважень щодо підписів, контрасту й розміру цілей | | |
| 8 | Телефон без Depth API, якщо є: головний екран, вкладка Scans | Вкладки є, Scans відкривається (SC-3) | | |

### iPhone з LiDAR (Flutter)

| № | Крок | Очікуваний результат | Результат |
|---|---|---|---|
| 1 | Холодний старт | «Designs», «Search», гайд, меню, лічильник, вкладки Designs і Scans, «+» (MS-2) | |
| 2 | Вкладка Scans, потім перезапуск | Лише скани й їх лічильник; після старту Designs (TB-1) | |
| 3 | Scans, відкрити скан, повернутись | Лишається вкладка Scans (TB-3) | |
| 4 | Увімкнути сітку, перейти на іншу вкладку | Теж сітка (VW-2) | |
| 5 | Спорожнити Scans | Порожній стан саме про скани (EM-2) | |
| 6 | Режим «літак», відкрити Scans, «+», «Add new scan» | Локальні скани видно, запуск не блокується мережею; зараз відкривається заглушка (SC-5) | |
| 7 | VoiceOver на картці скану в режимі вибору | Назва, дата, «вибрано» (A-1) | |
| 8 | Ввести «room» на Designs, перейти на Scans; потім те саме з порожніми Scans | Запит лишається; порожній стан вкладки (SR-4, SR-5) | |

### iPhone без LiDAR (Flutter)

| № | Крок | Очікуваний результат | Результат |
|---|---|---|---|
| 1 | Режим «літак», перезапустити | Ті самі елементи, лише банер «Internet connection lost» (MS-4, LD-5) | |
| 1а | Там же шукати за частиною назви | Пошук працює (SR-9) | |
| 2 | Там же видалити один дизайн | Видалено, лічильник і групи оновились (UP-3) | |
| 3 | VoiceOver, режим вибору, фокус на вибраній картці | Назва, дата, «вибрано» (A-1) | |
| 4 | VoiceOver, «Delete All», підтвердити | Порожній стан озвучується, фокус на лічильнику (A-2, A-3) | |
| 5 | Перезапустити, вибрати 2, «Delete», «Cancel» | Фокус на «Delete» (A-4) | |
| 6 | Гортати екран свайпом до кінця | Нижню панель озвучено після карток (A-5) | |
| 7 | Найбільший шрифт доступності, VoiceOver, відкрити діалог видалення | «Cancel» і «Delete» озвучуються як кнопки | |

## Спостереження (не розбіжності з вимогами)

- Панель вибору напівпрозора (`gallery.md` §3.8, фон 75%): назва й дата картки під нею накладаються на «N items selected» і «Delete» в обох клієнтах і читаються погано. Питання до дизайну.
- Банер «Internet connection lost» закриває лічильник, доки показаний (`gallery.md` §1.5 це дозволяє).
- Розмір шрифту доступності iOS більший за 200% з `gallery.md` §7.4: заголовок обрізається до «Desig…», у сітці «Bedroom» рветься посеред слова. Не порушення вимоги, питання до дизайну.
- На тому ж розмірі «Cancel» і «Delete» в діалозі iOS показані в дереві як StaticText, а не Button (на звичайному — Button). Натискання працює; перевірити з VoiceOver (крок 7 таблиці iPhone без LiDAR).
