# Tasks: add-model-catalog

Тікет: KAN-27. Гілка: `feat/KAN-27-add-model-catalog`. API-контракт змінюється, тому перша група — `architect`, окремим PR. Назви тестів: `modelCatalog_<requirementLowerCamel>_<scenario>` (єдиний формат хвилі 2), наприклад `modelCatalog_modelDownloadFailuresAreReported_notEnoughStorage`. Тексти — за `localization`, події — за `analytics` «Model catalog events», мережеві стани — за `connectivity`.

## Залежності й блокери

- Групи 4–6 не стартують до merge у `main` змін `add-app-launch` (KAN-19) і `add-connectivity` (KAN-20), а також до задач 1.1 і 3.1.
- Задача 1.1 виконується разом із задачею 1.2 `add-app-launch` (операції стартових даних каталогу).
- Інтеграція з редактором (вставка й заміна в сцені) — після `add-ar-placement` (хвиля 3); до того вибрана модель передається через інтерфейс, який перевіряється тестовим двійником.
- Зберігання файлів і конвертер — за [ADR-012](../../../docs/adr/ADR-012-catalog-import-and-model-files.md) (KAN-52, прийнято 2026-12-27), формат — за [contracts/catalog/README.md](../../../contracts/catalog/README.md). Справжній вміст для 2.1 дає 9.2, але тестам бекенду досить власних маленьких файлів.

## 1. architect — контракт (окремий PR)

- [x] 1.1 Описати в `contracts/openapi.yaml` дані каталогу: кімнати (ідентифікатор, назва, постер, іконка, активність, тег кімнати), категорії (назва, постер, активність, моделі), типи тегів і теги (іконка, ознака типу «кімната»), моделі (ідентифікатор, назва, превʼю, версія, теги, файл для iOS і Android з розміром і контрольною сумою, поверхня розміщення, чи можна ставити на модель інші й чи можна її ставити на іншу). Перевірка: lint контракту зелений, приклади покривають неактивну кімнату, порожню категорію й модель без файлу для однієї платформи. Виконано: PR #48 (KAN-50), `getCatalogMenu`, `getCatalogTags`, `getCatalogModels`. Звʼязок категорії й моделей задано з боку моделі (`categoryId`): модель належить одній категорії, як у референсі, де категорія посилається на один список моделей. Lint зелений локально, у CI — після KAN-53; чекає апруву техліда
- [x] 1.2 Визначити видачу файлів моделей і превʼю (HTTPS, кешування, помилки 404 і 5xx). Перевірка: ревʼю техліда, генерація клієнтів проходить. Виконано: PR #48 (KAN-50), `getAsset` (незмінні файли, `immutable`, 404 для відсутнього, невідомого чи невалідного id, 5xx); генерація проходить; чекає апруву техліда

## 2. backend-dev

- [x] 2.1 Видача даних каталогу за 1.1 у складі стартових даних: читання згенерованих документів за розділом 4 `contracts/catalog/README.md`; документ, файлів якого бракує на диску, не публікується. Перевірка: контрактні й інтеграційні тести `modelCatalog_catalogContentComesFromLaunchData_*` і `modelCatalog_catalogAvailabilityStates_validEmptyCatalog` зелені
- [x] 2.2 Видача файлів моделей і превʼю за 1.2 з розміром і контрольною сумою, що збігаються з даними каталогу. Перевірка: інтеграційні тести `modelCatalog_modelIsDownloadedOnFirstSelection_firstSelectionDownloadsAndHandsOffTheModel` (файл і контрольна сума) і `modelCatalog_modelVersionUpdates_newModelVersionWithConnection` (нова версія віддає новий файл) і `modelCatalog_modelIsDownloadedOnFirstSelection_missingFileReturnsNotFound` (404 для відсутнього файлу)

## 3. ui-designer

- [x] 3.1 Опис у `docs/design/screens/catalog.md` (рішення техліда 2026-12-18: замість нових макетів у Figma): список кімнат і категорій, позначка «Coming soon», сітка моделей зі станами (не завантажено, прогрес, помилка з повтором, завантажено), фільтр (типи, теги, «Select all», «Clear All», «Show (N)»), групи тегів над сіткою, стани empty, offline і error, повідомлення про нестачу місця, найбільший шрифт. Перевірка: кожен стан описано, посилання на наявні макети й на опис є в `docs/design/README.md`. Виконано: KAN-70

## 4. android-dev

- [x] 4.1 Модель і репозиторій каталогу на стартових даних: відкидання елементів без назви чи файлу для Android, оновлення в сеансі без втрати вибору. Перевірка: юніт-тести «Catalog content comes from launch data» і «Catalog items without required data are hidden» Виконано: KAN-73, `core:data/catalog`.
- [x] 4.2 Екран каталогу: кімнати (активні першими, запамʼятовування за ідентифікатором, повернення до першої активної), категорії, «Coming soon», стани content/empty/offline/error з «Retry». Перевірка: Compose UI Test і Roborazzi на сценарії «Room selection», «Unavailable rooms and categories are shown as coming soon», «Catalog availability states» Виконано: KAN-73, `feature:catalog` (`CatalogScreen`).
- [x] 4.3 Екран категорії: сітка, превʼю із заглушкою й офлайн-копією, позначка завантаження, початковий тег кімнати. Перевірка: UI-тести «Category model list» Виконано: KAN-73, `feature:catalog` (`CategoryScreen`, `Pictures`).
- [x] 4.4 Фільтр за тегами за 3.1: будь-який тег у межах типу, усі типи разом. Перевірка: юніт-тести логіки й UI-тести «Tag filtering» і «Applied tags are shown above the model grid» Виконано: KAN-73, `core:data/catalog` (`CatalogFilter`), `feature:catalog` (`FilterSheet`, `FilterChips`).
- [x] 4.5 Завантаження при першому виборі з прогресом, перевірка розміру й суми, відкриття файлу як 3D-моделі (з 6.1), нестача місця; новий вибір скасовує поточне завантаження; після виходу з категорії чи каталогу завантаження завершується у фоні в кеш без вставки. Перевірка: юніт- і UI-тести «Model is downloaded on first selection» і «Model download failures are reported» з підробленими сховищем і мережею KAN-73: файл відкривається 3D-перевіркою `core:ar` (6.1); результат `NOT_CHECKED` не публікує файл і дає звичайну помилку з повтором (`error_code=unknown`). На емуляторі й пристрої прохід з цією перевіркою в межах задачі не виконувався.
- [x] 4.6 Кеш файлів за ідентифікатором і версією, без ліміту; файли моделей, яких немає в каталозі, не видаляються; невдале оновлення версії вставляє збережену без помилки; офлайн; видалений файл. Перевірка: юніт-тести «Downloaded models are cached on the device» і «Model version updates» Виконано: KAN-73, `ModelDownloads` і `ModelFileStore`.
- [x] 4.7 Вхід з редактора, повернення з вибраною моделлю і режим заміни. Перевірка: UI-тести «Catalog entry and exit» і «Model replacement selection» Виконано: KAN-73, `CatalogRoute` і `ReplacementRequest`; редактора ще немає (зріз 7a), інтерфейс перевірено тестовим двійником і debug-входом `CatalogDebugActivity`. KAN-109: каталог відкриває редактор, debug-вхід прибрано (ADR-011, п. 6).
- [x] 4.8 Доступність: підписи TalkBack, найбільший шрифт. Перевірка: тест семантики й Roborazzi з максимальним шрифтом («Catalog screens are accessible») Виконано: KAN-73; TalkBack на пристрої ще не перевірено (7.2).
- [x] 4.9 Режим заміни з вхідною умовою редактора: на замінюваній моделі стоять предмети — лише моделі, на які можна ставити; вона стоїть на іншій — лише моделі, які можна ставити на іншу (KAN-40). Перевірка: тести `modelCatalog_modelReplacementSelection_*`, зокрема `replaceAModelThatHoldsOtherModels` і `replaceAModelThatStandsOnAnotherModel` Виконано: KAN-73.

## 5. flutter-dev

- [x] 5.1 Модель і репозиторій каталогу за 4.1 з вибором файлу для iOS чи Android. Перевірка: юніт-тести, зокрема «iOS client gets an iOS model file» і «Android client gets an Android model file». Виконано: KAN-74
- [x] 5.2 Екрани каталогу й категорії за 4.2–4.3. Перевірка: віджет-тести й golden на ті самі сценарії. Виконано: KAN-74
- [x] 5.3 Фільтр за 4.4. Перевірка: юніт- і віджет-тести «Tag filtering». Виконано: KAN-74
- [x] 5.4 Завантаження й кеш за 4.5–4.6 на iOS і Android. Перевірка: юніт-тести з підробленими сховищем і мережею Виконано: KAN-74, відкриття файлу як 3D-моделі — `ArBridge().checkModelFile` (6.1); на пристроях це ще не перевірено
- [x] 5.5 Вхід, вихід і заміна за 4.7; доступність VoiceOver і TalkBack за 4.8. Перевірка: віджет-тести й golden з найбільшим шрифтом. Виконано: KAN-74
- [x] 5.6 Вхідна умова заміни за 4.9 (KAN-40). Перевірка: віджет-тести `modelCatalog_modelReplacementSelection_*` для обох умов. Виконано: KAN-74

## 6. ar-dev

- [x] 6.1 Перевірка, що завантажений файл відкривається як 3D-модель, у `core:ar` і `ar_bridge` (iOS і Android), з результатом «готова до вставки» або «пошкоджена». Перевірка: тести з валідним, обрізаним і невалідним файлом
- [ ] 6.2 Перевірка готових файлів на пристроях після 9.2: розмір, фронт, точка опори й матеріали однакові на Android (GLB) і iOS (USDZ). Вибірка: Cedar_Grove, Driftwood_Slab, Smart_Rack, Midnight_Walnut, Modern_Maple, Silver_Haven, White_Symphony і письмові столи. Перевірка: знімки з обох платформ у тікеті, потрібні `rotateY` записано в опис

## 7. qa

- [x] 7.1 Паритетні кейси для кожного сценарію в `docs/qa/parity/model-catalog.md` з позначеними відмінностями від референсу з `proposal.md`. Перевірка: кожен сценарій spec.md має кейс Виконано: KAN-75.
- [ ] 7.2 E2E: Maestro або Compose UI Test для Android, patrol для Flutter на iOS-симуляторі й Android-емуляторі; режим польоту, заповнене сховище, підмінений файл моделі. Перевірка: нічний прогін зелений
- [x] 7.3 Додати й оновлювати рядки `model-catalog` у `docs/qa/parity-matrix.md`. Перевірка: рядок на кожну вимогу, статус відповідає останньому прогону Виконано: KAN-75, прогін 2026-12-28; рядки оновлюються далі після перевірок на телефонах і в зрізах 7a, 7b.

## 8. docs-writer

- [ ] 8.1 Запис у `CHANGELOG.md` про можливість `model-catalog` з посиланням на KAN-27. Перевірка: запис перелічує каталог, фільтр, завантаження й кеш моделей

## 9. devops

- [x] 9.1 Конвертер в `infra/catalog/converter/` і workflow CI за розділом 3 `contracts/catalog/README.md`, runbook `docs/runbooks/catalog.md` (додати модель, скопіювати файли, rollback). Перевірка: обовʼязкові тести з розділу 3 зелені в CI на Linux і локально на macOS
- [x] 9.2 Перше наповнення `infra/catalog/source/` зі старого додатка за розділом 5: 6 кімнат, 14 категорій, 22 теги, 74 моделі. Конвертацію справжніх файлів запускає основна сесія або техлід. Перевірка: `convert`, `render --check` і `verify` без помилок для всіх 74 моделей
- [x] 9.3 Локальне оточення: каталог готових файлів у `compose.dev.yml` (`ASSETS_DIR`, лише читання) і TLS-проксі, бо URL файлів завжди HTTPS. Перевірка: файл моделі завантажується за URL з `getCatalogModels`, SHA-256 збігається

## Workflow follow-up

- Архівувати зміну після merge в `main`.
