# Tasks

`openapi.yaml` не змінюється, бекенд не зачеплено: AR-сесія працює лише на пристрої. Назви тестів — `arSessionSetup_<requirementInLowerCamel>_<scenario>`, напр. `arSessionSetup_surroundingsScanProgress_scanCompleted`. Тексти — з ресурсів (`localization`), події — за каталогом `analytics`.

## 1. architect

- [ ] 1.1 Значення аналітики — KAN-40, PR #33 в `add-analytics`: `hint` = `low_light`, `low_features`, `off_grid`; `ar_session_cancelled` (`mode`, `stage`); `error_code` = `ar_session_runtime_failed`. Перевірка: PR #33 змерджено, клієнти беруть значення з каталогу

## 2. ui-designer

- [ ] 2.1 Макети: «Starting» і помилка запуску, стартова позиція (Scan і Skip неактивні й активні), інструкція, сітка з прогресом, підказка «поза сіткою» і Restart, «Success» з OK, повідомлення про готовність сцени, підказки трекінгу, обмежений трекінг у редакторі з виходом і знімком стартового виду, стан збою сесії; найбільший шрифт. Перевірка: фрейм на кожен стан, посилання в `docs/design/`

## 3. android-dev

- [ ] 3.1 Екран AR-сесії дизайну (модуль `feature:ar-session-setup` або спільний з `ar-placement` — за рішенням android-dev): передумови (`device-support`, `onboarding`, `permissions`) → «Starting» → стартова позиція → сканування оточення → «Ready for placement»; Cancel і системне «назад» до готовності без підтвердження; стани помилки запуску й збою з Retry і Close (у редакторі з моделями — попередження, що Retry їх відкине); у редакторі при невідновленому трекінгу — лише вихід, без перезапуску; екран не гасне лише на цьому екрані. Перевірка: Compose UI-тести `arSessionSetup_newDesignOpensTheArSession_*`, `arSessionSetup_arSessionStartStates_*`, `arSessionSetup_exitBeforeTheSessionIsReady_*`, `arSessionSetup_arSessionFailure_*`, `arSessionSetup_screenStaysOnDuringArDesignSessions_*`
- [ ] 3.2 Стан сесії лише в процесі (ViewModel у памʼяті, `SavedStateHandle`), без запису в persistent-сховище (БД, файли, налаштування): крок, прогрес і відкритий діалог з текстом переживають перехід у фон; після завершення процесу незбережений дизайн не відновлюється; введений текст не логується. Перевірка: тести `arSessionSetup_backgroundingAndReturningToTheArSession_*`, `arSessionSetup_limitedTrackingInTheEditor_dialogOpenWhenTrackingIsLost`
- [ ] 3.3 Знімок стартового виду: лише памʼять або приватний кеш, видалення при виході з AR-сесії, без передачі в аналітику, звіти й логи. Перевірка: тести `arSessionSetup_startViewSnapshotStaysPrivate_*` (зокрема `snapshotDeletedOnExit`, `snapshotAfterProcessDeath`)

## 4. flutter-dev

- [ ] 4.1 Увесь UI сесії дизайну для iOS і Android поверх AR-перегляду з плагіна AR-мосту: «Starting», помилки, стартова позиція, інструкція, прогрес у відсотках (формат `localization`), підказки трекінгу й «поза сіткою», Restart, «Success», OK, обмежений трекінг з виходом і знімком, збій, доступність. Перевірка: widget-тести `arSessionSetup_*` для кожної вимоги, golden-тести станів
- [ ] 4.2 Стан сесії лише в памʼяті процесу (Riverpod без autoDispose на час екрана), без запису в persistent-сховище: крок, прогрес і діалог переживають фон; після завершення процесу — звичайний запуск; введений текст не логується. Знімок стартового виду — як 3.3, видаляється при виході. Перевірка: тести `arSessionSetup_backgroundingAndReturningToTheArSession_*`, `arSessionSetup_startViewSnapshotStaysPrivate_*`

## 5. ar-dev

- [ ] 5.1 `android/core/ar` і плагін AR-мосту (iOS, Android): сітка від поточного положення (параметри референсу з proposal.md), покриття центром екрана, прогрес без зменшення і без рахунку при обмеженому трекінгу, критерій завершення, детекція «поза сіткою» (3 с, 10 с), горизонтальні й вертикальні поверхні, причини обмеженого трекінгу в спільні значення, знімок стартового виду (лише памʼять чи приватний кеш, API видалення при виході, без логування). Перевірка: тест плагіна й модуля `arSessionSetup_startViewSnapshotStaysPrivate_snapshotDeletedOnExit`, unit-тести `arSessionSetup_surroundingsScanProgress_*`, `arSessionSetup_lookingAwayFromTheScanGrid_*`, `arSessionSetup_startPositionStep_*` на синтетичних позах камери
- [ ] 5.2 Призупинення й відновлення сесії при фоні й дзвінку зі збереженням привʼязок моделей; ознака стану «Ready for placement» і стану трекінгу для `ar-placement` в API модуля. Перевірка: тести `arSessionSetup_trackingGuidanceHints_*`, `arSessionSetup_limitedTrackingInTheEditor_*`, `arSessionSetup_readyForPlacementState_*`

## 6. qa

- [ ] 6.1 Паритетні кейси в `docs/qa/parity/ar-session-setup.md` на фізичних пристроях (AR не працює в емуляторі): iPhone з LiDAR і без, Android з Depth API і без; темна кімната, однотонна стіна, фон, дзвінок, зайнята камера. Перевірка: звіт прогону, кожен сценарій має тест з назвою вимоги
- [ ] 6.2 Рядки `ar-session-setup` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога дельти має рядок

## 7. docs-writer

- [ ] 7.1 Запис у `CHANGELOG.md` під час archive. Перевірка: запис посилається на KAN-30

## Залежності й блокери

- KAN-40 (PR #33, 1.1) блокує надсилання `low_light`, `low_features`, `off_grid`, `ar_session_cancelled` і `ar_session_runtime_failed` у 3.x–5.x; наявні події (`ar_session_ready`, `ar_session_failed`, `ar_tracking_hint_shown` з `slow_down`, `tracking_lost`, `restore_tracking`, `find_position`) не заблоковані.
- `ar-placement` (хвиля 3) стартує зі стану «Ready for placement» і визначає вихід з редактора; тест `arSessionSetup_limitedTrackingInTheEditor_exitWhileTrackingIsLost` залежить від нього.
- Екран, що не гасне під час сканування кімнати, — у `add-room-scan` тим самим PR #33 (KAN-40); ця зміна від нього не залежить.
- Застосування спільних станів до відновленого дизайну — після `design-persistence` (хвиля 4) і ADR-006; на плані скану — після `scan-design-link` (хвиля 5).
- Залежить від `device-support`, `permissions`, `onboarding`, `localization`, `analytics`, `connectivity`.
