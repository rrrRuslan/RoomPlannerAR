# Tasks

Backend не зачеплено: події йдуть від клієнтів напряму до провайдера. Продакшн і непродакшн Firebase-проєкти налаштовує техлід до старту груп 3–5. Назви тестів: `analytics_<вимога>_<сценарій>`, де вимога і сценарій — повні англійські назви в lowerCamelCase (напр. `analytics_noPersonalDataInAnalyticsAndCrashReports_savedScanNameIsNotSent`).

## 1. architect

- [x] 1.1 Машиночитний каталог подій, параметрів і значень, `screen_name`, `dialog_type`, `error_code` і властивостей користувача з `specs/analytics/spec.md`; формат і місце — рішення architect; перевірка: кожна подія і значення зі специфікації є в каталозі, окремий PR
- [ ] 1.2 Генерація констант для Kotlin (`android-dev`) і Dart (`flutter-dev`), крок у `flutter.yml` (`devops`) за ADR-013, розділ 5; перевірка: CI падає, якщо код використовує назву, якої немає в каталозі; перші тести кожного генератора показують, що невідомий ключ, тип довільного тексту й повтор ключа зупиняють збірку
- [x] 1.3 ADR (`docs/adr/ADR-013-analytics-and-consent.md`, прийнято техлідом 2026-12-29; П1–П8 ще перевіряє прототип) з рішеннями KAN-17 щодо аналітики: провайдер, продакшн і непродакшн проєкти, згода без ATT. ADR перелічує, що вимикається в маніфесті й `Info.plist` до згоди і назавжди: автозбір аналітики й звітів про збої до згоди; автоматичний `screen_view` (власні `screen_view` з каталогу); збір рекламного ID, сигнали рекламної персоналізації, Google Signals, дозвіл `AD_ID` (`tools:node="remove"`), на iOS — SDK без AdSupport. Також перелічує дозволені службові події, як у вимозі Event naming, скидання ідентифікатора екземпляра при відкликанні згоди і що робимо з геоданими провайдера за IP. Перевірка: ADR у `docs/adr/` прийнято техлідом
- [ ] 1.4 Після прийняття ADR-006 підтвердити чи прибрати `scan_mode` = `automatic` для Android і додати параметр способу відновлення в `ar_session_ready`; перевірка: каталог і сценарії Room scan events / AR session and design events посилаються на варіанти з ADR-006
- [ ] 1.5 Звірити значення `stage` (`ar_session_cancelled`) і `hint` (`ar_tracking_hint_shown`) з вимогами `add-ar-session-setup` (PR #32), коли її змерджено; перевірка: етапи й підказки зміни мають відповідники в каталозі і навпаки

## 2. ui-designer

- [ ] 2.1 Опис у `docs/design/` замість макетів (рішення техліда 2026-12-18) екрана згоди, `privacy_settings` з перемикачем і входу «Privacy» у меню гайду в усіх його станах; стани: перший і повторний показ, увімкнено/вимкнено, помилка збереження налаштування; тексти англійською з ключами ресурсів локалізації; перевірка: описано всі стани, техлід прийняв опис і тексти

## 3. android-dev

- [ ] 3.1 SDK провайдера без збору до згоди: автозбір аналітики, екранів і звітів про збої вимкнено в маніфесті, без дозволу на рекламний ID; `DataCollection` отримує результат «очищення не вдалося» (окремо від «звіти ще є») і порядок «спершу очищення, потім старт» (ADR-013, розділ 2); перевірка: тести `analytics_noAdvertisingIdentifierAndNoTracking_*`, `analytics_consentCanBeChangedLater_deletionAfterWithdrawalFails`, злитий маніфест
- [ ] 3.2 Екран згоди за 2.1 і перемикач у `privacy_settings`, рядки з ресурсів локалізації, видалення ненадісланих подій і звітів при відмові чи відкликанні; перевірка: тести `analytics_consentBeforeDataCollection_*`, `analytics_consentCanBeChangedLater_*`
- [ ] 3.3 Обгортка на згенерованому каталозі: відкидання подій і параметрів поза каталогом (у журнал лише назви), мапінг `error_code`, властивості користувача (`client_stack` = `native`); перевірка: тести `analytics_eventNaming_*`, `analytics_errorCodesFromAFixedList_*`, `analytics_commonUserProperties_*`, `analytics_noPersonalDataInAnalyticsAndCrashReports_*`
- [ ] 3.4 Клієнтські події всіх груп: Screen view, Dialog, Onboarding and user guide, Gallery, Room scan, Floor plan export, AR session and design, Plan alignment, Design save, AR tracking hint, Model catalog, Model placement, Media capture, Permission, Connectivity and engagement (зокрема `design_*`, `scan_saved`, `scan_save_failed`, `ar_session_ready` з `mode` = `restore`); перевірка: тести за назвами вимог, напр. `analytics_roomScanEvents_*`, `analytics_arSessionAndDesignEvents_*`, `analytics_planAlignmentEvents_*`, `analytics_designSaveEvents_*`, `analytics_arTrackingHintEvents_*`, `analytics_mediaCaptureEvents_*`
- [ ] 3.5 Фатальні звіти; нефатальні — з типом помилки, `error_code` і стеком, без повідомлення винятку; правило кодування: власні винятки, додаткові ключі й журнали звітів не містять користувацького тексту й шляхів файлів; перевірка: тести `analytics_crashReporting_nativeCrashOnAndroid`, `analytics_nonFatalErrorReporting_*` (звіт без повідомлення), lint-правило або тест на заборону інтерполяції назв і шляхів у повідомлення винятків
- [ ] 3.6 Debug-збірки і збірки для тестерів пишуть у непродакшн-проєкт, автотести не надсилають нікуди; перевірка: тести `analytics_nonProductionBuildsAreIsolated_*`, подія зі збірки для тестерів видна лише в непродакшн-проєкті

## 4. flutter-dev

- [ ] 4.1 SDK для iOS і Android без збору до згоди: автозбір вимкнено в `Info.plist` і маніфесті, без ATT, IDFA і рекламного ID; перевірка: тести `analytics_noAdvertisingIdentifierAndNoTracking_*`, в `Info.plist` немає опису відстеження
- [ ] 4.2 Екран згоди за 2.1 і перемикач у `privacy_settings`, рядки з ресурсів локалізації, видалення ненадісланого при відмові чи відкликанні; перевірка: віджет-тести `analytics_consentBeforeDataCollection_*`, `analytics_consentCanBeChangedLater_*`. Стан (KAN-102, PR 1): екран, `privacy_settings`, збереження згоди й позначка очищення є з тестами; запуск, зупинку й видалення ненадісланого підключає PR 2 з SDK (`core/analytics/collection.dart`, зараз `NoCollection`)
- [ ] 4.3 Сервіс на згенерованому каталозі (`client_stack` = `flutter`) з правилами 3.3; перевірка: ті самі тести, що в 3.3
- [ ] 4.4 Події всіх груп, як у 3.4; `video_shared` на iOS — після завершення надсилання, на Android — після вибору отримувача; перевірка: віджет- та інтеграційні тести за назвами вимог
- [ ] 4.5 Звіти про неперехоплені помилки Dart, нативні збої і нефатальні помилки з правилами 3.5 (обробники неперехоплених помилок не передають `toString()` з користувацьким текстом), символи для iOS і Android; перевірка: тести `analytics_crashReporting_*`, `analytics_nonFatalErrorReporting_*`, lint-правило як у 3.5, символізований стек тестового збою
- [ ] 4.6 Ізоляція непродакшн-збірок, як у 3.6; перевірка: тести `analytics_nonProductionBuildsAreIsolated_*`

## 5. ar-dev

- [ ] 5.1 Події AR-модуля і `ar_bridge` для клієнтів без геометрії кімнати: сканування з `scan_mode` і кількостями, готовність і збій AR-сесії, підказки трекінгу, розміщення; перевірка: тести `analytics_roomScanEvents_*`, `analytics_arSessionAndDesignEvents_*`, `analytics_modelPlacementEvents_*`
- [ ] 5.2 Читабельний стек нативних збоїв AR-модуля на Android і iOS; перевірка: тестовий збій на фізичному пристрої дає символізований звіт у непродакшн-проєкті

## 6. qa

- [ ] 6.1 Паритетні кейси за кожною вимогою `analytics` для нативного Android, Flutter iOS і Flutter Android: однакові події й параметри; перевірка: кейси в `docs/qa/` і прогін (AR — на фізичних пристроях)
- [ ] 6.2 Відсутність персональних даних і рекламного ідентифікатора в подіях, звітах і офлайн-буфері; перевірка: чек-лист з результатом прогону в PR
- [ ] 6.3 Офлайн-кейси: доставка після відновлення, відкликання згоди без мережі, `connection_lost`/`connection_restored` лише за показаного банера; перевірка: прогін з вимкненою мережею на емуляторі
- [ ] 6.4 Межа для запізнілих подій на непродакшн-проєкті: подія без мережі, доставка через 4 доби; перевірка: знайдену межу `architect` вписав у «Event delivery without network»

## 7. docs-writer

- [ ] 7.1 Рядки вимог `analytics` (KAN-23) у `docs/qa/parity-matrix.md`; перевірка: кожна вимога має рядок
- [ ] 7.2 Опис зібраних даних для App Privacy, Data safety і політики конфіденційності; перевірка: перелічено категорії даних, відстеження немає
- [ ] 7.3 CHANGELOG.md; перевірка: запис посилається на `add-analytics`

## Зріз 5

Що можна зробити до появи Firebase-проєктів, а що ні — ADR-013, розділ 9. Перший крок задач 3.1 і 4.1 — перевірки П1–П8 (ADR-013, розділ 10); якщо П1 не справдилося, далі вирішує техлід. Сценарії рядків зрізу 5, які чекають на пізніші фічі, перевіряє DoD відповідного зрізу (ADR-011, розділ 3):

| Вимога | Сценарій | Зріз |
| --- | --- | --- |
| No personal data in analytics and crash reports | Saved scan name is not sent; Offline buffer holds no personal data | 8 |
| No personal data in analytics and crash reports | Fatal crash report carries no user text from the app | 11 |
| Event naming | Same event from native and Flutter clients | 8 |
| Event delivery without network | Events recorded offline are delivered later (зі скануванням) | 8 |
| Non-production builds are isolated | Debug build writes to non-production (зі скануванням) | 8 |
| Screen view events | Screen opened | 9 |
| Dialog events | Editor tip shown | 7a |
| Dialog events | Scan discarded; Dialog shown offline | 8 |
| Non-fatal error reporting | Expected situations are not errors (зі скануванням); Non-fatal error offline | 8 |
| Non-fatal error reporting | Design save fails | 11 |
| Launch routing (`add-app-launch`) | First launch without catalog continues to onboarding (стан каталогу на головному екрані) | 7a |
| One-time screens support large text (`add-onboarding`) | Largest font on an editor tip | 7a |

До зрізу 7a каталог відкривається лише з тестового входу debug-збірки, тож «Model catalog events» і сценарії з `model_catalog` перевіряють через нього. Рядок «AR tracking hint events» належить зрізу 6, але потребує механізму зрізу 5.

## Workflow follow-up

- Техлід створює продакшн і непродакшн Firebase-проєкти й передає конфігурацію поза репозиторієм.
- Облікові дані для вивантаження символів у CI — лише GitHub Secrets або OIDC, вивантаження лише з захищених гілок (майбутня задача devops).
- Архівувати після merge в `main` і апруву техліда.
