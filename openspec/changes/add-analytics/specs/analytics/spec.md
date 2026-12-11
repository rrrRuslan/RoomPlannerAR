## ADDED Requirements

### Requirement: Consent before data collection
Застосунок MUST NOT надсилати події аналітики й звіти про збої, доки користувач явно не дав згоду. Запит згоди SHALL показуватися під час першого запуску до онбордингу, з двома рівноцінними діями: дозволити або не дозволяти. Рішення зберігається на пристрої й діє для аналітики і звітів про збої.

#### Scenario: User grants consent on first launch
- GIVEN застосунок запущено вперше
- WHEN користувач обирає «Дозволити» на екрані згоди
- THEN збір аналітики і звітів про збої вмикається
- AND першою подією надсилається `screen_view` з `screen_name` = `onboarding`

#### Scenario: User declines consent
- GIVEN застосунок запущено вперше
- WHEN користувач обирає «Не дозволяти»
- THEN жодна подія і жоден звіт про збій не надсилаються і не накопичуються для надсилання
- AND усі функції застосунку працюють так само, як за наявності згоди

#### Scenario: App closed before answering
- GIVEN екран згоди показано, але користувач не відповів
- WHEN застосунок закрито або він упав
- THEN нічого не надіслано, а при наступному запуску екран згоди показується знову

#### Scenario: Consent asked while offline
- GIVEN пристрій без мережі під час першого запуску
- WHEN користувач відповідає на запит згоди
- THEN рішення зберігається на пристрої без мережі і застосовується одразу

### Requirement: Consent can be changed later
Користувач SHALL мати змогу будь-коли змінити рішення щодо збору в розділі конфіденційності застосунку. Відкликання згоди MUST припиняти збір одразу і видаляти з пристрою ще не надіслані події та звіти.

#### Scenario: User revokes consent
- GIVEN згоду надано і в буфері є ненадіслані події
- WHEN користувач вимикає збір у розділі конфіденційності
- THEN нові події і звіти про збої не збираються
- AND ненадіслані події та звіти видаляються з пристрою

#### Scenario: User grants consent after declining
- GIVEN користувач раніше відмовився
- WHEN він вмикає збір у розділі конфіденційності
- THEN збір починається з наступної дії, події з періоду без згоди не відтворюються

#### Scenario: Consent setting cannot be stored
- GIVEN збереження налаштування на пристрої завершилося помилкою
- WHEN користувач змінює рішення
- THEN застосунок показує повідомлення про помилку, а діючим лишається попереднє рішення, і збір у стані «вимкнено», якщо попереднє рішення невідоме

#### Scenario: Consent revoked while offline
- GIVEN пристрій без мережі і в буфері є ненадіслані події
- WHEN користувач відкликає згоду
- THEN буфер очищається одразу, і після появи мережі нічого не надсилається

### Requirement: No personal data in analytics and crash reports
Події, властивості користувача і звіти про збої MUST NOT містити персональних даних: введених користувачем текстів (назви дизайнів і сканів, пошукові запити), фото, відео, геометрії кімнати, геолокації, контактів, ідентифікатора користувача. Ідентифікатори моделей і категорій каталогу дозволені.

#### Scenario: Saved scan name is not sent
- GIVEN користувач зберігає скан з назвою «Спальня Івана»
- WHEN надсилається подія `scan_saved`
- THEN подія не містить назви скану чи її частини

#### Scenario: Search query is not sent
- GIVEN користувач шукає в галереї текст «кухня мами»
- WHEN надсилається `gallery_search_performed`
- THEN подія містить лише `tab` і `has_results`, без тексту запиту

#### Scenario: Parameter outside the catalog is dropped
- GIVEN код намагається додати до події параметр, якого немає в каталозі для цієї події
- WHEN подія надсилається
- THEN параметр відкидається, а подія надсилається лише з параметрами з каталогу

#### Scenario: Crash report contains no user content
- GIVEN застосунок упав на екрані збереження дизайну з введеною назвою
- WHEN формується звіт про збій
- THEN звіт містить стек, версію застосунку, ОС, модель пристрою і `screen_name`, але не містить назви дизайну

### Requirement: No advertising identifier and no tracking
Застосунок MUST NOT читати рекламний ідентифікатор пристрою, обʼєднувати дані з даними інших застосунків чи передавати їх рекламним мережам. Тому системний запит дозволу на відстеження не показується.

#### Scenario: iOS without tracking prompt
- GIVEN застосунок встановлено на iOS
- WHEN користувач проходить перший запуск і надає згоду на аналітику
- THEN системний запит дозволу на відстеження (ATT) не показується
- AND рекламний ідентифікатор не зчитується і не надсилається

#### Scenario: Android without advertising ID
- GIVEN застосунок встановлено на Android (нативний або Flutter)
- WHEN збір аналітики увімкнено
- THEN рекламний ідентифікатор Android не зчитується, а застосунок не запитує дозволу на нього

#### Scenario: Tracking limited at OS level
- GIVEN користувач заборонив відстеження або скинув рекламний ідентифікатор у налаштуваннях ОС
- WHEN користувач надав згоду на аналітику в застосунку
- THEN аналітика працює так само, бо від рекламного ідентифікатора не залежить

### Requirement: Event naming
Назви подій, параметрів і їхні значення SHALL бути англійською в snake_case і братися лише з каталогу цієї специфікації. Нативний Android-клієнт і Flutter-клієнт MUST надсилати для того самого сценарію однакові подію і параметри. Подія, якої немає в каталозі, MUST NOT надсилатися.

#### Scenario: Names do not depend on UI language
- GIVEN мова інтерфейсу українська
- WHEN користувач відкриває каталог моделей
- THEN надсилається `screen_view` з `screen_name` = `model_catalog`, а не перекладена назва

#### Scenario: Same event from native and Flutter clients
- GIVEN той самий сценарій виконано в нативному Android-клієнті і у Flutter-клієнті на Android
- WHEN надсилається `scan_completed`
- THEN назва і набір параметрів однакові, а клієнти розрізняються лише властивістю `client_stack`

#### Scenario: Event outside the catalog is not sent
- GIVEN код намагається надіслати подію, якої немає в каталозі
- WHEN подія обробляється
- THEN вона не надсилається, а в debug-збірці про це зʼявляється попередження в журналі

#### Scenario: Event names offline
- GIVEN пристрій без мережі
- WHEN користувач виконує будь-який сценарій з подіями
- THEN збережені на пристрої події мають ті самі назви й параметри, що й надіслані з мережею

### Requirement: Common user properties
Застосунок SHALL встановлювати властивості користувача: `client_stack` (`native`, `flutter`), `app_language` (код мови інтерфейсу), `ar_supported` (true/false) і `scan_supported` (true/false), і оновлювати їх при зміні.

#### Scenario: Properties set on first event
- GIVEN Flutter-клієнт на iPhone з LiDAR і українською мовою інтерфейсу
- WHEN надсилається перша подія після згоди
- THEN властивості: `client_stack` = `flutter`, `app_language` = `uk`, `ar_supported` = true, `scan_supported` = true

#### Scenario: Scanning not supported
- GIVEN iPhone без LiDAR, на якому режим сканів прихований
- WHEN надсилається перша подія після згоди
- THEN `scan_supported` = false

#### Scenario: Properties set without network
- GIVEN пристрій без мережі
- WHEN користувач змінює мову інтерфейсу
- THEN `app_language` оновлюється локально і доставляється разом з наступними подіями після появи мережі

### Requirement: Error codes from a fixed list
Параметр `error_code` SHALL мати лише значення: `network_unavailable`, `timeout`, `server_error`, `not_found`, `storage_full`, `permission_denied`, `file_corrupted`, `unsupported_device`, `tracking_lost`, `ar_services_unavailable`, `camera_unavailable`, `unknown`. Текст системних повідомлень про помилки MUST NOT надсилатися.

#### Scenario: Known error is mapped
- GIVEN запит файлу моделі завершився таймаутом
- WHEN надсилається `model_download_failed`
- THEN `error_code` = `timeout`

#### Scenario: Unknown error is mapped to a catalog value
- GIVEN сценарій завершився помилкою, якої немає в переліку
- WHEN надсилається подія помилки
- THEN `error_code` = `unknown`, а текст системного повідомлення не надсилається

#### Scenario: Missing network is reported as such
- GIVEN пристрій без мережі
- WHEN не вдається завантажити каталог
- THEN `error_code` = `network_unavailable`, а не `server_error` чи `unknown`

### Requirement: Event delivery without network
Події, записані без мережі, SHALL зберігатися на пристрої й доставлятися після відновлення зʼєднання. Збій доставки MUST NOT блокувати інтерфейс чи показувати користувачу помилку.

#### Scenario: Events recorded offline are delivered later
- GIVEN згоду надано, пристрій без мережі
- WHEN користувач сканує кімнату і зберігає скан
- THEN `scan_started`, `scan_completed` і `scan_saved` зберігаються на пристрої
- AND після відновлення мережі доставляються з часом, коли дія відбулася

#### Scenario: Analytics service unavailable
- GIVEN мережа є, але сервіс аналітики не відповідає
- WHEN застосунок намагається доставити події
- THEN користувач не бачить помилки, інтерфейс не гальмує, доставка повторюється пізніше

#### Scenario: App closed with undelivered events
- GIVEN у буфері є ненадіслані події
- WHEN застосунок закрито і запущено знову з мережею
- THEN події з попереднього запуску доставляються

### Requirement: Non-production builds are isolated
Debug-збірки, збірки для тестерів і автотести MUST NOT надсилати події і звіти про збої в продакшн-дані аналітики.

#### Scenario: Debug build does not pollute production
- GIVEN розробник запускає debug-збірку і надає згоду
- WHEN він проходить сценарій сканування
- THEN події не потрапляють у продакшн-звіти аналітики

#### Scenario: Automated tests do not send events
- GIVEN UI-тести запускаються в CI
- WHEN тест проходить сценарій з подіями
- THEN події не надсилаються в продакшн-дані, а тест може перевірити їхні назви й параметри локально

#### Scenario: Tester build offline
- GIVEN збірка для тестерів без мережі
- WHEN мережа зʼявляється
- THEN накопичені події не доставляються в продакшн-дані

### Requirement: Screen view events
Кожен показ екрана SHALL надсилати `screen_view` з `screen_name`: `splash`, `consent`, `onboarding`, `gallery`, `user_guide`, `user_guide_video`, `privacy_settings`, `room_scan`, `floor_plan`, `ar_session_setup`, `ar_session_restore`, `ar_editor`, `model_catalog`, `model_category`, `model_filter`, `video_preview`. Повернення на екран з іншого екрана чи з фону — новий показ.

#### Scenario: Screen opened
- GIVEN згоду надано
- WHEN користувач відкриває план кімнати зі скану
- THEN надсилається одна подія `screen_view` з `screen_name` = `floor_plan`

#### Scenario: Screen opened in error state
- GIVEN каталог моделей не завантажився через помилку сервера
- WHEN показано екран каталогу зі станом помилки
- THEN надсилається `screen_view` з `screen_name` = `model_catalog` і окремо `catalog_load_failed`

#### Scenario: Screen opened offline
- GIVEN пристрій без мережі
- WHEN користувач відкриває галерею
- THEN `screen_view` з `screen_name` = `gallery` зберігається і доставляється пізніше

### Requirement: Dialog events
Показ діалогу SHALL надсилати `dialog_shown` з `dialog_type`, а відповідь — `dialog_action` з `dialog_type` і `action` (`confirm`, `cancel`, `dismiss`). Значення `dialog_type`: `save_scan`, `save_design`, `discard_changes`, `delete_item`, `delete_all`, `permission_required`, `update_optional`, `update_required`.

#### Scenario: User confirms deletion
- GIVEN користувач обрав дизайн для видалення
- WHEN він підтверджує видалення в діалозі
- THEN надсилаються `dialog_shown` з `dialog_type` = `delete_item` і `dialog_action` з `action` = `confirm`

#### Scenario: Dialog dismissed without answer
- GIVEN показано діалог необовʼязкового оновлення
- WHEN користувач закриває його жестом або кнопкою «Назад»
- THEN надсилається `dialog_action` з `dialog_type` = `update_optional` і `action` = `dismiss`

#### Scenario: Dialog shown offline
- GIVEN пристрій без мережі
- WHEN показано діалог збереження скану
- THEN `dialog_shown` з `dialog_type` = `save_scan` доставляється після появи мережі

### Requirement: Onboarding and user guide events
Застосунок SHALL надсилати `onboarding_completed` після завершення онбордингу, `guide_video_opened` (`guide_item_id`, `section`: `designs`/`scans`, `source`: `onboarding`/`guide`) при відкритті відео гайду і `guide_video_failed` (`guide_item_id`, `error_code`), якщо відео не відтворилося.

#### Scenario: Onboarding finished
- GIVEN користувач на першому запуску відкрив перше відео гайду з онбордингу
- WHEN він завершує онбординг
- THEN надсилаються `guide_video_opened` з `source` = `onboarding` і `onboarding_completed`

#### Scenario: Guide video fails to load
- GIVEN сервер не віддає файл відео
- WHEN користувач відкриває відео з меню гайду
- THEN надсилається `guide_video_failed` з `error_code` = `server_error`

#### Scenario: Guide video opened offline
- GIVEN пристрій без мережі і відео не збережене на пристрої
- WHEN користувач відкриває відео гайду
- THEN надсилається `guide_video_failed` з `error_code` = `network_unavailable`, доставка після появи мережі

### Requirement: Gallery events
Галерея SHALL надсилати: `gallery_tab_selected` (`tab`: `designs`/`scans`), `gallery_search_performed` (`tab`, `has_results`), `gallery_items_deleted` (`tab`, `count`, `scope`: `selected`/`all`), `design_opened` (`linked_to_scan`), `design_open_failed` (`error_code`), `scan_opened`.

#### Scenario: User switches to scans tab
- GIVEN користувач у галереї на вкладці дизайнів
- WHEN він обирає вкладку сканів
- THEN надсилається `gallery_tab_selected` з `tab` = `scans`

#### Scenario: Saved design cannot be opened
- GIVEN файл збереженого дизайну пошкоджено
- WHEN користувач відкриває дизайн
- THEN надсилається `design_open_failed` з `error_code` = `file_corrupted`

#### Scenario: Items deleted offline
- GIVEN пристрій без мережі
- WHEN користувач видаляє всі скани
- THEN `gallery_items_deleted` з `tab` = `scans`, кількістю і `scope` = `all` доставляється пізніше

### Requirement: Room scan events
Сканування SHALL надсилати `scan_started`, `scan_completed` (`duration_sec`, `wall_count`, `door_count`, `window_count`), `scan_cancelled` (`duration_sec`), `scan_failed` (`error_code`) і `scan_saved`. Кожна подія містить `scan_mode`: `automatic` або `guided_corners`.

#### Scenario: Automatic scan on iOS
- GIVEN iPhone або iPad з LiDAR
- WHEN користувач завершує сканування кімнати
- THEN надсилаються `scan_started` і `scan_completed` з `scan_mode` = `automatic` і кількістю стін, дверей і вікон

#### Scenario: Guided corner scan on Android
- GIVEN Android-пристрій з підтримкою AR без автоматичного режиму
- WHEN користувач позначає всі кути і замикає контур
- THEN надсилаються `scan_started` і `scan_completed` з `scan_mode` = `guided_corners`

#### Scenario: Scan fails
- GIVEN трекінг AR втрачено і не відновлено
- WHEN сканування переривається
- THEN надсилається `scan_failed` з `error_code` = `tracking_lost`

#### Scenario: Scan cancelled by user
- GIVEN сканування триває 40 секунд
- WHEN користувач виходить зі сканування без збереження
- THEN надсилається `scan_cancelled` з `duration_sec` = 40

#### Scenario: Scan offline
- GIVEN пристрій без мережі
- WHEN користувач сканує і зберігає кімнату
- THEN події сканування доставляються після появи мережі

### Requirement: Floor plan export events
Експорт плану SHALL надсилати `floor_plan_export_completed` (`format`) після створення файлу і `floor_plan_export_failed` (`format`, `error_code`) у разі помилки. У першому релізі `format` = `pdf`.

#### Scenario: PDF exported
- GIVEN відкрито план відсканованої кімнати
- WHEN користувач експортує план у PDF і файл створено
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
Застосунок SHALL надсилати: `design_create_started` (`source`: `blank`/`scan`), `ar_session_ready` (`mode`: `new`/`restore`, `duration_sec`), `ar_session_failed` (`mode`, `error_code`), `ar_tracking_hint_shown` (`hint`: `find_position`, `slow_down`, `tracking_lost`, `restore_tracking`), `design_saved` (`model_count`, `linked_to_scan`), `design_save_failed` (`error_code`), `design_discarded` (`model_count`).

#### Scenario: Design created on a scanned plan
- GIVEN у галереї є збережений скан
- WHEN користувач створює дизайн на основі скану і зберігає його з трьома моделями
- THEN надсилаються `design_create_started` з `source` = `scan` і `design_saved` з `model_count` = 3 і `linked_to_scan` = true

#### Scenario: Design restored on iOS
- GIVEN збережений дизайн на iOS
- WHEN AR-сесію відновлено і моделі стали на місця
- THEN надсилається `ar_session_ready` з `mode` = `restore`

#### Scenario: Design restored on Android by plan anchoring
- GIVEN збережений дизайн, привʼязаний до скану, на Android
- WHEN користувач позначає кути кімнати і моделі стають на місця
- THEN надсилається `ar_session_ready` з `mode` = `restore`

#### Scenario: AR unavailable on Android
- GIVEN на Android-пристрої немає або не оновлено сервіси AR
- WHEN користувач створює новий дизайн
- THEN надсилається `ar_session_failed` з `error_code` = `ar_services_unavailable`

#### Scenario: AR unsupported on iOS
- GIVEN iOS-пристрій не підтримує потрібний режим AR
- WHEN користувач створює новий дизайн
- THEN надсилається `ar_session_failed` з `error_code` = `unsupported_device`

#### Scenario: Design saved offline
- GIVEN пристрій без мережі
- WHEN користувач зберігає дизайн
- THEN `design_saved` доставляється після появи мережі

### Requirement: Model catalog events
Каталог SHALL надсилати: `catalog_category_opened` (`category_id`), `catalog_filter_applied` (`category_id`, `tag_count`), `catalog_model_selected` (`model_id`, `category_id`), `catalog_load_failed` (`error_code`) і `model_download_failed` (`model_id`, `error_code`).

#### Scenario: Model selected from a filtered category
- GIVEN користувач відкрив категорію і застосував два теги
- WHEN він обирає модель
- THEN надсилаються `catalog_category_opened`, `catalog_filter_applied` з `tag_count` = 2 і `catalog_model_selected` з `model_id`

#### Scenario: Model file fails to download
- GIVEN сервер повертає помилку на файл моделі
- WHEN користувач обирає модель
- THEN надсилається `model_download_failed` з `model_id` і `error_code` = `server_error`

#### Scenario: Catalog opened offline
- GIVEN пристрій без мережі і каталог не збережений на пристрої
- WHEN користувач відкриває каталог
- THEN надсилається `catalog_load_failed` з `error_code` = `network_unavailable`, доставка після появи мережі

### Requirement: Model placement events
Редактор SHALL надсилати `model_placed` (`model_id`, `category_id`), `model_replaced` (`model_id`), `model_deleted` (`model_id`) і `model_placement_cancelled` (`model_id`) у момент, коли дію застосовано до сцени.

#### Scenario: Model placed
- GIVEN модель обрано в каталозі і знайдено площину
- WHEN користувач ставить модель у сцену
- THEN надсилається `model_placed` з `model_id` і `category_id`

#### Scenario: Placement cancelled
- GIVEN модель обрано, але ще не поставлено
- WHEN користувач скасовує вставку
- THEN надсилається `model_placement_cancelled`, а `model_placed` не надсилається

#### Scenario: Cached model placed offline
- GIVEN пристрій без мережі, файл моделі вже є на пристрої
- WHEN користувач ставить модель
- THEN `model_placed` доставляється після появи мережі

### Requirement: Media capture events
Застосунок SHALL надсилати: `screenshot_taken`, `screenshot_failed` (`error_code`), `video_recording_started`, `video_recording_stopped` (`duration_sec`), `video_saved`, `video_save_failed` (`error_code`) і `video_shared`.

#### Scenario: Video recorded and saved
- GIVEN користувач у редакторі AR
- WHEN він записує 15 секунд відео і зберігає його в галерею пристрою
- THEN надсилаються `video_recording_started`, `video_recording_stopped` з `duration_sec` = 15 і `video_saved`

#### Scenario: Video shared on iOS
- GIVEN на iOS відкрито системне меню «Поділитися» для відео
- WHEN користувач завершує надсилання в обраний застосунок
- THEN надсилається `video_shared`; якщо користувач закрив меню без надсилання, подія не надсилається

#### Scenario: Video shared on Android
- GIVEN на Android відкрито системний вибір застосунку для відео
- WHEN користувач обирає застосунок-отримувач
- THEN надсилається `video_shared`, бо Android не повідомляє, чи надсилання завершено

#### Scenario: Video cannot be saved
- GIVEN доступ до галереї заборонено
- WHEN користувач зберігає відео
- THEN надсилається `video_save_failed` з `error_code` = `permission_denied`

#### Scenario: Screenshot offline
- GIVEN пристрій без мережі
- WHEN користувач робить знімок сцени
- THEN `screenshot_taken` доставляється після появи мережі

### Requirement: Permission events
Застосунок SHALL надсилати `permission_requested` (`permission`: `camera`/`photo_library`) перед системним запитом, `permission_result` (`permission`, `result`: `granted`, `limited`, `denied`, `permanently_denied`, `restricted`) після відповіді і `permission_settings_opened` (`permission`) при переході в налаштування ОС.

#### Scenario: Camera permission granted
- GIVEN дозвіл на камеру ще не запитувався
- WHEN користувач дозволяє доступ у системному запиті
- THEN надсилаються `permission_requested` і `permission_result` з `permission` = `camera` і `result` = `granted`

#### Scenario: Limited photo access on iOS
- GIVEN iOS і запит доступу до фото
- WHEN користувач дозволяє доступ лише до вибраних фото
- THEN надсилається `permission_result` з `permission` = `photo_library` і `result` = `limited`

#### Scenario: Saving media on Android without photo permission
- GIVEN Android-версія, на якій збереження медіа в галерею не потребує дозволу
- WHEN користувач зберігає відео
- THEN `permission_requested` для `photo_library` не надсилається

#### Scenario: Camera permanently denied on Android
- GIVEN на Android користувач раніше відмовив і заборонив повторні запити
- WHEN застосунок перевіряє дозвіл на камеру
- THEN надсилається `permission_result` з `result` = `permanently_denied`, а після переходу в налаштування — `permission_settings_opened`

#### Scenario: Permission answered offline
- GIVEN пристрій без мережі
- WHEN користувач відповідає на системний запит
- THEN `permission_result` доставляється після появи мережі

### Requirement: Connectivity and engagement events
Застосунок SHALL надсилати `offline_state_shown` (`screen_name`), коли екран показує стан без мережі, `offline_content_reloaded` (`screen_name`), коли після відновлення мережі вміст перезавантажено, і `review_prompt_requested`, коли застосунок просить ОС показати запит оцінки.

#### Scenario: Catalog recovers after reconnection
- GIVEN каталог показує стан без мережі
- WHEN мережа відновлюється і вміст перезавантажено
- THEN надсилаються `offline_state_shown` і `offline_content_reloaded` з `screen_name` = `model_catalog`

#### Scenario: Reload fails after reconnection
- GIVEN мережа відновилася, але сервер повернув помилку
- WHEN екран намагається перезавантажити вміст
- THEN `offline_content_reloaded` не надсилається, натомість подія помилки відповідної можливості, напр. `catalog_load_failed` з `error_code` = `server_error`

#### Scenario: Review prompt requested offline
- GIVEN пристрій без мережі і умови запиту оцінки виконано
- WHEN застосунок просить ОС показати запит оцінки
- THEN `review_prompt_requested` надсилається незалежно від того, чи ОС показала запит, доставка після появи мережі

### Requirement: Crash reporting
За згоди застосунок SHALL надсилати звіт про кожен фатальний збій з читабельним стеком, версією застосунку, ОС, моделлю пристрою, `client_stack` і останніми `screen_name`. Звіт, який не вдалося надіслати, MUST бути доставлений при наступному запуску з мережею.

#### Scenario: Native crash on Android
- GIVEN нативний Android-клієнт або AR-модуль падає
- WHEN користувач знову запускає застосунок з мережею
- THEN звіт про збій з читабельним стеком і останнім `screen_name` доставлено

#### Scenario: Uncaught Dart error in Flutter
- GIVEN у Flutter-клієнті виникає неперехоплена помилка Dart, що завершує сценарій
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

#### Scenario: Crash while offline
- GIVEN пристрій без мережі
- WHEN застосунок падає і запускається знову все ще без мережі
- THEN звіт зберігається на пристрої і доставляється після появи мережі

### Requirement: Non-fatal error reporting
Помилки критичних сценаріїв (сканування, збереження і відкриття дизайну чи скану, експорт, завантаження моделі, AR-сесія) SHALL надсилатися як нефатальні звіти з тим самим `error_code`, що й відповідна подія, без персональних даних.

#### Scenario: Design save fails
- GIVEN запис файлу дизайну завершився помилкою
- WHEN користувач зберігає дизайн
- THEN надсилаються `design_save_failed` і нефатальний звіт з тим самим `error_code` і стеком

#### Scenario: Expected user cancellation is not an error
- GIVEN користувач скасовує сканування
- WHEN сканування завершується
- THEN нефатальний звіт не надсилається, лише `scan_cancelled`

#### Scenario: Non-fatal error offline
- GIVEN пристрій без мережі
- WHEN збереження скану не вдається через помилку сховища
- THEN нефатальний звіт зберігається і доставляється після появи мережі
- AND очікувана відсутність мережі (`error_code` = `network_unavailable`) нефатальним звітом не надсилається, лише подією
