# Tasks: add-model-catalog

Тікет: KAN-27. Гілка: `feat/KAN-27-add-model-catalog`. API-контракт змінюється, тому перша група — `architect`, окремим PR. Назви тестів: `modelCatalog_<requirementLowerCamel>_<scenario>` (єдиний формат хвилі 2), наприклад `modelCatalog_modelDownloadFailuresAreReported_notEnoughStorage`. Тексти — за `localization`, події — за `analytics` «Model catalog events», мережеві стани — за `connectivity`.

## Залежності й блокери

- Групи 4–6 не стартують до merge у `main` змін `add-app-launch` (KAN-19) і `add-connectivity` (KAN-20), а також до задач 1.1 і 3.1.
- Задача 1.1 виконується разом із задачею 1.2 `add-app-launch` (операції стартових даних каталогу).
- Інтеграція з редактором (вставка й заміна в сцені) — після `add-ar-placement` (хвиля 3); до того вибрана модель передається через інтерфейс, який перевіряється тестовим двійником.

## 1. architect — контракт (окремий PR)

- [x] 1.1 Описати в `contracts/openapi.yaml` дані каталогу: кімнати (ідентифікатор, назва, постер, іконка, активність, тег кімнати), категорії (назва, постер, активність, моделі), типи тегів і теги (іконка, ознака типу «кімната»), моделі (ідентифікатор, назва, превʼю, версія, теги, файл для iOS і Android з розміром і контрольною сумою, поверхня розміщення, чи можна ставити на модель інші й чи можна її ставити на іншу). Перевірка: lint контракту зелений, приклади покривають неактивну кімнату, порожню категорію й модель без файлу для однієї платформи. Виконано: PR #48 (KAN-50), `getCatalogMenu`, `getCatalogTags`, `getCatalogModels`. Звʼязок категорії й моделей задано з боку моделі (`categoryId`): модель належить одній категорії, як у референсі, де категорія посилається на один список моделей. Lint зелений локально, у CI — після KAN-53; чекає апруву техліда
- [x] 1.2 Визначити видачу файлів моделей і превʼю (HTTPS, кешування, помилки 404 і 5xx). Перевірка: ревʼю техліда, генерація клієнтів проходить. Виконано: PR #48 (KAN-50), `getAsset` (незмінні файли, `immutable`, 404 для відсутнього, невідомого чи невалідного id, 5xx); генерація проходить; чекає апруву техліда

## 2. backend-dev

- [ ] 2.1 Видача даних каталогу за 1.1 у складі стартових даних. Перевірка: контрактні й інтеграційні тести `modelCatalog_catalogContentComesFromLaunchData_*` і `modelCatalog_catalogAvailabilityStates_validEmptyCatalog` зелені
- [ ] 2.2 Видача файлів моделей і превʼю за 1.2 з розміром і контрольною сумою, що збігаються з даними каталогу. Перевірка: інтеграційні тести `modelCatalog_modelIsDownloadedOnFirstSelection_firstSelectionDownloadsAndHandsOffTheModel` (файл і контрольна сума) і `modelCatalog_modelVersionUpdates_newModelVersionWithConnection` (нова версія віддає новий файл) і `modelCatalog_modelIsDownloadedOnFirstSelection_missingFileReturnsNotFound` (404 для відсутнього файлу)

## 3. ui-designer

- [x] 3.1 Опис у `docs/design/screens/catalog.md` (рішення техліда 2026-12-18: замість нових макетів у Figma): список кімнат і категорій, позначка «Coming soon», сітка моделей зі станами (не завантажено, прогрес, помилка з повтором, завантажено), фільтр (типи, теги, «Select all», «Clear All», «Show (N)»), групи тегів над сіткою, стани empty, offline і error, повідомлення про нестачу місця, найбільший шрифт. Перевірка: кожен стан описано, посилання на наявні макети й на опис є в `docs/design/README.md`. Виконано: KAN-70

## 4. android-dev

- [x] 4.1 Модель і репозиторій каталогу на стартових даних: відкидання елементів без назви чи файлу для Android, оновлення в сеансі без втрати вибору. Перевірка: юніт-тести «Catalog content comes from launch data» і «Catalog items without required data are hidden» Виконано: KAN-73, `core:data/catalog`.
- [x] 4.2 Екран каталогу: кімнати (активні першими, запамʼятовування за ідентифікатором, повернення до першої активної), категорії, «Coming soon», стани content/empty/offline/error з «Retry». Перевірка: Compose UI Test і Roborazzi на сценарії «Room selection», «Unavailable rooms and categories are shown as coming soon», «Catalog availability states» Виконано: KAN-73, `feature:catalog` (`CatalogScreen`).
- [x] 4.3 Екран категорії: сітка, превʼю із заглушкою й офлайн-копією, позначка завантаження, початковий тег кімнати. Перевірка: UI-тести «Category model list» Виконано: KAN-73, `feature:catalog` (`CategoryScreen`, `Pictures`).
- [x] 4.4 Фільтр за тегами за 3.1: будь-який тег у межах типу, усі типи разом. Перевірка: юніт-тести логіки й UI-тести «Tag filtering» і «Applied tags are shown above the model grid» Виконано: KAN-73, `core:data/catalog` (`CatalogFilter`), `feature:catalog` (`FilterSheet`, `FilterChips`).
- [ ] 4.5 Завантаження при першому виборі з прогресом, перевірка розміру й суми, відкриття файлу як 3D-моделі (з 6.1), нестача місця; новий вибір скасовує поточне завантаження; після виходу з категорії чи каталогу завантаження завершується у фоні в кеш без вставки. Перевірка: юніт- і UI-тести «Model is downloaded on first selection» і «Model download failures are reported» з підробленими сховищем і мережею Частково: KAN-73, дані (`ModelDownloads`) і картки екрана готові та покриті тестами; не позначено, бо відкриття файлу як 3D-моделі чекає на 6.1 (KAN-72), поки перевіряється лише заголовок GLB.
- [x] 4.6 Кеш файлів за ідентифікатором і версією, без ліміту; файли моделей, яких немає в каталозі, не видаляються; невдале оновлення версії вставляє збережену без помилки; офлайн; видалений файл. Перевірка: юніт-тести «Downloaded models are cached on the device» і «Model version updates» Виконано: KAN-73, `ModelDownloads` і `ModelFileStore`.
- [x] 4.7 Вхід з редактора, повернення з вибраною моделлю і режим заміни. Перевірка: UI-тести «Catalog entry and exit» і «Model replacement selection» Виконано: KAN-73, `CatalogRoute` і `ReplacementRequest`; редактора ще немає (зріз 7a), інтерфейс перевірено тестовим двійником і debug-входом `CatalogDebugActivity`.
- [x] 4.8 Доступність: підписи TalkBack, найбільший шрифт. Перевірка: тест семантики й Roborazzi з максимальним шрифтом («Catalog screens are accessible») Виконано: KAN-73; TalkBack на пристрої ще не перевірено (7.2).
- [x] 4.9 Режим заміни з вхідною умовою редактора: на замінюваній моделі стоять предмети — лише моделі, на які можна ставити; вона стоїть на іншій — лише моделі, які можна ставити на іншу (KAN-40). Перевірка: тести `modelCatalog_modelReplacementSelection_*`, зокрема `replaceAModelThatHoldsOtherModels` і `replaceAModelThatStandsOnAnotherModel` Виконано: KAN-73.

## 5. flutter-dev

- [ ] 5.1 Модель і репозиторій каталогу за 4.1 з вибором файлу для iOS чи Android. Перевірка: юніт-тести, зокрема «iOS client gets an iOS model file» і «Android client gets an Android model file»
- [ ] 5.2 Екрани каталогу й категорії за 4.2–4.3. Перевірка: віджет-тести й golden на ті самі сценарії
- [ ] 5.3 Фільтр за 4.4. Перевірка: юніт- і віджет-тести «Tag filtering»
- [ ] 5.4 Завантаження й кеш за 4.5–4.6 на iOS і Android. Перевірка: юніт-тести з підробленими сховищем і мережею
- [ ] 5.5 Вхід, вихід і заміна за 4.7; доступність VoiceOver і TalkBack за 4.8. Перевірка: віджет-тести й golden з найбільшим шрифтом
- [ ] 5.6 Вхідна умова заміни за 4.9 (KAN-40). Перевірка: віджет-тести `modelCatalog_modelReplacementSelection_*` для обох умов

## 6. ar-dev

- [ ] 6.1 Перевірка, що завантажений файл відкривається як 3D-модель, у `core:ar` і `ar_bridge` (iOS і Android), з результатом «готова до вставки» або «пошкоджена». Перевірка: тести з валідним, обрізаним і невалідним файлом

## 7. qa

- [ ] 7.1 Паритетні кейси для кожного сценарію в `docs/qa/parity/model-catalog.md` з позначеними відмінностями від референсу з `proposal.md`. Перевірка: кожен сценарій spec.md має кейс
- [ ] 7.2 E2E: Maestro або Compose UI Test для Android, patrol для Flutter на iOS-симуляторі й Android-емуляторі; режим польоту, заповнене сховище, підмінений файл моделі. Перевірка: нічний прогін зелений
- [ ] 7.3 Додати й оновлювати рядки `model-catalog` у `docs/qa/parity-matrix.md`. Перевірка: рядок на кожну вимогу, статус відповідає останньому прогону

## 8. docs-writer

- [ ] 8.1 Запис у `CHANGELOG.md` про можливість `model-catalog` з посиланням на KAN-27. Перевірка: запис перелічує каталог, фільтр, завантаження й кеш моделей

## Workflow follow-up

- Архівувати зміну після merge в `main`.
