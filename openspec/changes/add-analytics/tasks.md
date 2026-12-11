# Tasks

Backend не зачеплено: події йдуть від клієнтів напряму до провайдера. Продакшн і непродакшн Firebase-проєкти налаштовує техлід до старту груп 3–5. Назви тестів: `analytics_<вимога>_<сценарій>`.

## 1. architect

- [ ] 1.1 Машиночитний каталог подій, параметрів і значень, `screen_name`, `dialog_type`, `error_code` і властивостей користувача з `specs/analytics/spec.md`; формат і місце — рішення architect; перевірка: кожна подія і значення зі специфікації є в каталозі, окремий PR
- [ ] 1.2 Генерація констант для Kotlin і Dart і CI-перевірка синхронності каталогу й коду; перевірка: CI падає на розсинхронізації
- [ ] 1.3 ADR з рішеннями KAN-17 щодо аналітики (провайдер, продакшн і непродакшн проєкти, згода без ATT, автозбір вимкнено на рівні маніфесту й `Info.plist`); перевірка: ADR у `docs/adr/` прийнято техлідом

## 2. ui-designer

- [ ] 2.1 Макети екрана згоди і `privacy_settings` з перемикачем; стани: перший і повторний показ, увімкнено/вимкнено, помилка збереження налаштування; тексти англійською з ключами ресурсів локалізації; перевірка: фрейми всіх станів у Figma, посилання в PR

## 3. android-dev

- [ ] 3.1 SDK провайдера без збору до згоди: автозбір аналітики, екранів і звітів про збої вимкнено в маніфесті, без дозволу на рекламний ID; перевірка: тести `analytics_noAdvertisingIdentifier_*`, злитий маніфест
- [ ] 3.2 Екран згоди за 2.1 і перемикач у `privacy_settings`, рядки з ресурсів локалізації, видалення ненадісланих подій і звітів при відмові чи відкликанні; перевірка: тести `analytics_consentBeforeDataCollection_*`, `analytics_consentCanBeChangedLater_*`
- [ ] 3.3 Обгортка на згенерованому каталозі: відкидання подій і параметрів поза каталогом (у журнал лише назви), мапінг `error_code`, властивості користувача (`client_stack` = `native`); перевірка: тести `analytics_eventNaming_*`, `analytics_errorCodesFromAFixedList_*`, `analytics_commonUserProperties_*`, `analytics_noPersonalData_*`
- [ ] 3.4 Клієнтські події всіх груп: Screen view, Dialog, Onboarding and user guide, Gallery, Room scan, Floor plan export, AR session and design, Model catalog, Model placement, Media capture, Permission, Connectivity and engagement (зокрема `design_*`, `scan_saved`, `scan_save_failed`, `ar_session_ready` з `mode` = `restore`); перевірка: тести за назвами вимог, напр. `analytics_roomScanEvents_*`, `analytics_arSessionAndDesignEvents_*`
- [ ] 3.5 Фатальні й нефатальні звіти без повідомлень винятків і шляхів файлів; перевірка: тести `analytics_crashReporting_nativeCrashOnAndroid`, `analytics_nonFatalErrorReporting_*`
- [ ] 3.6 Debug-збірки і збірки для тестерів пишуть у непродакшн-проєкт, автотести не надсилають нікуди; перевірка: тести `analytics_nonProductionBuildsAreIsolated_*`, подія зі збірки для тестерів видна лише в непродакшн-проєкті

## 4. flutter-dev

- [ ] 4.1 SDK для iOS і Android без збору до згоди: автозбір вимкнено в `Info.plist` і маніфесті, без ATT, IDFA і рекламного ID; перевірка: тести `analytics_noAdvertisingIdentifier_*`, в `Info.plist` немає опису відстеження
- [ ] 4.2 Екран згоди за 2.1 і перемикач у `privacy_settings`, рядки з ресурсів локалізації, видалення ненадісланого при відмові чи відкликанні; перевірка: віджет-тести `analytics_consentBeforeDataCollection_*`, `analytics_consentCanBeChangedLater_*`
- [ ] 4.3 Сервіс на згенерованому каталозі (`client_stack` = `flutter`) з правилами 3.3; перевірка: ті самі тести, що в 3.3
- [ ] 4.4 Події всіх груп, як у 3.4; `video_shared` на iOS — після завершення надсилання, на Android — після вибору отримувача; перевірка: віджет- та інтеграційні тести за назвами вимог
- [ ] 4.5 Звіти про неперехоплені помилки Dart, нативні збої і нефатальні помилки, символи для iOS і Android; перевірка: тести `analytics_crashReporting_*`, `analytics_nonFatalErrorReporting_*`, символізований стек тестового збою
- [ ] 4.6 Ізоляція непродакшн-збірок, як у 3.6; перевірка: тести `analytics_nonProductionBuildsAreIsolated_*`

## 5. ar-dev

- [ ] 5.1 Події AR-модуля і `ar_bridge` для клієнтів без геометрії кімнати: сканування з `scan_mode` і кількостями, готовність і збій AR-сесії, підказки трекінгу, розміщення; перевірка: тести `analytics_roomScanEvents_*`, `analytics_arSessionAndDesignEvents_*`, `analytics_modelPlacementEvents_*`
- [ ] 5.2 Читабельний стек нативних збоїв AR-модуля на Android і iOS; перевірка: тестовий збій на фізичному пристрої дає символізований звіт у непродакшн-проєкті

## 6. qa

- [ ] 6.1 Паритетні кейси за кожною вимогою `analytics` для нативного Android, Flutter iOS і Flutter Android: однакові події й параметри; перевірка: кейси в `docs/qa/` і прогін (AR — на фізичних пристроях)
- [ ] 6.2 Відсутність персональних даних і рекламного ідентифікатора в подіях, звітах і офлайн-буфері; перевірка: чек-лист з результатом прогону в PR
- [ ] 6.3 Офлайн-кейси: доставка після відновлення, відкликання згоди без мережі, `connection_lost`/`connection_restored` лише за показаного банера; перевірка: прогін з вимкненою мережею на емуляторі

## 7. docs-writer

- [ ] 7.1 Рядки вимог `analytics` (KAN-23) у `docs/qa/parity-matrix.md`; перевірка: кожна вимога має рядок
- [ ] 7.2 Опис зібраних даних для App Privacy, Data safety і політики конфіденційності; перевірка: перелічено категорії даних, відстеження немає
- [ ] 7.3 CHANGELOG.md; перевірка: запис посилається на `add-analytics`

## Workflow follow-up

- Техлід створює продакшн і непродакшн Firebase-проєкти й передає конфігурацію поза репозиторієм.
- Облікові дані для вивантаження символів у CI — лише GitHub Secrets або OIDC, вивантаження лише з захищених гілок (майбутня задача devops).
- Архівувати після merge в `main` і апруву техліда.
