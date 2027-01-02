## ADDED Requirements

### Requirement: Consent before data collection
Застосунок MUST NOT збирати і надсилати події аналітики й звіти про збої, доки користувач не дав згоду. Запит згоди SHALL показуватися під час запуску, доки на пристрої немає збереженого рішення (місце — `app-launch`, «Launch routing»), однаково для всіх регіонів, з двома рівноцінними діями «Allow» і «Don't allow». Одна згода діє для аналітики і звітів про збої; рішення зберігається на пристрої. Тексти — з ресурсів локалізації (можливість `localization`).

#### Scenario: User grants consent on first launch
- GIVEN застосунок запущено вперше
- WHEN користувач обирає «Allow» на екрані згоди
- THEN збір аналітики і звітів про збої вмикається, і першою подією надсилається `screen_view` з `screen_name` = `onboarding`

#### Scenario: User declines consent
- GIVEN застосунок запущено вперше
- WHEN користувач обирає «Don't allow»
- THEN жодна подія і жоден звіт про збій не збираються і не зберігаються на пристрої
- AND усі функції застосунку працюють так само, як за наявності згоди

#### Scenario: App closed before answering
- GIVEN екран згоди показано, але користувач не відповів
- WHEN застосунок закрито або він упав
- THEN нічого не зібрано, а при наступному запуску екран згоди показується знову

#### Scenario: Consent asked while offline
- GIVEN пристрій без мережі під час першого запуску
- WHEN користувач відповідає на запит згоди
- THEN рішення зберігається на пристрої і застосовується одразу

#### Scenario: Answer cannot be stored
- GIVEN показано запит згоди, а рішення не вдається зберегти на пристрої
- WHEN користувач обирає «Allow» або «Don't allow»
- THEN показується повідомлення про помилку, після якого користувач іде далі за «Launch routing»
- AND збір лишається вимкненим, навіть якщо обрано «Allow», а на наступному запуску запит показується знову

#### Scenario: Android back on the consent request
- GIVEN Android, показано запит згоди
- WHEN користувач виконує системну дію «Назад»
- THEN застосунок згортається, відповідь не записується, збір вимкнено, а після повернення показано той самий запит

### Requirement: Consent can be changed later
Користувач SHALL мати змогу будь-коли змінити рішення перемикачем на екрані `privacy_settings` (розділ «Privacy» меню гайду, `user-guide`), незалежно від того, чи є зміст гайду. Відкликання згоди MUST одразу припиняти збір і видаляти з пристрою ще не надіслані події та звіти про збої. Якщо видалення завершилося помилкою, збір MUST NOT починатися до кінця сеансу, навіть за нової згоди.

#### Scenario: User revokes consent
- GIVEN згоду надано і на пристрої є ненадіслані події та звіт про збій
- WHEN користувач вимикає перемикач у «Privacy»
- THEN нові події і звіти не збираються, ненадіслані видаляються, а ідентифікатор екземпляра аналітики скидається

#### Scenario: User grants consent after declining
- GIVEN користувач раніше відмовився
- WHEN він вмикає перемикач у «Privacy»
- THEN збір починається з наступної дії, а дії з періоду без згоди не відтворюються

#### Scenario: Consent setting cannot be stored
- GIVEN збереження налаштування на пристрої завершилося помилкою
- WHEN користувач змінює рішення
- THEN застосунок показує повідомлення про помилку, і діє попереднє рішення, а якщо воно невідоме — збір вимкнено

#### Scenario: Consent revoked while offline
- GIVEN пристрій без мережі і на пристрої є ненадіслані події
- WHEN користувач відкликає згоду
- THEN події видаляються одразу, і після появи мережі нічого не надсилається

#### Scenario: Deletion after withdrawal fails
- GIVEN користувач відкликав згоду, а видалення ненадісланих даних завершилося помилкою
- WHEN у тому самому сеансі він знову вмикає перемикач у «Privacy»
- THEN рішення зберігається, але до кінця сеансу не збираються ні події, ні звіти про збої
- AND наступний запуск повторює видалення до початку збору

#### Scenario: Privacy is reachable without guide content
- GIVEN меню гайду показує стан loading, empty, error або offline, бо змісту гайду немає
- WHEN користувач відкриває розділ «Privacy»
- THEN показується `privacy_settings`, і рішення можна змінити

### Requirement: No personal data in analytics and crash reports
Події, властивості користувача і звіти про збої MUST NOT містити персональних даних: введених користувачем текстів (назви дизайнів і сканів, пошукові запити), фото, відео, геометрії кімнати, геолокації, контактів, ідентифікатора користувача. Ідентифікатори моделей і категорій каталогу дозволені.

#### Scenario: Saved scan name is not sent
- GIVEN користувач зберігає скан з назвою «Ivan's bedroom»
- WHEN надсилається `scan_saved`
- THEN подія не містить назви скану чи її частини

#### Scenario: Search query is not sent
- GIVEN користувач шукає в галереї «mom's kitchen»
- WHEN надсилається `gallery_search_performed`
- THEN подія містить лише `tab` і `has_results`

#### Scenario: Parameter outside the catalog is dropped
- GIVEN код додає до події параметр, якого немає в каталозі для цієї події
- WHEN подія надсилається
- THEN параметр відкидається, подія йде лише з параметрами з каталогу

#### Scenario: Fatal crash report carries no user text from the app
- GIVEN застосунок упав під час збереження дизайну з введеною назвою
- WHEN формується звіт про фатальний збій
- THEN повідомлення винятків, які створює застосунок, не містять назви дизайну чи шляхів файлів з нею
- AND додаткові ключі й журнали звіту мають лише значення з каталогу

#### Scenario: Offline buffer holds no personal data
- GIVEN пристрій без мережі і користувач зберіг скан з назвою
- WHEN події чекають на доставку на пристрої
- THEN збережені події не містять назви скану

### Requirement: No advertising identifier and no tracking
Застосунок MUST NOT читати рекламний ідентифікатор пристрою, обʼєднувати дані з даними інших застосунків чи передавати їх рекламним мережам. Системний запит дозволу на відстеження не показується.

#### Scenario: iOS without tracking prompt
- GIVEN застосунок на iOS
- WHEN користувач проходить перший запуск і надає згоду на аналітику
- THEN системний запит дозволу на відстеження (ATT) не показується, рекламний ідентифікатор не зчитується

#### Scenario: Android without advertising ID
- GIVEN застосунок на Android (нативний або Flutter)
- WHEN збір аналітики увімкнено
- THEN рекламний ідентифікатор не зчитується, і застосунок не оголошує дозволу на нього

#### Scenario: Tracking limited at OS level
- GIVEN користувач заборонив відстеження або скинув рекламний ідентифікатор у налаштуваннях ОС
- WHEN користувач надав згоду в застосунку
- THEN аналітика працює так само, бо від рекламного ідентифікатора не залежить

### Requirement: Event naming
Назви подій, параметрів і значень SHALL бути англійською в snake_case і братися лише з каталогу цієї специфікації; нативний і Flutter-клієнт MUST надсилати для того самого сценарію однакові події. Код застосунку MUST NOT надсилати подій поза каталогом. Службові події, які провайдер надсилає сам, дозволені лише за переліком сценарію «Automatic provider events».

#### Scenario: Automatic provider events
- GIVEN згоду надано
- WHEN провайдер сам надсилає службові події, які не вимикаються без вимкнення збору
- THEN дозволені лише `first_open`, `session_start`, `user_engagement`, `app_update`, `os_update`, `app_exception`, `firebase_campaign`, а на Android ще `app_remove` і `app_clear_data`

#### Scenario: Names do not depend on device locale
- GIVEN мова і регіон пристрою — uk-UA
- WHEN користувач відкриває каталог моделей
- THEN надсилається `screen_view` з `screen_name` = `model_catalog`

#### Scenario: Same event from native and Flutter clients
- GIVEN той самий сценарій виконано в нативному Android-клієнті і у Flutter-клієнті на Android
- WHEN надсилається `scan_completed`
- THEN назва і параметри однакові, клієнти розрізняються лише властивістю `client_stack`

#### Scenario: Event outside the catalog is not sent
- GIVEN код намагається надіслати подію, якої немає в каталозі
- WHEN подія обробляється
- THEN вона не надсилається, а debug-збірка пише в журнал попередження лише з назвою події, без значень параметрів

#### Scenario: Event names offline
- GIVEN пристрій без мережі
- WHEN користувач виконує сценарій з подіями
- THEN збережені на пристрої події мають ті самі назви й параметри, що й надіслані з мережею

### Requirement: Common user properties
Застосунок SHALL встановлювати й оновлювати при зміні властивості користувача: `client_stack` (`native`, `flutter`), `measurement_system` (`metric`, `imperial` — за регіоном пристрою, можливість `localization`), `ar_supported` і `scan_supported` (true, false).

#### Scenario: Properties set on first event
- GIVEN Flutter-клієнт на iPhone з LiDAR, регіон US
- WHEN надсилається перша подія після згоди
- THEN `client_stack` = `flutter`, `measurement_system` = `imperial`, `ar_supported` = true, `scan_supported` = true

#### Scenario: AR support unknown on Android
- GIVEN на Android підтримку AR не вдалося визначити без мережі
- WHEN надсилається подія
- THEN `ar_supported` і `scan_supported` не встановлюються, доки результат невідомий, і не дорівнюють false

#### Scenario: Region changed offline
- GIVEN пристрій без мережі
- WHEN користувач змінює регіон пристрою з US на GB
- THEN `measurement_system` = `metric` встановлюється локально і доставляється з наступними подіями

### Requirement: Error codes from a fixed list
Параметр `error_code` SHALL мати лише значення: `network_unavailable`, `timeout`, `server_error`, `not_found`, `storage_full`, `permission_denied`, `file_corrupted`, `unsupported_device`, `tracking_lost`, `ar_services_unavailable`, `camera_unavailable`, `scan_processing_failed`, `scan_interrupted`, `ar_session_runtime_failed`, `recording_unavailable`, `unknown`. Текст системних повідомлень про помилки MUST NOT надсилатися.

#### Scenario: Known error is mapped
- GIVEN запит файлу моделі завершився таймаутом
- WHEN надсилається `model_download_failed`
- THEN `error_code` = `timeout`

#### Scenario: Unknown error is mapped to a catalog value
- GIVEN сценарій завершився помилкою, якої немає в переліку
- WHEN надсилається подія помилки
- THEN `error_code` = `unknown`, без тексту системного повідомлення

#### Scenario: Missing network is reported as such
- GIVEN пристрій без мережі
- WHEN не вдається завантажити каталог
- THEN `error_code` = `network_unavailable`, а не `server_error` чи `unknown`

### Requirement: Event delivery without network
Події, записані без мережі, SHALL зберігатися на пристрої й доставлятися після відновлення зʼєднання з часом, коли дія відбулася. Втрата подій, які надійшли пізніше за межу провайдера, прийнятна. Збій доставки MUST NOT блокувати інтерфейс чи показувати користувачу помилку.

#### Scenario: Events recorded offline are delivered later
- GIVEN згоду надано, пристрій без мережі
- WHEN користувач сканує кімнату і зберігає скан
- THEN `scan_started`, `scan_completed` і `scan_saved` доставляються після відновлення мережі з часом дії

#### Scenario: Analytics service unavailable
- GIVEN мережа є, але сервіс аналітики не відповідає
- WHEN застосунок доставляє події
- THEN користувач не бачить помилки, інтерфейс не гальмує, доставка повторюється пізніше

#### Scenario: App closed with undelivered events
- GIVEN на пристрої є ненадіслані події
- WHEN застосунок закрито і запущено знову з мережею
- THEN події з попереднього запуску доставляються

#### Scenario: Events older than the provider limit
- GIVEN події чекали на мережу довше за межу, яку приймає провайдер (значення буде вписано після перевірки `qa`)
- WHEN мережа зʼявляється
- THEN ці події можуть не потрапити у звіти, новіші доставляються, користувач не бачить помилки

### Requirement: Non-production builds are isolated
Debug-збірки і збірки для тестерів SHALL надсилати події і звіти про збої лише в окремий непродакшн-проєкт аналітики. Автотести MUST NOT надсилати подій у жоден проєкт. У продакшн-дані потрапляють лише релізні збірки з магазинів.

#### Scenario: Debug build writes to non-production
- GIVEN розробник запускає debug-збірку і надає згоду
- WHEN він проходить сценарій сканування
- THEN події видно в непродакшн-проєкті і не видно в продакшн-звітах

#### Scenario: Automated tests do not send events
- GIVEN UI-тести запускаються в CI
- WHEN тест проходить сценарій з подіями
- THEN події нікуди не надсилаються, а тест перевіряє їхні назви й параметри локально

#### Scenario: Tester build offline
- GIVEN збірка для тестерів записала події без мережі
- WHEN мережа зʼявляється
- THEN події доставляються лише в непродакшн-проєкт

### Requirement: Screen view events
Кожен показ екрана SHALL надсилати `screen_view` з `screen_name`: `splash`, `onboarding`, `gallery`, `user_guide`, `user_guide_video`, `privacy_settings`, `room_scan`, `floor_plan`, `ar_session_setup`, `ar_session_restore`, `ar_editor`, `model_catalog`, `model_category`, `model_filter`, `video_preview`. Повернення на екран чи з фону — новий показ. Екран згоди подій не надсилає: він до згоди.

#### Scenario: Screen opened
- GIVEN згоду надано
- WHEN користувач відкриває план кімнати зі скану
- THEN надсилається одна подія `screen_view` з `screen_name` = `floor_plan`

#### Scenario: Screen opened in error state
- GIVEN каталог моделей не завантажився через помилку сервера
- WHEN показано екран каталогу зі станом помилки
- THEN надсилаються `screen_view` з `screen_name` = `model_catalog` і `catalog_load_failed`

#### Scenario: Screen opened offline
- GIVEN пристрій без мережі
- WHEN користувач відкриває галерею
- THEN `screen_view` з `screen_name` = `gallery` доставляється пізніше

### Requirement: Dialog events
Показ діалогу SHALL надсилати `dialog_shown` з `dialog_type`, а відповідь — `dialog_action` з `dialog_type` і `action` (`confirm`, `cancel`, `dismiss`). Значення `dialog_type`: `save_scan`, `save_design`, `discard_changes`, `discard_scan`, `delete_item`, `delete_all`, `permission_required`, `update_optional`, `update_required`, `lower_accuracy_warning`, `alignment_mismatch`, `video_not_saved`. Одноразові підказки редактора подій не надсилають.

#### Scenario: User confirms deletion
- GIVEN користувач обрав дизайн для видалення
- WHEN він підтверджує видалення
- THEN надсилаються `dialog_shown` з `dialog_type` = `delete_item` і `dialog_action` з `action` = `confirm`

#### Scenario: Soft update postponed
- GIVEN показано діалог необовʼязкового оновлення
- WHEN користувач обирає «Later» або, на Android, закриває діалог системною дією «Назад»
- THEN надсилається `dialog_action` з `dialog_type` = `update_optional` і `action` = `cancel` чи `dismiss` відповідно

#### Scenario: Lower accuracy warning acknowledged
- GIVEN пристрій без LiDAR чи Depth API, попередження про нижчу точність AR ще не підтверджувалося, його показано і надіслано `dialog_shown` з `dialog_type` = `lower_accuracy_warning`
- WHEN користувач натискає «Got it»
- THEN надсилається `dialog_action` з `dialog_type` = `lower_accuracy_warning` і `action` = `confirm`; повторно попередження і події не показуються

#### Scenario: Lower accuracy warning shown again
- GIVEN попередження про нижчу точність показали, але застосунок закрили без «Got it»
- WHEN попередження показується знову перед наступним входом в AR
- THEN знову надсилається `dialog_shown` з `dialog_type` = `lower_accuracy_warning`

#### Scenario: Scan discarded
- GIVEN на Android під час керованого сканування поставлено хоча б один кут
- WHEN користувач натискає Cancel і підтверджує, що скан треба відкинути, відмовляється або закриває діалог системним жестом
- THEN надсилаються `dialog_shown` з `dialog_type` = `discard_scan` і `dialog_action` з `action` = `confirm`, `cancel` чи `dismiss` відповідно
- AND після `confirm` надсилається `scan_cancelled`

#### Scenario: Video not saved
- GIVEN записане відео не вдалося зберегти, показано діалог «Video not saved» (`media-capture`) і надіслано `dialog_shown` з `dialog_type` = `video_not_saved`
- WHEN користувач обирає «Try Again» або «Discard»
- THEN надсилається `dialog_action` з `dialog_type` = `video_not_saved` і `action` = `confirm` чи `cancel` відповідно

#### Scenario: Editor tip shown
- GIVEN користувач уперше відкрив редактор дизайну
- WHEN показано одноразову підказку редактора
- THEN `dialog_shown` та інші події діалогів не надсилаються

#### Scenario: Dialog shown offline
- GIVEN пристрій без мережі
- WHEN показано діалог збереження скану
- THEN `dialog_shown` з `dialog_type` = `save_scan` доставляється пізніше

### Requirement: Onboarding and user guide events
Застосунок SHALL надсилати `onboarding_completed` після завершення онбордингу, `guide_video_opened` (`guide_item_id`, `section`: `designs`/`scans`, `source`: `onboarding`/`guide`) при кожній зміні поточної теми в плеєрі гайду (відкриття з меню, стрілки, свайп, автоперехід до наступної теми) і `guide_video_failed` (`guide_item_id`, `error_code`), якщо відео не відтворилося.

#### Scenario: Onboarding finished
- GIVEN користувач на першому запуску відкрив перше відео гайду з онбордингу
- WHEN він завершує онбординг
- THEN надсилаються `guide_video_opened` з `source` = `onboarding` і `onboarding_completed`

#### Scenario: Topic changed in guide player
- GIVEN у плеєрі гайду відтворюється тема
- WHEN користувач гортає стрілкою чи свайпом або плеєр сам переходить до наступної теми
- THEN надсилається `guide_video_opened` з `guide_item_id` нової теми

#### Scenario: Guide video fails to load
- GIVEN сервер повертає помилку або файлу відео немає (404)
- WHEN користувач відкриває відео з меню гайду
- THEN усі клієнти надсилають `guide_video_failed` з `error_code` = `server_error`

#### Scenario: Guide video opened offline
- GIVEN пристрій без мережі, відео не збережене на пристрої
- WHEN користувач відкриває відео гайду
- THEN надсилається `guide_video_failed` з `error_code` = `network_unavailable`

### Requirement: Gallery events
Галерея SHALL надсилати: `gallery_tab_selected` (`tab`: `designs`/`scans`), `gallery_search_performed` (`tab`, `has_results`), `gallery_items_deleted` (`tab`, `count`, `scope`: `selected`/`all`), `design_opened` (`linked_to_scan`), `design_open_failed` (`error_code`), `scan_opened`, `scan_open_failed` (`error_code`).

#### Scenario: User switches to scans tab
- GIVEN користувач у галереї на вкладці дизайнів
- WHEN він обирає вкладку сканів
- THEN надсилається `gallery_tab_selected` з `tab` = `scans`

#### Scenario: Saved design or scan cannot be opened
- GIVEN файл збереженого дизайну або скану пошкоджено
- WHEN користувач відкриває його
- THEN надсилається `design_open_failed` або `scan_open_failed` з `error_code` = `file_corrupted`

#### Scenario: Items deleted offline
- GIVEN пристрій без мережі
- WHEN користувач видаляє всі скани
- THEN `gallery_items_deleted` з `tab` = `scans` і `scope` = `all` доставляється пізніше

### Requirement: Room scan events
Сканування SHALL надсилати `scan_started`, `scan_completed` (`duration_sec`, `wall_count`, `door_count`, `window_count`), `scan_cancelled` (`duration_sec`), `scan_failed` (`error_code`), `scan_saved` і `scan_save_failed` (`error_code`). Кожна подія містить `scan_mode`: `automatic` (автоматичне сканування; на Android — лише якщо його затвердить ADR-006) або `guided` (кероване сканування за кутами на Android).

#### Scenario: Automatic scan on iOS
- GIVEN iPhone з LiDAR
- WHEN користувач завершує сканування кімнати
- THEN надсилаються `scan_started` і `scan_completed` з `scan_mode` = `automatic` і кількістю стін, дверей і вікон

#### Scenario: Guided scan on Android
- GIVEN Android-пристрій з підтримкою AR
- WHEN користувач позначає кути кімнати і замикає контур
- THEN надсилаються `scan_started` і `scan_completed` з `scan_mode` = `guided`

#### Scenario: Scan fails
- GIVEN трекінг AR втрачено і не відновлено, або побудувати план зі скану не вдалося
- WHEN сканування завершується помилкою
- THEN надсилається `scan_failed` з `error_code` = `tracking_lost` чи `scan_processing_failed` відповідно

#### Scenario: Scan interrupted
- GIVEN сканування триває
- WHEN застосунок іде у фон або сесію AR перериває система (дзвінок, інший застосунок забрав камеру), і сканування переривається без відновлення (`room-scan` «Scan interruption»)
- THEN надсилається `scan_failed` з `error_code` = `scan_interrupted`

#### Scenario: Scan cannot be saved
- GIVEN на пристрої немає вільного місця
- WHEN користувач зберігає скан
- THEN надсилається `scan_save_failed` з `error_code` = `storage_full`, а `scan_saved` не надсилається

#### Scenario: Scan cancelled by user
- GIVEN сканування триває 40 секунд
- WHEN користувач виходить без збереження
- THEN надсилається `scan_cancelled` з `duration_sec` = 40

#### Scenario: Scan saved offline
- GIVEN пристрій без мережі
- WHEN користувач сканує і зберігає кімнату
- THEN події сканування, зокрема `scan_saved`, доставляються пізніше

### Requirement: Floor plan export events
Експорт плану SHALL надсилати `floor_plan_export_completed` (`format`) після створення файлу і `floor_plan_export_failed` (`format`, `error_code`) у разі помилки. У першому релізі `format` = `pdf`.

#### Scenario: PDF exported
- GIVEN відкрито план відсканованої кімнати
- WHEN користувач експортує план у PDF
- THEN надсилається `floor_plan_export_completed` з `format` = `pdf`

#### Scenario: Export fails for lack of space
- GIVEN на пристрої немає вільного місця
- WHEN користувач експортує план
- THEN надсилається `floor_plan_export_failed` з `error_code` = `storage_full`

#### Scenario: Export offline
- GIVEN пристрій без мережі
- WHEN користувач експортує план у PDF
- THEN експорт працює, а `floor_plan_export_completed` доставляється пізніше

### Requirement: AR session and design events
Застосунок SHALL надсилати: `design_create_started` (`source`: `blank`/`scan`), `ar_session_ready` (`mode`: `new`/`restore`, `duration_sec`), `ar_session_failed` (`mode`, `error_code`), `ar_session_cancelled` (`mode`, `stage`: `starting`/`start_position`/`surroundings_scan`/`restore_position`/`plan_alignment`) при виході до готовності сесії. Для `mode` = `restore` `stage` завжди `restore_position`. Події збереження дизайну — у вимозі «Design save events».

#### Scenario: Design created on a scanned plan
- GIVEN у галереї є збережений скан
- WHEN користувач створює на ньому дизайн і зберігає його з трьома моделями
- THEN надсилаються `design_create_started` з `source` = `scan` і `design_saved` з `model_count` = 3 і `linked_to_scan` = true

#### Scenario: Design restored in AR
- GIVEN збережений дизайн на iOS або Android
- WHEN користувач підтвердив стартову позицію і моделі стали на місця
- THEN надсилається `ar_session_ready` з `mode` = `restore`; параметр способу відновлення додається в каталог разом з автоматичним впізнанням місця (ADR-006)

#### Scenario: AR unavailable on Android
- GIVEN на Android-пристрої немає або не оновлено сервіси AR
- WHEN користувач створює новий дизайн
- THEN надсилається `ar_session_failed` з `error_code` = `ar_services_unavailable`

#### Scenario: AR unsupported on iOS
- GIVEN iOS-пристрій не підтримує потрібний режим AR
- WHEN користувач створює новий дизайн
- THEN надсилається `ar_session_failed` з `error_code` = `unsupported_device`

#### Scenario: Exit before the session is ready
- GIVEN триває сканування оточення нового дизайну
- WHEN користувач натискає Cancel або, на Android, системне «назад»
- THEN надсилається `ar_session_cancelled` з `mode` = `new` і `stage` = `surroundings_scan`, а `ar_session_ready` не надсилається

#### Scenario: Exit while returning to the start position
- GIVEN відкрито збережений дизайн, і користувач повертається на стартову позицію
- WHEN він натискає Cancel до відновлення сесії
- THEN надсилається `ar_session_cancelled` з `mode` = `restore` і `stage` = `restore_position`

#### Scenario: Session fails while editing
- GIVEN AR-сесія готова, користувач розміщує моделі
- WHEN сесія зупиняється з помилкою
- THEN надсилаються `ar_session_failed` з `error_code` = `ar_session_runtime_failed` і нефатальний звіт з тим самим `error_code`

#### Scenario: Session cancelled offline
- GIVEN пристрій без мережі
- WHEN користувач виходить зі старту AR-сесії до готовності
- THEN `ar_session_cancelled` доставляється пізніше

### Requirement: Plan alignment events
Після вирівнювання AR-сесії з планом скану застосунок SHALL надсилати `plan_alignment_completed` з параметрами `mode` (`new`, `restore` або `realign`), `corner_count` (2 або 3) і `within_tolerance` (true або false). Вихід до завершення вирівнювання — `ar_session_cancelled` зі `stage` = `plan_alignment` для нового дизайну і `restore_position` для відновлення, неточне вирівнювання — діалог з `dialog_type` = `alignment_mismatch`.

#### Scenario: Plan aligned for a new design
- GIVEN користувач створює дизайн на плані скану
- WHEN він позначає 2 кути і вирівнювання в межах допуску
- THEN надсилаються `plan_alignment_completed` з `mode` = `new`, `corner_count` = 2, `within_tolerance` = true і `ar_session_ready`

#### Scenario: Alignment outside tolerance accepted
- GIVEN позначені кути не збігаються з планом у межах допуску
- WHEN показано попередження і користувач обирає «Continue Anyway»
- THEN надсилаються `dialog_shown` і `dialog_action` з `dialog_type` = `alignment_mismatch`, `action` = `confirm`, і `plan_alignment_completed` з `within_tolerance` = false

#### Scenario: Exit during plan alignment
- GIVEN триває вирівнювання нового дизайну з планом до готовності сесії
- WHEN користувач натискає Cancel
- THEN надсилається `ar_session_cancelled` з `mode` = `new` і `stage` = `plan_alignment`, а `plan_alignment_completed` не надсилається

#### Scenario: Exit during plan alignment of a restored design
- GIVEN відкрито збережений дизайн на скані, і триває вирівнювання з планом до готовності сесії
- WHEN користувач натискає Cancel
- THEN надсилається `ar_session_cancelled` з `mode` = `restore` і `stage` = `restore_position`, а `plan_alignment_completed` не надсилається

#### Scenario: Re-alignment cancelled
- GIVEN у редакторі триває повторне вирівнювання («Re-align»)
- WHEN користувач натискає Cancel
- THEN сесія триває з попереднім вирівнюванням, а `ar_session_cancelled` і `plan_alignment_completed` не надсилаються

#### Scenario: Re-aligned offline
- GIVEN пристрій без мережі, відкрито привʼязаний дизайн
- WHEN користувач повторно вирівнює сесію з планом
- THEN `plan_alignment_completed` з `mode` = `realign` доставляється пізніше

### Requirement: Design save events
Збереження дизайну SHALL надсилати `design_saved` (`model_count`, `linked_to_scan`, `save_mode`: `new` — новий дизайн, `overwrite` — «Save» відкритого дизайну, `copy` — «Save as Copy»), помилка збереження — `design_save_failed` (`error_code`), відмова від змін — `design_discarded` (`model_count`).

#### Scenario: Open design saved over
- GIVEN відкрито збережений дизайн з двома моделями
- WHEN користувач додає модель і обирає «Save»
- THEN надсилається `design_saved` з `save_mode` = `overwrite` і `model_count` = 3

#### Scenario: Open design saved as a copy
- GIVEN відкрито збережений дизайн
- WHEN користувач обирає «Save as Copy»
- THEN надсилається `design_saved` з `save_mode` = `copy`

#### Scenario: Design save fails
- GIVEN на пристрої немає вільного місця
- WHEN користувач зберігає новий дизайн
- THEN надсилається `design_save_failed` з `error_code` = `storage_full`, а `design_saved` не надсилається

#### Scenario: Design saved offline
- GIVEN пристрій без мережі
- WHEN користувач зберігає новий дизайн
- THEN `design_saved` з `save_mode` = `new` доставляється пізніше

### Requirement: AR tracking hint events
Показ підказки трекінгу в AR-сесії дизайну (екрани `ar_session_setup`, `ar_editor`, `ar_session_restore`) SHALL надсилати `ar_tracking_hint_shown` з `hint`: `find_position`, `slow_down`, `tracking_lost`, `restore_tracking`, `low_light`, `low_features` або `off_grid`. Підказки сканування кімнати (`room_scan`) цієї події не надсилають.

#### Scenario: Low light hint
- GIVEN триває сканування оточення нового дизайну в темному приміщенні
- WHEN трекінг обмежено через нестачу світла
- THEN надсилається `ar_tracking_hint_shown` з `hint` = `low_light`

#### Scenario: Looking away from the scan grid
- GIVEN триває сканування оточення нового дизайну
- WHEN користувач відводить камеру від сітки і застосунок показує підказку повернутися
- THEN надсилається `ar_tracking_hint_shown` з `hint` = `off_grid`

#### Scenario: Hint shown offline
- GIVEN пристрій без мережі
- WHEN показано підказку через брак деталей у кадрі
- THEN `ar_tracking_hint_shown` з `hint` = `low_features` доставляється пізніше

### Requirement: Model catalog events
Каталог SHALL надсилати: `catalog_category_opened` (`category_id`), `catalog_filter_applied` (`category_id`, `tag_count`), `catalog_model_selected` (`model_id`, `category_id`), `catalog_load_failed` (`error_code`), `model_download_failed` (`model_id`, `error_code`). `tag_count` — усі застосовані теги, зокрема тег кімнати, встановлений автоматично. Відкриття категорії `catalog_filter_applied` не надсилає, прибирання групи тегів над сіткою — надсилає.

#### Scenario: Model selected from a filtered category
- GIVEN користувач відкрив категорію кімнати «Kitchen», тож тег «kitchen» застосовано автоматично, і надіслано `catalog_category_opened` без `catalog_filter_applied`
- WHEN він додає у фільтрі тег «leather», застосовує фільтр і обирає модель
- THEN надсилаються `catalog_filter_applied` з `tag_count` = 2 і `catalog_model_selected` з `model_id`

#### Scenario: Tag group removed above the grid
- GIVEN у категорії застосовано теги «kitchen», «black» і «white»
- WHEN користувач прибирає групу «Color» над сіткою
- THEN надсилається `catalog_filter_applied` з `tag_count` = 1

#### Scenario: Filter cleared
- GIVEN у категорії застосовано теги
- WHEN користувач обирає «Clear All», і фільтр застосовано без тегів
- THEN надсилається `catalog_filter_applied` з `tag_count` = 0

#### Scenario: Model file fails to download
- GIVEN сервер повертає помилку на файл моделі
- WHEN користувач обирає модель
- THEN надсилається `model_download_failed` з `model_id` і `error_code` = `server_error`

#### Scenario: Catalog opened offline
- GIVEN пристрій без мережі, каталог не збережений на пристрої
- WHEN користувач відкриває каталог
- THEN надсилається `catalog_load_failed` з `error_code` = `network_unavailable`

### Requirement: Model placement events
Редактор SHALL надсилати `model_placed` (`model_id`, `category_id`), `model_replaced` (`model_id`), `model_deleted` (`model_id`) і `model_placement_cancelled` (`model_id`) у момент, коли дію застосовано до сцени. У `model_replaced` `model_id` — нова модель.

#### Scenario: Model placed
- GIVEN модель обрано в каталозі і знайдено площину
- WHEN користувач ставить модель у сцену
- THEN надсилається `model_placed` з `model_id` і `category_id`

#### Scenario: Model replaced
- GIVEN у сцені вибрано модель
- WHEN користувач замінює її іншою моделлю з каталогу
- THEN надсилається `model_replaced` з `model_id` нової моделі

#### Scenario: Placement does not happen
- GIVEN модель обрано, але файл моделі не завантажився або площину не знайдено
- WHEN користувач намагається поставити модель
- THEN `model_placed` не надсилається; надсилається `model_download_failed` або `ar_tracking_hint_shown` з `hint` = `find_position`

#### Scenario: Placement cancelled
- GIVEN модель обрано, але ще не поставлено
- WHEN користувач скасовує вставку
- THEN надсилається `model_placement_cancelled`

#### Scenario: Cached model placed offline
- GIVEN пристрій без мережі, файл моделі вже є на пристрої
- WHEN користувач ставить модель
- THEN `model_placed` доставляється пізніше

### Requirement: Media capture events
Застосунок SHALL надсилати: `screenshot_taken`, `screenshot_failed` (`error_code`), `video_recording_started`, `video_recording_failed` (`error_code`: `storage_full`/`recording_unavailable`/`unknown`), якщо запис не вдалося почати, `video_recording_stopped` (`duration_sec`, `reason`: `user`/`duration_limit`/`interrupted`/`storage_full`), `video_saved`, `video_save_failed` (`error_code`), `video_shared`.

#### Scenario: Video recorded and saved
- GIVEN користувач у редакторі AR
- WHEN він записує 15 секунд відео і зберігає його в галерею пристрою
- THEN надсилаються `video_recording_started`, `video_recording_stopped` з `duration_sec` = 15 і `reason` = `user`, і `video_saved`

#### Scenario: Recording stopped by the app
- GIVEN триває запис відео
- WHEN запис досягає ліміту тривалості, переривається (будь-яке переривання за media-capture «Recording interruption»: дзвінок, фон, блокування екрана, збій AR-сесії) або закінчується місце
- THEN надсилається `video_recording_stopped` з `reason` = `duration_limit`, `interrupted` чи `storage_full` відповідно

#### Scenario: Recording stopped by an AR session failure
- GIVEN триває запис відео в редакторі AR
- WHEN AR-сесія зупиняється з помилкою
- THEN надсилаються `video_recording_stopped` з `reason` = `interrupted` і `ar_session_failed` з `error_code` = `ar_session_runtime_failed`

#### Scenario: Recording cannot start
- GIVEN на пристрої немає вільного місця або запис недоступний
- WHEN користувач починає запис відео
- THEN надсилається `video_recording_failed` з `error_code` = `storage_full` чи `recording_unavailable`, а `video_recording_started` не надсилається

#### Scenario: Video shared on iOS
- GIVEN на iOS відкрито системне меню «Share» для відео
- WHEN користувач завершує надсилання в обраний застосунок
- THEN надсилається `video_shared`; якщо меню закрито без надсилання, подія не надсилається

#### Scenario: Video shared on Android
- GIVEN на Android відкрито системний вибір застосунку для відео
- WHEN користувач обирає застосунок-отримувач
- THEN надсилається `video_shared`

#### Scenario: Video cannot be saved
- GIVEN доступ до галереї заборонено
- WHEN користувач зберігає відео
- THEN надсилається `video_save_failed` з `error_code` = `permission_denied`

#### Scenario: Screenshot offline
- GIVEN пристрій без мережі
- WHEN користувач робить знімок сцени
- THEN `screenshot_taken` доставляється пізніше

### Requirement: Permission events
Застосунок SHALL надсилати `permission_requested` (`permission`: `camera` або `photo_library` — лише додавання медіа в галерею) при показі системного запиту, `permission_result` (`permission`, `result`: `granted`, `denied`, `permanently_denied`, `restricted`) після відповіді і `permission_settings_opened` (`permission`) при переході в налаштування ОС. Одноразовий дозвіл Android («Only this time») — `granted`; системний запит, закритий без вибору, — `denied`.

#### Scenario: Camera permission granted
- GIVEN дозвіл на камеру ще не запитувався
- WHEN користувач натискає «Continue» на екрані-поясненні і дозволяє доступ
- THEN надсилаються `permission_requested` і `permission_result` з `permission` = `camera` і `result` = `granted`

#### Scenario: Add-to-gallery access on iOS
- GIVEN iOS і перший запит права додавати медіа в галерею
- WHEN користувач дозволяє або забороняє доступ
- THEN надсилається `permission_result` з `permission` = `photo_library` і `result` = `granted` чи `denied`

#### Scenario: One-time camera access on Android
- GIVEN Android і системний запит доступу до камери
- WHEN користувач обирає «Only this time»
- THEN надсилається `permission_result` з `result` = `granted`

#### Scenario: Camera permanently denied on Android
- GIVEN на Android користувач раніше відмовив і заборонив повторні запити
- WHEN застосунок перевіряє дозвіл і користувач переходить у налаштування
- THEN надсилаються `permission_result` з `result` = `permanently_denied` і `permission_settings_opened`

#### Scenario: Saving media on Android without photo permission
- GIVEN Android-версія, де збереження медіа в галерею не потребує дозволу
- WHEN користувач зберігає відео
- THEN `permission_requested` для `photo_library` не надсилається

#### Scenario: Permission answered offline
- GIVEN пристрій без мережі
- WHEN користувач відповідає на системний запит
- THEN `permission_result` доставляється пізніше, запит дозволу працює як звичайно

### Requirement: Connectivity and engagement events
Застосунок SHALL надсилати `connection_lost` (`screen_name`) при показі банера втрати зʼєднання, `connection_restored` (`offline_duration_sec`) при показі банера відновлення, `offline_state_shown` (`screen_name`) при стані без мережі на екрані, `offline_content_reloaded` (`screen_name`) після перезавантаження вмісту і `review_prompt_requested`, коли застосунок просить ОС показати запит оцінки.

#### Scenario: Catalog recovers after reconnection
- GIVEN каталог показує стан без мережі після втрати зʼєднання на 30 секунд
- WHEN зʼєднання відновлюється і вміст перезавантажено
- THEN надсилаються `connection_lost`, `offline_state_shown`, `connection_restored` з `offline_duration_sec` = 30 і `offline_content_reloaded` з `screen_name` = `model_catalog`

#### Scenario: Short drop without banner
- GIVEN зʼєднання зникло на 1 секунду, і банер не показано (можливість `connectivity`)
- WHEN зʼєднання повертається
- THEN `connection_lost` і `connection_restored` не надсилаються

#### Scenario: Reload fails after reconnection
- GIVEN мережа відновилася, але сервер повернув помилку
- WHEN екран перезавантажує вміст
- THEN `offline_content_reloaded` не надсилається; надсилається, наприклад, `catalog_load_failed` з `error_code` = `server_error`

#### Scenario: Review prompt requested offline
- GIVEN пристрій без мережі і умови запиту оцінки виконано
- WHEN застосунок просить ОС показати запит оцінки
- THEN `review_prompt_requested` надсилається незалежно від того, чи ОС показала запит, і доставляється пізніше

### Requirement: Crash reporting
За згоди застосунок SHALL надсилати звіт про кожен фатальний збій з читабельним стеком, версією застосунку, ОС, моделлю пристрою, `client_stack` і останніми `screen_name`. Без згоди звіти MUST NOT зберігатися; єдиний виняток — збій у тому самому процесі після відкликання згоди. Ненадісланий звіт MUST доставлятися при наступному запуску з мережею.

#### Scenario: Native crash on Android
- GIVEN нативний Android-клієнт або AR-модуль падає
- WHEN користувач знову запускає застосунок з мережею
- THEN звіт з читабельним стеком і останнім `screen_name` доставлено

#### Scenario: Uncaught Dart error in Flutter
- GIVEN у Flutter-клієнті виникає неперехоплена помилка Dart
- WHEN помилку зафіксовано
- THEN надсилається звіт зі стеком Dart і `client_stack` = `flutter`

#### Scenario: Crash on iOS
- GIVEN Flutter-клієнт на iOS падає в нативному коді AR
- WHEN користувач знову запускає застосунок
- THEN звіт містить символізований стек, а не лише адреси

#### Scenario: Crash without consent
- GIVEN користувач не дав згоди
- WHEN застосунок падає
- THEN звіт не зберігається і не надсилається

#### Scenario: Crash right after consent is withdrawn
- GIVEN користувач відкликав згоду, і застосунок ще працює в тому самому процесі
- WHEN застосунок падає
- THEN звіт може лишитися на пристрої, але ніколи не надсилається, зокрема якщо згоду потім надано знову
- AND наступний запуск застосунку його видаляє

#### Scenario: Crash while offline
- GIVEN пристрій без мережі
- WHEN застосунок падає і запускається знову все ще без мережі
- THEN звіт зберігається на пристрої і доставляється після появи мережі

### Requirement: Non-fatal error reporting
Помилки критичних сценаріїв (сканування, збереження й відкриття дизайну чи скану, експорт, завантаження моделі, AR-сесія) SHALL надсилатися як нефатальні звіти з типом помилки, тим самим `error_code`, що й подія, і стеком, але MUST NOT містити повідомлень винятків. Звіт про модель, яку не вдалося показати, може містити її `model_id` і версію. Скасування і `error_code` `network_unavailable`, `timeout`, `permission_denied`, `storage_full`, `scan_interrupted` нефатальних звітів не створюють.

#### Scenario: Design save fails
- GIVEN запис файлу дизайну завершився помилкою `file_corrupted`
- WHEN користувач зберігає дизайн
- THEN надсилаються `design_save_failed` і нефатальний звіт з тим самим `error_code` і стеком, без повідомлення винятку

#### Scenario: Model cannot be shown in the scene
- GIVEN редактор не може показати в сцені модель, передану з каталогу
- WHEN формується нефатальний звіт
- THEN він може містити `model_id` і версію моделі, але не містить повідомлення винятку, шляхів до файлів і URL

#### Scenario: Expected situations are not errors
- GIVEN користувач скасовує сканування або каталог не завантажився без мережі
- WHEN сценарій завершується
- THEN нефатальний звіт не надсилається, лише подія `scan_cancelled` чи `catalog_load_failed`

#### Scenario: Non-fatal error offline
- GIVEN пристрій без мережі
- WHEN збереження скану не вдається з `error_code` = `unknown`
- THEN надсилається `scan_save_failed`, а нефатальний звіт зберігається і доставляється після появи мережі
