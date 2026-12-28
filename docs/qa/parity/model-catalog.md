# Паритетні кейси: каталог моделей (зріз 2, KAN-75)

Вимоги: [`add-model-catalog`](../../../openspec/changes/add-model-catalog/specs/model-catalog/spec.md) (13 рядків матриці зрізу 2) і три рядки зрізу 2 з [`add-connectivity`](../../../openspec/changes/add-connectivity/specs/connectivity/spec.md). Відмінності від референсу — у [`proposal.md`](../../../openspec/changes/add-model-catalog/proposal.md). Правило закриття — [ADR-011](../../adr/ADR-011-phase-3-slices.md) п. 3.

## Звідки позначки

- Код: `main` разом із ще не змердженими PR #169 і #170 (гілка `docs/KAN-75-model-catalog-parity`, `db5027a`). Gradle- і Flutter-тести пройшли на цьому коді 2026-12-28 (зі слів основної сесії; `qa` повністю їх не запускав).
- **E** — емулятор `roomplanner_claude` (API 36), нативний і Flutter Android, debug-збірки з довірою до локального CA, вхід «Catalog (debug)», бекенд з 74 моделями, 2026-12-28. Фізичних телефонів не було.
- **S** — Flutter iOS на симуляторі iPhone 17e, перевірено основною сесією 2026-12-27/28. Зараховано лише перелічене нею.
- **C** — `curl` до того самого бекенду.
- «Немає мережі» — режим польоту; «сервер недоступний» — знято `adb reverse`. Помилку 5xx руками не відтворювали: бекенд не чіпали.
- Стани, яких у справжніх даних немає, на E отримано правкою збереженої копії даних на пристрої (розмір файлу не змінювався, після перевірки копію повернуто): нова версія моделі (Flutter), прихована модель без назви чи файлу (обидва). У нативному стару версію зімітовано перейменуванням збереженого файлу.
- Обрив і прогрес на E — через TCP-ретранслятор з обмеженою швидкістю між пристроєм і бекендом; TLS проходить наскрізь.
- Очікувані результати взято з OpenSpec. Референс не запускали: відмінності з `proposal.md` відомі лише з читання коду.

Позначки: ✅ пройдено вручну · «авто» — лише автотест цього сценарію · 🟡 частково · «нп» — не перевірено · «зріз N» — чекає зрізу N і не рахується · «—» — не стосується.

Скорочення тестів (назва тесту — `<spec>_<вимога>_<сценарій>`). Android: `RT` = `CatalogRepositoryTest`, `MD` = `ModelDownloadsTest`, `TF` = `TagFilterTest`, `CC` = `CatalogConnectivityTest`, `IM` = `CatalogImagesTest`, `VM` = `CatalogViewModelTest`, `FL` = `CatalogFlowTest`, `SH` = `CatalogScreenshotTest`. Flutter: `cd` = `catalog_data_test`, `dl` = `model_download_test`, `tg` = `tag_filter_test`, `im` = `catalog_image_test`, `sc` = `catalog_screen_test`.

Колонки: **B** — бекенд, **A** — нативний Android, **I** — Flutter iOS, **F** — Flutter Android.

## model-catalog

| Кейс і сценарій | Кроки → очікування | B | A | I | F | Доказ |
|---|---|---|---|---|---|---|
| **MC-1 Catalog content comes from launch data** | | | | | | |
| Catalog opened with fresh data | Запуск з мережею, каталог → кімнати й категорії одразу, без індикатора | ✅ | ✅ | ✅ | ✅ | C: menu, tags, models — 200, `ETag`, `If-None-Match` → 304; E, S |
| Catalog opened offline with cached data | Після запуску з мережею — «літак», перезапуск, каталог → збережений вміст | — | ✅ | авто | ✅ | E; `cd`; S бачив кеш лише без сервера |
| Refreshed data arrives while open | Нові дані під час перегляду категорії → список оновлюється на місці, кімната й фільтр лишаються | — | авто | авто | авто | `RT`, `VM`, `cd` |
| **MC-2 Items without required data are hidden** | | | | | | |
| Without a name or platform file | Дані з моделлю без назви й без файлу платформи → обох немає, решта без помилки | ✅ | ✅ | авто | ✅ | C: 74 моделі мають назву, обидва файли, версію, розміщення; E (6 з 8 столів); `RT`, `cd` |
| iOS client gets an iOS file | Завантажити модель → USDZ | ✅ | — | ✅ | — | C: 74 USDZ (розмір і sha256); S; `cd` |
| Android client gets an Android file | Завантажити модель → GLB | ✅ | ✅ | — | ✅ | C: 74 GLB; E: «Delivered/Selected …, GLB» |
| **MC-3 Catalog availability states** | | | | | | |
| After Continue without data offline | Чисте встановлення, «літак», «Continue», каталог → offline з «Retry», без спливних повідомлень | — | ✅ | авто | ✅ | E; `cd`. На E повернення мережі саме відкриває вміст |
| After a server error, Retry → content | Чисте встановлення без сервера, «Continue», каталог → error; повернути сервер, «Retry» → loading → content | ✅ | ✅ | авто | ✅ | E (помилка зʼєднання, не 5xx; кадр loading не спіймано); `RT`, `cd` |
| Valid empty catalog | Каталог без моделей → empty з поясненням, не помилка | авто | авто | авто | авто | `CatalogRepositoryIT`; `RT`, `VM`, `SH`; `cd`, `sc` |
| **MC-4 Room selection** | | | | | | |
| Switch room | Вибрати іншу кімнату → її категорії | — | ✅ | авто | ✅ | E; `cd`, `sc` |
| Restored after relaunch | Вибрати, закрити застосунок, відкрити каталог → та сама кімната | — | ✅ | авто | ✅ | E; `cd` |
| Remembered room unavailable | Запамʼятованої немає чи неактивна → перша активна | — | авто | авто | авто | `RT`; `cd` |
| **MC-5 Coming soon** | | | | | | |
| Tap on an inactive category | «Islands» → не відкривається, «Coming soon» | ✅ | ✅ | авто | ✅ | C: прапорці `active` в меню; E; `cd` |
| Tap on an inactive room | Неактивна кімната → вибір не змінюється | ✅ | ✅ | авто | ✅ | E; `cd`. У даних неактивні Bathroom, Bedroom, Hallway |
| Active category without models | Така категорія заблокована з «Coming soon» | — | авто | авто | авто | `RT`; `cd` |
| **MC-6 Category model list** | | | | | | |
| Open a category from a room | Kitchen → Chairs → моделі з тегом «kitchen», чіп видно | — | ✅ | авто | ✅ | E (8 моделей); `TF`, `tg`; S бачив список і картинки |
| Downloaded and not downloaded | Позначка «потрібне завантаження» лише на незавантажених | — | ✅ | авто | ✅ | E; `MD`, `dl` |
| Previews offline | Без мережі показані раніше превʼю є, решта — заглушка; після відновлення довантажуються | — | ✅ | авто | ✅ | E (кеш картинок очищено → заглушки → довантажилися); `IM`, `im` |
| **MC-7 Tag filtering** | | | | | | |
| Apply two tags | «leather» + «black» → «Show (2)», 2 моделі, групи Material і Color | — | ✅ | авто | ✅ | E (Chairs); `TF`, `tg`; S бачив фільтр |
| Two tags of the same type | «black» + «white» → будь-який з двох | — | ✅ | авто | ✅ | E (5 моделей, збігається з даними); `TF`, `tg` |
| No model matches | «rubber» → «Show (0)», empty, чіпи видно, «Clear All» | — | ✅ | авто | ✅ | E; `TF`, `tg` |
| Close without applying | Позначити «wood», закрити → фільтр не змінився | — | ✅ | авто | ✅ | E; `TF`, `tg` |
| Room tag of an inactive room | Тип Room: неактивні кімнати заблоковані, «Select all» лише активні | — | ✅ | авто | ✅ | E (Flutter: «Show (29)» — усі стільці); `TF`, `tg` |
| **MC-8 Applied tags above the grid** | | | | | | |
| Remove a tag group | «×» на «Color» → обидва кольори знято | — | ✅ | авто | ✅ | E; `TF`, `tg` |
| Filter resets on reopen | Назад і знову в категорію → лише тег кімнати | — | ✅ | авто | ✅ | E; `TF`, `tg` |
| **MC-9 Downloaded on first selection** | | | | | | |
| First selection downloads and hands off | Один тап → прогрес, каталог закривається, модель передано | ✅ | ✅ | ✅ | ✅ | E (розмір і sha256 збігаються з бекендом), S; C: `immutable`, `ETag` = sha256, 404 на невідомий файл |
| Another selected during download | Друга модель → перша скасована без файлу, передано другу | — | ✅ | авто | ✅ | E; `MD`, `dl` |
| Leaves category during download | Назад → файл у кеші, вставки немає | — | ✅ | авто | ✅ | E; `MD`, `dl` |
| Background download fails after leaving | Повернутись → «потрібне завантаження», вибір запускає знову | — | авто | авто | авто | `MD`, `dl` |
| Selection in another category | Chairs у фоні + вибір у Tables → обидва в кеші, передано лише Tables | — | ✅ | авто | ✅ | E; `MD`, `dl` |
| Selection offline without the file | «Літак», тап → повідомлення, нічого не передано | — | ✅ | авто | ✅ | E; `MD`, `dl` |
| **MC-10 Download failures** | | | | | | |
| Not enough storage | Заповнити сховище, тап → «Not enough storage space…», повтор на картці, часткового файлу немає | — | ✅ | авто | ✅ | E; `MD`, `dl` |
| File cannot be opened as a model | Пошкоджений файл → не передано, повтор, не збережено | — | авто | авто | авто | `MD`, `dl` |
| **MC-11 Cached on the device** | | | | | | |
| Cached model selected offline | «Літак», тап по завантаженій → передано без повідомлення | — | ✅ | 🟡 | ✅ | E; `MD`, `dl`; S — без сервера, не без мережі |
| Two models with the same file name | Кожна зі своїм файлом | — | авто | авто | авто | `MD`, `dl` |
| Cached file removed | Видалити файл → «потрібне завантаження», вибір завантажує | — | ✅ | авто | ✅ | E; `MD`, `dl` |
| Removed from catalog keeps file | Нові дані без моделі → файл лишається | — | авто | авто | авто | `MD`, `dl` |
| **MC-12 Model version updates** | | | | | | |
| New version with connection | Стара на пристрої, тап → прогрес, нова замінює після перевірки | авто | ✅ | авто | ✅ | E (імітація, див. вище); `AssetDownloadIT`; `MD`, `dl` |
| New version offline | «Літак» → передано стару, без помилки | — | ✅ | авто | ✅ | E; `MD`, `dl` |
| New version fails to download | Сервер недоступний → передано стару без помилки, наступного разу — знову | — | ✅ | авто | ✅ | E (помилка зʼєднання, не відповідь сервера); відсутність `model_download_failed` — лише `MD`, `dl` |
| **MC-13 Catalog entry and exit** | | | | | | |
| Add a model from the editor | З редактора: кімната → категорія → модель → каталог закрито, редактор отримав модель | — | зріз 7a | зріз 7a | зріз 7a | |
| Leave without selection | «Назад» без вибору → редактор, сцена та сама | — | зріз 7a | зріз 7a | зріз 7a | |
| Catalog without data from the editor | Без даних і мережі → offline з «Retry», назад без втрати сцени | — | зріз 7a | зріз 7a | зріз 7a | |
| **MC-14 Replacement selection** | | | | | | |
| Replace a wall model | Заміна дзеркала → лише настінні моделі категорії, без тегу кімнати | — | зріз 7b | зріз 7b | зріз 7b | |
| Replace a model that holds other models | На столі стоїть лампа → лише столи, на які можна ставити | — | зріз 7b | зріз 7b | зріз 7b | |
| Replace a model that stands on another | Лампа на столі → лише лампи, які можна ставити на іншу | — | зріз 7b | зріз 7b | зріз 7b | |
| Replacement model needs a download | Незавантажена заміна → прогрес, потім передано редактору | — | зріз 7b | зріз 7b | зріз 7b | |
| Category is no longer in the catalog | Empty «заміни недоступні», повернення в редактор | — | зріз 7b | зріз 7b | зріз 7b | |
| **MC-15 Accessible** | | | | | | |
| iOS VoiceOver on a locked category | Фокус на «Islands» → назва, «Coming soon», недоступна | — | — | авто | — | `sc` lockedCategoryOnIos; на слух — телефон |
| Android TalkBack during download | Фокус на картці → назва й прогрес | — | 🟡 | — | 🟡 | E: субтитри TalkBack («Azure Comfort, downloading», «16 percent»; «80 percent, Midnight Walnut, downloading»); на слух не перевірено |
| Largest system font | Шрифт 2.0, категорія з довгими назвами → назви повні, фільтр доступний | — | ✅ | 🟡 | ✅ | E; S — двоколонкова сітка на XXL і фільтр на найбільшому |

## connectivity (рядки зрізу 2)

| Кейс і сценарій | Кроки → очікування | A | I | F | Доказ |
|---|---|---|---|---|---|
| **CN-1 Previously loaded data stays available offline** | | | | | |
| Launch offline with stored data | Запуск з мережею, «літак», перезапуск → каталог зі збереженими даними, банер | ✅ | авто | ✅ | E; `CC`, `cd` |
| First launch offline without data | Чисте встановлення в «літаку» → offline, не порожній каталог | ✅ | авто | ✅ | E; `CC`, `cd` |
| Refresh fails while stored data shown | Запуск без сервера → дані лишаються | ✅ | ✅ | ✅ | E, S (кеш без сервера) |
| Invalid response does not replace stored data | Замість відповіді HTML-сторінка → кеш не змінено | авто | авто | авто | `CC`, `cd`; справжню captive-мережу на iPhone не перевіряли |
| **CN-2 User network actions give feedback while offline** | | | | | |
| Tap on a not downloaded model | Повідомлення, завантаження не починається | ✅ | авто | ✅ | E; `MD`, `dl` |
| Tap on a downloaded model | Передано без повідомлення | ✅ | 🟡 | ✅ | E; `MD`, `dl`; S — без сервера |
| Action succeeds with connection | Прогрес, потім модель доступна | ✅ | ✅ | ✅ | E, S |
| **CN-3 Interrupted downloads end in a retryable state** | | | | | |
| Connection lost during download | «Літак» під час завантаження → «Tap to retry», часткового файлу немає | ✅ | авто | ✅ | E; `MD`, `dl` |
| Server error | Відповідь з помилкою → повтор на картці | авто | авто | авто | `MD`, `dl`; S бачив повтор при недоступному сервері |
| Retry after the connection returns | Тап → завантаження з нуля, модель передано | ✅ | ✅ | ✅ | E, S |
| No automatic restart | Повернути мережу → само не стартує | ✅ | авто | ✅ | E; `MD`, `dl` |
| Truncated file | Коротший чи невірний файл → помилка, не збережено | авто | авто | авто | `MD`, `dl` |

## Розбіжності

Розбіжностей зі сценаріями OpenSpec на емуляторі й у відповідях бекенду не знайдено. Відомі обмеження, які не заводяться повторно: відновлення каталогу Flutter після вбивства процесу (зріз 7a), ручка шторки лише на Android, повтор пошкодженої картинки (Flutter одразу, Android при наступній появі), розрив слова «Contemporary Sleek» на iPhone шириною 375 на XL і найбільшому шрифті, близько 24 с до помилки на Android без мережі.

Примітка: у Flutter після виходу з категорії картка, що впала, знову показує «потрібне завантаження». Помилка забувається разом зі списком; вимозі це не суперечить (повтор доступний).

## Чому рядки матриці не ✅

| Рядок | B | A | I | F |
|---|---|---|---|---|
| Previously loaded data | — | ✅ | без мережі на iOS руками не бачили; captive-мережа на iPhone | ✅ |
| User network actions feedback | — | ✅ | відгуку офлайн на iOS руками не бачили | ✅ |
| Availability states | ✅ | ✅ | стан offline чи error самого каталогу на iOS не бачили | ✅ |
| Room selection | — | ✅ | перемикання й відновлення кімнати не названі в перевірці S | ✅ |
| Coming soon | ✅ | ✅ | тап по «Coming soon» не названий у S | ✅ |
| Applied tags | — | ✅ | прибирання групи не назване в S | ✅ |
| Download failures | — | ✅ | брак місця: потрібен iPhone (симулятор має диск Mac) | ✅ |
| Version updates | ✅ | ✅ | оновлення версії руками не бачили | ✅ |
| Accessible | — | TalkBack на слух | VoiceOver на слух; найбільший шрифт у категорії | TalkBack на слух |

## Прогін на iOS-симуляторі (без телефона)

| № | Крок → очікування | Закриває |
|---|---|---|
| 1 | Kitchen → Living room → категорії змінилися; закрити застосунок, відкрити каталог → Living room | Room selection |
| 2 | Тапнути неактивну кімнату й категорію «Islands» → нічого не відкривається, вибір той самий | Coming soon |
| 3 | Chairs: застосувати «black» і «white», «×» на Color → обидва зняті; назад і знову → лише «kitchen» | Applied tags |
| 4 | Видалити застосунок, зупинити доступ до сервера, запустити, «Continue», каталог → error з «Retry»; відновити, «Retry» → вміст | Availability states |
| 5 | Вимкнути Wi-Fi й кабель на Mac (це перерве інші сесії, що ходять у мережу): відкрити каталог з кешу → банер; тап по незавантаженій → повідомлення; по завантаженій → передано | Previously loaded (частково), User network actions |
| 6 | У збереженій копії моделей (`catalog_models.part` у контейнері застосунку) змінити `"version":1` на `2` однієї завантаженої моделі, не міняючи довжини файлу; без сервера вибрати → версія 1 без помилки; з сервером → прогрес, версія 2 | Version updates |
| 7 | Найбільший шрифт: відкрити Tables → кожну назву видно повністю, кнопка фільтра натискається | Accessible (частково) |

## Прогін на телефонах (для техліда)

iPhone — Flutter; Pixel — обидва застосунки. Перевірку відкладено.

| № | Телефон | Крок → очікування | Закриває |
|---|---|---|---|
| 1 | Pixel | TalkBack увімкнено: почати завантаження, сфокусувати картку → на слух назва й прогрес | Accessible |
| 2 | iPhone | VoiceOver: фокус на «Islands» → назва, «Coming soon», недоступно | Accessible |
| 3 | iPhone | «Літак»: перезапуск і каталог з кешу → банер; тап по незавантаженій → повідомлення; по завантаженій → передано | Previously loaded, User network actions |
| 4 | iPhone | Заповнити сховище майже повністю, вибрати незавантажену модель → повідомлення про брак місця, повтор на картці | Download failures |
| 5 | iPhone | Якщо є Wi-Fi зі сторінкою авторизації: увійти в мережу без авторизації, запустити → каталог з кешу | Previously loaded |

## Прогалини в автотестах

- E2E (задача 7.2) немає: Maestro і patrol не налаштовані.
- Приховування моделей, порожній каталог, відсутня запамʼятована кімната й категорія без моделей перевіряються лише на штучних даних у unit-тестах.
