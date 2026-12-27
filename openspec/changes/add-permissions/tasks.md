# Tasks: add-permissions

Тікет: KAN-21. Гілка реалізації: `feat/KAN-21-add-permissions` (пропозиція — окремий PR з `docs/KAN-21-add-permissions`). API-контракт не змінюється, бекенд не зачеплено, тому груп `architect` і `backend-dev` немає. Вимоги — `specs/permissions/spec.md`; у назві кожного тесту — `permissions` і назва вимоги. Події дозволів реалізуються за `analytics` («Permission events»), тексти — за `localization` («Externalized interface strings»), мінімальні ОС — за `device-support` (Android 10 / API 29, тому дозвіл на запис у сховище не потрібен навіть з обмеженням версії); тут на них лише посилання.

Відображення станів у `result` події `permission_result` (рішення техліда 2026-12-12 і 2026-12-14, proposal): надано → `granted`; одноразовий дозвіл Android → `granted`; відмова і закритий без вибору запит → `denied`; «більше не питати» → `permanently_denied`; блокування політикою чи адміністратором → `restricted`.

Очікуваний набір оголошень дозволів (allowlist для задач 1.1 і 2.1):

- Android, дозволи, якими керує користувач: лише `android.permission.CAMERA`.
- Android, звичайні дозволи: `android.permission.INTERNET`, `android.permission.ACCESS_NETWORK_STATE`.
- Android, транзитивні від бібліотек (затверджено техлідом 2026-12-14): `com.roomplannerar.native.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` у нативному Android і `com.roomplannerar.flutter.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` у Flutter (бібліотеки сумісності Android, applicationId за ADR-009), `android.permission.WAKE_LOCK` і `com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE` (SDK аналітики і звітів про збої, ADR-009). Будь-який інший дозвіл, який додає бібліотека, потрапляє в allowlist лише після погодження техліда в PR.
- Android, заборонені навіть як залежності бібліотек (прибираються при злитті маніфестів): `RECORD_AUDIO`, `READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `READ_MEDIA_VISUAL_USER_SELECTED`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`, `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `com.google.android.gms.permission.AD_ID`, `android.permission.ACCESS_ADSERVICES_AD_ID`, `android.permission.ACCESS_ADSERVICES_ATTRIBUTION`.
- iOS, системні описи призначення: лише `NSCameraUsageDescription` і `NSPhotoLibraryAddUsageDescription`; без `NSPhotoLibraryUsageDescription`, `NSMicrophoneUsageDescription`, `NSUserTrackingUsageDescription` і описів геолокації.

## 1. android-dev — нативний Android (`android/`)

- [x] 1.1 Оголосити дозволи рівно за allowlist вище і явно прибрати заборонені, які додають бібліотеки; перевірка: тест злитого маніфесту release-APK порівнює список дозволів з allowlist і падає з назвою кожного зайвого (вимога «The app requests only camera and gallery access»). Зроблено (KAN-87): задача `verifyReleasePermissions` читає злитий release-маніфест перед юніт-тестами і release-збіркою.
- [x] 1.2 Спільний компонент запиту дозволу: екран-пояснення з єдиною «Continue», системний запит, розрізнення першої відмови, закритого запиту, «більше не питати», одноразового дозволу і блокування політикою пристрою; перевірка: unit-тести на кожен стан і сценарії вимог «Explanation precedes the first system request», «Repeated request after a denial follows platform rules», «Permission blocked by policy is reported without Settings». Зроблено (KAN-87): `feature:ar-entry`. Відмову, якої системний запит не показав, видно за часом відповіді (менше 500 мс); якщо телефон відповідає повільніше, у Settings веде другий поспіль запит без доступу, без позначки «більше не питати» (рішення техліда 2026-12-27).
- [x] 1.3 Діалог переходу в Settings з «Open Settings» і «Cancel», запасне повідомлення, якщо сторінку Settings не відкрити; перевірка: Compose UI-тест і ручна перевірка на емуляторі через adb-mcp (відкривається сторінка застосунку в Settings). Зроблено (KAN-87).
- [ ] 1.4 Перевірка статусу перед кожною дією без кешу, без перезапуску і без автопродовження після повернення з Settings; перевірка: інструментальний тест — надати й відкликати дозвіл через `pm grant`/`pm revoke` і повторити дію. Стан (KAN-87): поведінку зроблено, є unit-тести й ручний прогін на емуляторі; інструментального тесту немає.
- [ ] 1.5 Збереження знімків і відео в галерею без запиту дозволу; запис відео без мікрофона і без системного запиту на запис екрана; перевірка: інструментальні тести сценаріїв вимог «Saving media to the gallery» (Android) і «Video recording requires no microphone or screen recording consent».
- [ ] 1.6 Тексти екрана-пояснення, діалогу Settings і повідомлень про обмеження — з ресурсів за `localization`; події `permission_requested`, `permission_result`, `permission_settings_opened` — за `analytics`; перевірка: lint без hardcoded text у модулі дозволів і unit-тест, що для кожного стану надсилається подія з полями лише з каталогу `analytics` і зі значенням `result` за відображенням вище, без ідентифікаторів пристрою, реклами чи користувача. Стан (KAN-87): тексти камери в ресурсах; подій немає, ядра аналітики ще немає.

## 2. flutter-dev — Flutter iOS і Android (`flutter_app/`)

- [ ] 2.1 iOS: лише системні описи з allowlist, англійською, з текстами, затвердженими техлідом (proposal, «Рішення техліда», 2026-12-14): камера — «Camera access lets you scan rooms and place furniture in augmented reality.», галерея — «Allows saving photos and videos of your designs to your photo library.»; Android-гілка: маніфест за allowlist, як у 1.1; перевірка: тест конфігурації збірки читає `Info.plist` і злитий маніфест і падає з назвою кожного зайвого або відсутнього запису; код плагіна дозволів для невикористаних дозволів (мікрофон, геолокація, відстеження, читання фото) вимкнено в конфігурації збірки iOS і перевіряється тим самим тестом. Стан (KAN-88): камеру зроблено — опис iOS і маніфест Android за allowlist, заборонені дозволи прибрано; `flutter test` перевіряє `Info.plist` і оголошення, а злитий маніфест кожної збірки — задача Gradle `check*Permissions`. Опис галереї додається разом зі збереженням у галерею (2.4). Плагіна дозволів немає (власний канал), тож коду для невикористаних дозволів у збірці iOS теж немає.
- [ ] 2.2 Спільний сервіс дозволів у Dart з однаковими станами для обох платформ (не запитувався, надано, одноразово, відмовлено, назавжди відмовлено, заблоковано політикою; без стану limited, бо галерея запитується лише на додавання); перевірка: unit-тести на зіставлення платформних станів. Стан (KAN-88): сервіс і unit-тести є для камери; окремого стану «одноразово» немає, бо Android повідомляє такий доступ як звичайний «надано», а після його спливу — як «не запитувався».
- [x] 2.3 Екран-пояснення з єдиною «Continue» (на iOS без кнопки чи жесту, що пропускає системний запит), діалог переходу в Settings і повідомлення про обмеження політикою, тексти за `localization`; перевірка: widget-тести і golden-тести. Стан (KAN-88): зроблено; тексти в ARB (лише `en`).
- [ ] 2.4 iOS: запит лише на додавання в галерею при першому знімку чи перед стартом запису, збереження блокують лише «відмовлено» і «заблоковано політикою», увімкнення додавання в Settings знімає блок, перша відмова при збереженні дає повідомлення, повторна — діалог Settings; перевірка: інтеграційні тести сценаріїв вимоги «Saving media to the gallery» на iPhone з мінімальною підтримуваною iOS.
- [ ] 2.5 Android-гілка: «більше не питати», закритий запит, одноразовий дозвіл, збереження без запиту; перевірка: інтеграційні тести на емуляторі з мінімальною підтримуваною і найновішою Android.
- [ ] 2.6 Перевірка статусу перед кожною дією і після повернення з Settings без перезапуску і без автопродовження; перевірка: інтеграційний тест зміни дозволу в Settings. Стан (KAN-88): статус читається перед кожною дією, після Settings дія не продовжується (unit-тести). Лишилось: інтеграційний тест зі зміною дозволу в Settings на пристрої.
- [ ] 2.7 Події дозволів за `analytics`, як у 1.6; перевірка: unit-тест на набір подій, полів і значень `result` за відображенням вище, без ідентифікаторів пристрою, реклами чи користувача. Стан (KAN-88): не зроблено, аналітики у Flutter ще немає (KAN-39).

## 3. ar-dev — AR-модуль (`android/core/ar`, `android/feature/room-scan`, `flutter_app/packages/ar_bridge`)

- [ ] 3.1 AR-екран і екран сканування не запитують дозволів самі: відкриваються лише після надання камери застосунком і не перевіряють галерею; перевірка: тест сценаріїв вимоги «AR and room scanning require only the camera» на фізичному пристрої.
- [ ] 3.2 Запис відео з рендеру AR-сцени без звуку, без системного запису екрана і без вмісту поза сценою; перевірка: на фізичних Android і iPhone записати відео під час вхідного сповіщення — у файлі немає звукової доріжки і сповіщення, системний запит не зʼявився (результат в описі PR).
- [ ] 3.3 Якщо доступ до камери втрачено під час відкритого AR-екрана, модуль повідомляє про це застосунок, а не падає; перевірка: ручний тест відкликання дозволу на фізичному Android і iPhone, результат в описі PR.

## 4. qa — паритетні кейси

- [ ] 4.1 Паритетні кейси для кожної вимоги `permissions` на нативному Android, Flutter iOS і Flutter Android; для пунктів «Свідомі відмінності» з proposal — кейси, що підтверджують нову поведінку, а не поведінку референсу; перевірка: кейси описано в `docs/qa/parity/permissions.md` і кожен посилається на вимогу.
- [ ] 4.2 Ручний прогін на фізичних пристроях: відмова і повторне увімкнення додавання фото в Settings та restricted (Screen Time) на iOS; «більше не питати», закритий запит, одноразовий дозвіл, вимкнена політикою камера і заборона дозволу адміністратором на Android; перевірка: звіт прогону з версіями ОС у PR.
- [ ] 4.3 Оновити `docs/qa/parity-matrix.md` рядками вимог `permissions` і статусами тестів після прогону; перевірка: кожна вимога зі spec має рядок з точною назвою.

## 5. docs-writer — документація

- [ ] 5.1 Запис `KAN-21` у `CHANGELOG.md`, `[Unreleased]` → `Added`; перевірка: запис є в diff PR.

## Workflow follow-up

- Після merge `docs-writer` архівує зміну (`/openspec-archive-change add-permissions`), і `permissions` зʼявляється в `openspec/specs/`.
