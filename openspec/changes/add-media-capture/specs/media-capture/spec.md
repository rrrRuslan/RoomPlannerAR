## ADDED Requirements

### Requirement: Take a photo of the AR scene
Дія фото на панелі редактора («Editor action panel», `ar-placement`) і серед елементів керування записом SHALL зберігати поточний кадр AR-сцени в системну галерею з роздільною здатністю AR-перегляду. Після збереження MUST показуватися ненавʼязливе повідомлення «Photo saved», що зникає саме, а сцена, моделі й панель не змінюються. Доступ до галереї — за `permissions` («Saving media to the gallery»). Знімок MUST працювати без мережі.

#### Scenario: Photo saved
- GIVEN редактор у стані «Ready for placement», розміщено дві моделі, жодна не вибрана
- WHEN користувач натискає фото
- THEN у системній галереї зʼявляється знімок із зображенням камери й обома моделями, показано «Photo saved», надсилається `screenshot_taken`

#### Scenario: Photo saved offline
- GIVEN пристрій без мережі
- WHEN користувач натискає фото
- THEN знімок зберігається так само, як онлайн, а `screenshot_taken` доставляється пізніше

#### Scenario: Frame cannot be captured
- GIVEN отримати кадр AR-сцени не вдалося
- WHEN користувач натискає фото
- THEN показується «Photo not saved» з ресурсів застосунку без системного тексту, сцена не змінюється, надсилається `screenshot_failed` з `error_code` = `unknown`

#### Scenario: iOS photo with gallery access denied
- GIVEN iOS, доступ до галереї раніше заборонено
- WHEN користувач натискає фото
- THEN знімок не зберігається, діє «iOS save after earlier denial» (`permissions`), надсилається `screenshot_failed` з `error_code` = `permission_denied`

#### Scenario: Android photo without a permission request
- GIVEN Android
- WHEN користувач уперше натискає фото
- THEN знімок зберігається без екрана-пояснення і без системного запиту

### Requirement: Captured media shows only the AR scene
Фото й відео SHALL містити лише AR-сцену: зображення камери й розміщені моделі. Елементи інтерфейсу застосунку (панель редактора, елементи керування записом, таймер, повідомлення, підказки трекінгу, банери зʼєднання, діалоги) і системні елементи MUST NOT потрапляти в кадр. Звук не записується (`permissions`).

#### Scenario: Banner is not in the photo
- GIVEN показано банер «Internet connection lost»
- WHEN користувач робить знімок
- THEN на знімку немає банера, панелі редактора й повідомлень

#### Scenario: Recording controls are not in the video
- GIVEN триває запис, видно таймер, зупинку й фото
- WHEN користувач зупиняє запис і переглядає відео
- THEN у відео немає таймера, кнопок і повідомлень, лише камера й моделі

#### Scenario: Tracking hint is not in the video
- GIVEN триває запис
- WHEN трекінг обмежено й показано підказку трекінгу (`ar-session-setup`)
- THEN у відео немає підказки, лише зображення камери

### Requirement: Start video recording
Дія відео SHALL починати запис AR-сцени: панель редактора ховається, натомість показуються елементи керування записом — зупинка, фото й таймер. На iOS запис починається лише за умов `permissions` («Saving media to the gallery»). Якщо запис не вдалося почати, MUST показуватися повідомлення з ресурсів, а редактор — повертатися до панелі без змін сцени. Запис MUST працювати без мережі.

#### Scenario: Recording started
- GIVEN редактор у стані «Ready for placement», жодна модель не очікує вставки й не вибрана
- WHEN користувач натискає відео
- THEN замість панелі видно зупинку, фото й таймер `00:00`, надсилається `video_recording_started`

#### Scenario: Recording started offline
- GIVEN пристрій без мережі
- WHEN користувач натискає відео
- THEN запис починається так само, як онлайн

#### Scenario: Recording cannot start
- GIVEN пристрій не може почати запис відео
- WHEN користувач натискає відео
- THEN показується «Video recording could not start» без системного тексту, панель редактора знову видно, моделі на місцях, надсилається `video_recording_failed` з `error_code` = `recording_unavailable`

#### Scenario: iOS recording waits for gallery access
- GIVEN iOS, доступ до галереї ще не запитувався
- WHEN користувач натискає відео й відмовляє в системному запиті
- THEN запис не починається, діє «iOS gallery access is requested before video recording starts» (`permissions`), панель редактора видно

#### Scenario: Android recording without a permission request
- GIVEN Android
- WHEN користувач уперше натискає відео
- THEN запис починається без екрана-пояснення і без системного запиту

### Requirement: Recording timer and duration limit
Під час запису SHALL показуватися таймер тривалості у форматі `mm:ss` від `00:00`, що збільшується щосекунди. Запис MUST автоматично зупинятися на граничній тривалості 3 хвилини з повідомленням «Recording stopped: 3-minute limit reached» і зберігатися, як при ручній зупинці.

#### Scenario: Timer counts the recording
- GIVEN запис почався
- WHEN минає 75 секунд
- THEN таймер показує `01:15`

#### Scenario: Duration limit reached
- GIVEN запис триває 2 хв 59 с
- WHEN таймер доходить до `03:00`
- THEN запис зупиняється, показується «Recording stopped: 3-minute limit reached», відео тривалістю 3 хв зберігається, надсилається `video_recording_stopped` з `duration_sec` = 180 і `reason` = `duration_limit`

### Requirement: Editor during recording
Під час запису SHALL бути доступні лише зупинка й фото; «Cancel», «Save», «Save as Copy» і додати модель приховані, жести вибору, переміщення й обертання моделей MUST NOT діяти. Жест «назад» на iOS MUST NOT закривати редактор; системне «назад» на Android діє як зупинка. Обмежений трекінг («Limited tracking in the editor», KAN-41) запис не зупиняє: замість виходу доступні зупинка й фото.

#### Scenario: Models cannot be selected while recording
- GIVEN триває запис, розміщено крісло
- WHEN користувач довго натискає на крісло
- THEN крісло не вибирається, запис триває

#### Scenario: Photo while recording
- GIVEN запис триває 20 секунд
- WHEN користувач натискає фото
- THEN знімок зберігається, запис триває, таймер продовжує відлік від `00:20`

#### Scenario: Android back stops the recording
- GIVEN Android, запис триває 10 секунд
- WHEN користувач натискає системне «назад»
- THEN запис зупиняється й зберігається, як за зупинкою, редактор не закривається

#### Scenario: iOS back swipe during recording
- GIVEN iOS, триває запис
- WHEN користувач робить свайп назад від краю екрана
- THEN редактор не закривається, запис триває

#### Scenario: Limited tracking while recording
- GIVEN триває запис, розміщено дві моделі
- WHEN трекінг обмежено
- THEN моделі сховано за `ar-session-setup`, запис триває, видно таймер, зупинку й фото
- AND після зупинки діє «Limited tracking in the editor» з дією виходу

#### Scenario: Photo while tracking is limited
- GIVEN триває запис, трекінг обмежено, моделі сховано
- WHEN користувач натискає фото
- THEN зберігається знімок того, що видно в AR-перегляді: зображення камери без моделей

### Requirement: Stop and save a video
Зупинка SHALL завершувати запис і зберігати відео в системну галерею: портретне, без звукової доріжки, у форматі, який відтворює галерея обох платформ. Поки відео зберігається, MUST показуватися індикатор збереження без інших дій; після збереження відкривається перегляд відео. Якщо зберегти не вдалося, MUST показуватися діалог «Video not saved» з «Try Again» і «Discard»; записане відео зберігається до вибору «Discard».

#### Scenario: Video saved
- GIVEN запис триває 20 секунд
- WHEN користувач натискає зупинку
- THEN у галереї зʼявляється відео тривалістю 20 с, відкривається перегляд, надсилаються `video_recording_stopped` з `duration_sec` = 20 і `reason` = `user`, потім `video_saved`

#### Scenario: Video saved offline
- GIVEN пристрій без мережі, триває запис
- WHEN користувач натискає зупинку
- THEN відео зберігається й відкривається перегляд так само, як онлайн

#### Scenario: Video cannot be saved
- GIVEN запис триває, а збереження в галерею завершиться системною помилкою
- WHEN користувач натискає зупинку
- THEN показується «Video not saved» з «Try Again» і «Discard» без системного тексту, надсилається `video_save_failed` з `error_code` = `unknown`

#### Scenario: Saving retried
- GIVEN показано «Video not saved», причину усунуто
- WHEN користувач натискає «Try Again»
- THEN відео зберігається, відкривається перегляд, надсилається `video_saved`

#### Scenario: iOS gallery access lost before saving
- GIVEN iOS, під час запису доступ до галереї став «відмовлено» або «заблоковано політикою»
- WHEN користувач натискає зупинку
- THEN показується «Video not saved» з «Try Again» і «Discard», надсилається `video_save_failed` з `error_code` = `permission_denied`
- AND «Try Again», поки доступу немає, діє за `permissions` («iOS save after earlier denial» або «iOS photos blocked by policy»), а відео лишається до «Discard»

#### Scenario: Recording discarded
- GIVEN показано «Video not saved»
- WHEN користувач натискає «Discard»
- THEN записане відео видаляється, у галереї нового відео немає, видно панель редактора й ті самі моделі

### Requirement: Recorded video preview
Після збереження SHALL відкриватися екран перегляду (`video_preview`) з приватним файлом відео: поки плеєр готується — індикатор завантаження, далі відтворення без звуку з повтором і дії «Share» і «Done». «Done» і системне «назад» на Android MUST повертати до редактора з тими самими моделями й панеллю без вибору. Якщо відео не відтворюється — «Can't play the video. It's saved to your gallery.», дії лишаються.

#### Scenario: Preview loading
- GIVEN відео збережено, плеєр ще готує відтворення
- WHEN відкривається перегляд
- THEN видно індикатор завантаження, «Share» і «Done»

#### Scenario: Preview after saving
- GIVEN відео тривалістю 20 с збережено, плеєр готовий
- WHEN відкривається перегляд
- THEN відео відтворюється з початку, доступні повторне відтворення, «Share» і «Done», надсилається `screen_view` з `screen_name` = `video_preview`

#### Scenario: Back to the editor
- GIVEN перегляд відкрито з редактора з двома моделями
- WHEN користувач натискає «Done»
- THEN видно редактор з тими самими двома моделями й панеллю без вибору

#### Scenario: Preview cannot play the video
- GIVEN збережене відео не вдається відтворити
- WHEN відкривається перегляд
- THEN показується «Can't play the video. It's saved to your gallery.», «Share» і «Done» доступні

#### Scenario: Preview survives backgrounding
- GIVEN відкрито перегляд відео
- WHEN застосунок іде у фон і повертається
- THEN відкрито той самий перегляд з тим самим відео

#### Scenario: Process killed on the preview
- GIVEN відкрито перегляд, відео вже в галереї
- WHEN система завершує процес і користувач запускає застосунок
- THEN відкривається звичайний запуск, відео лишається в галереї, а приватний файл відео видалено

### Requirement: Share a recorded video
Дія «Share» у перегляді SHALL відкривати системне меню надсилання з приватним файлом цього відео. Застосунок-отримувач MUST отримувати лише тимчасовий доступ на читання цього відео, без доступу до інших файлів застосунку. Закриття меню без вибору MUST повертати до перегляду без змін. `video_shared` надсилається за «Media capture events» (`analytics`).

#### Scenario: iOS video shared
- GIVEN iOS, відкрито перегляд відео
- WHEN користувач натискає «Share» і завершує надсилання в обраний застосунок
- THEN відео передано, видно перегляд, надсилається `video_shared`

#### Scenario: Android video shared
- GIVEN Android, відкрито перегляд відео
- WHEN користувач натискає «Share» і обирає застосунок-отримувач
- THEN відео передано обраному застосунку, надсилається `video_shared`

#### Scenario: Sharing cancelled
- GIVEN відкрито системне меню надсилання
- WHEN користувач закриває його без вибору
- THEN видно той самий перегляд, `video_shared` не надсилається

#### Scenario: Share menu offline
- GIVEN пристрій без мережі, відкрито перегляд
- WHEN користувач натискає «Share»
- THEN системне меню відкривається так само, як онлайн

### Requirement: Recording interruption
Якщо під час запису застосунок іде у фон, екран блокується, дзвінок перериває AR-сесію або сесія зупиняється з помилкою («AR session failure», KAN-41), запис SHALL зупинятися з `reason` = `interrupted`, а записане — зберігатися, як при зупинці. Після повернення MUST відкриватися перегляд або, якщо зберегти не вдалося, «Video not saved». Після збою сесії «Video not saved» показується перед станом помилки, а успіх — повідомленням «Video saved to your gallery» в стані помилки.

#### Scenario: App sent to background while recording
- GIVEN запис триває 40 секунд
- WHEN користувач перемикається на інший застосунок і повертається
- THEN у галереї є відео тривалістю 40 с, відкрито його перегляд, надсилається `video_recording_stopped` з `duration_sec` = 40 і `reason` = `interrupted`

#### Scenario: iOS incoming call while recording
- GIVEN iPhone, триває запис
- WHEN надходить дзвінок і користувач завершує його
- THEN записане до дзвінка відео збережено, відкрито його перегляд

#### Scenario: Screen locked while recording
- GIVEN триває запис
- WHEN користувач блокує екран і розблоковує його
- THEN записане відео збережено, відкрито його перегляд

#### Scenario: AR session fails while recording
- GIVEN триває запис, розміщено три моделі
- WHEN AR-сесія зупиняється з помилкою
- THEN записане відео збережено, надсилається `video_recording_stopped` з `reason` = `interrupted`, показано стан помилки «AR session failure» з «Video saved to your gallery»

#### Scenario: AR session fails while recording and the video cannot be saved
- GIVEN триває запис, збереження в галерею завершиться помилкою
- WHEN AR-сесія зупиняється з помилкою
- THEN спершу показується «Video not saved» з «Try Again» і «Discard»
- AND після вибору дії показується стан помилки «AR session failure» з його попередженням про моделі

#### Scenario: Saving fails while in background
- GIVEN запис зупинено переходом у фон, збереження в галерею не вдалося
- WHEN користувач повертається в застосунок
- THEN показується «Video not saved» з «Try Again» і «Discard», а не перегляд

#### Scenario: Process killed before the video is saved
- GIVEN запис перервано, і система завершила процес до збереження
- WHEN користувач знову запускає застосунок
- THEN відкривається звичайний запуск, у галереї немає пошкодженого відео, проміжні файли видалено

### Requirement: Storage space for media
Перед початком запису застосунок SHALL перевіряти вільне місце: якщо його менше, ніж потрібно для 3 хв відео, запис MUST NOT починатися («Not enough storage to record video»). Якщо під час запису місце падає нижче запасу на збереження, запис зупиняється з «Recording stopped: not enough storage» і зберігається за «Stop and save a video». Знімок без місця не зберігається («Not enough storage to save photo»).

#### Scenario: Not enough space to start recording
- GIVEN вільного місця менше, ніж потрібно для відео тривалістю 3 хв
- WHEN користувач натискає відео
- THEN запис не починається, показується «Not enough storage to record video», панель редактора без змін, надсилається `video_recording_failed` з `error_code` = `storage_full`

#### Scenario: Storage runs out while recording
- GIVEN запис триває 50 секунд
- WHEN вільне місце падає нижче запасу на збереження
- THEN запис зупиняється, показується «Recording stopped: not enough storage», записані 50 с зберігаються в галерею, надсилається `video_recording_stopped` з `reason` = `storage_full`

#### Scenario: No space left to save the video
- GIVEN запис зупинено через нестачу місця
- WHEN перенесення в галерею не вдається через брак місця
- THEN показується «Video not saved» з «Try Again» і «Discard», надсилається `video_save_failed` з `error_code` = `storage_full`

#### Scenario: Photo with no free space
- GIVEN вільного місця немає
- WHEN користувач натискає фото
- THEN знімок не зберігається, показується «Not enough storage to save photo», надсилається `screenshot_failed` з `error_code` = `storage_full`

### Requirement: Media stays on the device
Фото й відео SHALL зберігатися лише в системну галерею; на сервер, в аналітику й звіти вони MUST NOT передаватися. Приватний файл відео — лише в приватному сховищі застосунку; з нього працюють перегляд і «Share»; він видаляється після закриття перегляду («Done» чи «назад»), після «Discard», при виході з редактора й на наступному запуску. Метадані — лише дата, розміри й тривалість, без геолокації й даних пристрою. Логи — лише тип і код помилки, без шляхів.

#### Scenario: No media leaves the device
- GIVEN мережевий трафік застосунку відстежується
- WHEN користувач робить знімок і записує відео
- THEN жоден запит не містить знімка, відео чи їхніх частин

#### Scenario: Minimal metadata in saved media
- GIVEN збережено знімок і відео
- WHEN їхні метадані перевіряються в галереї
- THEN є лише дата створення, розміри й тривалість, без геолокації, моделі чи серійного номера пристрою й імені власника

#### Scenario: Private file removed after the preview closes
- GIVEN відео збережено, відкрито перегляд
- WHEN користувач натискає «Done» або системне «назад» на Android
- THEN у приватному сховищі застосунку немає файлу цього відео

#### Scenario: Save error is logged without paths
- GIVEN збереження відео завершилося помилкою
- WHEN застосунок записує діагностичний лог
- THEN у записі є лише тип і код помилки, без шляху, назви файлу й системного тексту

### Requirement: Media capture controls are accessible
Фото, відео, зупинка, таймер і дії перегляду SHALL мати доступні назви для VoiceOver і TalkBack («Take photo», «Record video», «Stop recording», тривалість запису). Таймер MUST NOT оголошуватися щосекунди. Повідомлення про збереження й помилки MUST оголошуватися. За найбільшого системного шрифту елементи не перекриваються й не обрізаються.

#### Scenario: Screen reader on the stop control
- GIVEN увімкнено VoiceOver або TalkBack, запис триває 15 секунд
- WHEN фокус переходить на зупинку
- THEN оголошуються «Stop recording» і тривалість запису, а далі таймер щосекунди не оголошується

#### Scenario: Saved photo is announced
- GIVEN увімкнено VoiceOver або TalkBack
- WHEN знімок збережено
- THEN оголошується «Photo saved»

#### Scenario: Largest system font
- GIVEN найбільший системний шрифт
- WHEN триває запис або відкрито перегляд відео
- THEN таймер, зупинка, фото, «Share» і «Done» видно повністю, вони не перекриваються
