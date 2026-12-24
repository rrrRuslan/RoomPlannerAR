# Tasks

`openapi.yaml` не змінюється, бекенд не зачеплено: AR-сесія працює лише на пристрої. Назви тестів — `arSessionSetup_<requirementInLowerCamel>_<scenario>`, напр. `arSessionSetup_surroundingsScanProgress_scanCompleted`. Тексти — з ресурсів (`localization`), події — за каталогом `analytics`.

## 1. architect

- [ ] 1.1 Значення аналітики — KAN-40, PR #33 в `add-analytics`: `hint` = `low_light`, `low_features`, `off_grid`; `ar_session_cancelled` (`mode`, `stage`); `error_code` = `ar_session_runtime_failed`. Перевірка: PR #33 змерджено, клієнти беруть значення з каталогу
- [ ] 1.2 (KAN-41) Значення `ar_session_cancelled.stage` = `restore_position` — у `add-analytics` хвилі 4. Перевірка: значення є в змердженому каталозі
- [ ] 1.3 (KAN-42) Значення `ar_session_cancelled.stage` = `plan_alignment` — додає `add-analytics` (хвиля 5, `add-scan-design-link` задача 1.2). Перевірка: значення є в змердженому каталозі

## 2. ui-designer

- [ ] 2.1 Макети: «Starting» і помилка запуску, стартова позиція (Scan і Skip неактивні й активні), інструкція, сітка з прогресом, підказка «поза сіткою» і Restart, «Success» з OK, повідомлення про готовність сцени, підказки трекінгу, обмежений трекінг у редакторі з виходом і знімком стартового виду, обмежений трекінг під час запису відео зі зупинкою замість виходу, «Restore position» з Cancel (KAN-41), стан збою сесії; найбільший шрифт. Перевірка: фрейм на кожен стан, посилання в `docs/design/`

## 3. android-dev

- [ ] 3.1 Екран AR-сесії дизайну (модуль `feature:ar-session-setup` або спільний з `ar-placement` — за рішенням android-dev): передумови (`device-support`, `onboarding`, `permissions`) → «Starting» → стартова позиція → сканування оточення → «Ready for placement»; Cancel і системне «назад» до готовності без підтвердження; стани помилки запуску й збою з Retry і Close (у редакторі з моделями — попередження, що Retry їх відкине); у редакторі при невідновленому трекінгу — лише вихід, без перезапуску; екран не гасне лише на цьому екрані. Перевірка: Compose UI-тести `arSessionSetup_newDesignOpensTheArSession_*`, `arSessionSetup_arSessionStartStates_*`, `arSessionSetup_exitBeforeTheSessionIsReady_*`, `arSessionSetup_arSessionFailure_*`, `arSessionSetup_screenStaysOnDuringArDesignSessions_*`
  - Android (KAN-87), зроблено: модуль `feature:ar-session-setup` — стани екрана за `ArSessionState`, стартова позиція, сканування оточення, «Ready for placement» без редактора, помилки з Retry і Close, «назад», екран не гасне; тести на `FakeArSession`. Лишилось: AR-перегляд (ar-dev), перехід з «Add new design» і передумови, редактор, перевірка на телефоні.
- [ ] 3.2 Стан сесії лише в процесі (ViewModel у памʼяті, `SavedStateHandle`), без запису в persistent-сховище (БД, файли, налаштування): крок, прогрес і відкритий діалог з текстом переживають перехід у фон; після завершення процесу незбережений дизайн не відновлюється; введений текст не логується. Перевірка: тести `arSessionSetup_backgroundingAndReturningToTheArSession_*`, `arSessionSetup_limitedTrackingInTheEditor_dialogOpenWhenTrackingIsLost`
  - Android (KAN-87): сесію тримає ViewModel, нічого не зберігається; тестів повернення з фону на пристрої й тестів редактора ще немає.
- [ ] 3.3 Знімок стартового виду: лише памʼять або приватний кеш, видалення при виході з AR-сесії, без передачі в аналітику, звіти й логи; якщо ADR-006 вимагатиме знімок для відновлення — передача в приватні дані дизайну (`design-persistence`). Перевірка: тести `arSessionSetup_startViewSnapshotStaysPrivate_*` (зокрема `snapshotDeletedOnExit`, `snapshotAfterProcessDeath`; `snapshotKeptWithTheDesignWhenAdr006RequiresIt` і `snapshotDeletedWithTheDesign` — після ADR-006; бекап — за `design-persistence`)
- [ ] 3.4 (KAN-41) Режим `restore`: «Starting» → «Restore position» → «Ready for placement» з відновленими моделями без стартової позиції й сканування оточення; Cancel і «назад» без підтвердження; Retry після збою — знову «Starting». Під час запису відео в обмеженому трекінгу — зупинка запису замість виходу. Перевірка: Compose UI-тести `arSessionSetup_restoreSessionStart_*`, `arSessionSetup_limitedTrackingInTheEditor_trackingLimitedWhileRecordingAVideo`
- [ ] 3.5 (KAN-41) Збій сесії під час запису: зупинка й збереження відео (`media-capture`), у стані помилки — «Video saved»; якщо не збережено — спершу діалог «Video not saved» («Try Again»/«Discard»), потім стан помилки з попередженням Retry. Перевірка: Compose UI-тести `arSessionSetup_arSessionFailureWhileRecording_*` (зокрема `sessionFailsWhileRecording`, `sessionFailsWhileRecordingAndTheVideoCannotBeSaved`)
- [ ] 3.6 (KAN-42) Дизайн на скані: запуск з плану з `source` = `scan`; після «Starting» — «Align with plan» замість стартової позиції й сканування оточення; Cancel і «назад» до готовності — на план зі `stage` = `plan_alignment`; у `restore` «Restore position» — вирівнювання за кутами; для сесії з плану Close після збою — на план, Retry — знову до вирівнювання. Кути, мініплан і допуск — за `scan-design-link`. Перевірка: Compose UI-тести `arSessionSetup_planAlignmentSessionStates_*` (зокрема `closeAfterFailureOnAScanDesign`, `retryAfterFailureOnAScanDesign`), `arSessionSetup_newDesignOpensTheArSession_newDesignOnAScan`, `arSessionSetup_startPositionStep_designOnAScanSkipsTheStartPosition`, `arSessionSetup_exitBeforeTheSessionIsReady_cancelDuringPlanAlignment`, `arSessionSetup_restoreSessionStart_linkedDesignRestoredByCorners`

## 4. flutter-dev

- [ ] 4.1 Увесь UI сесії дизайну для iOS і Android поверх AR-перегляду з плагіна AR-мосту: «Starting», помилки, стартова позиція, інструкція, прогрес у відсотках (формат `localization`), підказки трекінгу й «поза сіткою», Restart, «Success», OK, обмежений трекінг з виходом і знімком, збій, доступність. Перевірка: widget-тести `arSessionSetup_*` для кожної вимоги, golden-тести станів
- [ ] 4.2 Стан сесії лише в памʼяті процесу (Riverpod без autoDispose на час екрана), без запису в persistent-сховище: крок, прогрес і діалог переживають фон; після завершення процесу — звичайний запуск; введений текст не логується. Знімок стартового виду — як 3.3, видаляється при виході. Перевірка: тести `arSessionSetup_backgroundingAndReturningToTheArSession_*`, `arSessionSetup_startViewSnapshotStaysPrivate_*`
- [ ] 4.3 (KAN-41) UI режиму `restore`, зупинки запису в обмеженому трекінгу і збою сесії під час запису для iOS і Android, як 3.4–3.5. Перевірка: widget-тести `arSessionSetup_restoreSessionStart_*`, `arSessionSetup_limitedTrackingInTheEditor_trackingLimitedWhileRecordingAVideo`, `arSessionSetup_arSessionFailureWhileRecording_*`
- [ ] 4.4 (KAN-42) Переходи станів для дизайну на скані на iOS і Android, як 3.6 (на iOS при створенні теж кути). Перевірка: widget-тести тих самих назв, що в 3.6, зокрема `arSessionSetup_planAlignmentSessionStates_closeAfterFailureOnAScanDesign`

## 5. ar-dev

- [ ] 5.1 `android/core/ar` і плагін AR-мосту (iOS, Android): сітка від поточного положення (параметри референсу з proposal.md), покриття центром екрана, прогрес без зменшення і без рахунку при обмеженому трекінгу, критерій завершення, детекція «поза сіткою» (3 с, 10 с), горизонтальні й вертикальні поверхні, причини обмеженого трекінгу в спільні значення, знімок стартового виду (лише памʼять чи приватний кеш, API видалення при виході, без логування). Перевірка: тест плагіна й модуля `arSessionSetup_startViewSnapshotStaysPrivate_snapshotDeletedOnExit`, unit-тести `arSessionSetup_surroundingsScanProgress_*`, `arSessionSetup_lookingAwayFromTheScanGrid_*`, `arSessionSetup_startPositionStep_*` на синтетичних позах камери. Стан (KAN-85): готово для Android сітку, покриття, прогрес, завершення, «поза сіткою», відлік інструкції й причини трекінгу (спільні сценарії `android/core/ar/src/test/resources/scene_setup.json`); лишилося: AR-перегляд, знімок стартового виду, плагін, iOS (KAN-86). Стан (KAN-85, крок 1): є API AR-сесії нативного Android з правилами запуску, збоїв і знімка та фейк. Стан (KAN-85, крок 2): AR-перегляд нативного Android на SceneView готовий, на телефоні не перевірено
- [ ] 5.2 Призупинення й відновлення сесії при фоні й дзвінку зі збереженням привʼязок моделей; ознака стану «Ready for placement» і стану трекінгу для `ar-placement` в API модуля. Перевірка: тести `arSessionSetup_trackingGuidanceHints_*`, `arSessionSetup_limitedTrackingInTheEditor_*`, `arSessionSetup_readyForPlacementState_*`. Стан (KAN-85): є стан «Ready for placement» у `SceneSetup` і відповідність станів трекінгу ARCore; лишилася сама сесія разом з AR-переглядом. Стан (KAN-85, крок 1): правила фону, дзвінка й відкликаного дозволу готові в `ArSessionModel`. Стан (KAN-85, крок 2): AR-перегляд викликає ці правила; на телефоні не перевірено; перестворена активність починає підготовку з 0 %
- [ ] 5.3 (KAN-41) Сесія `restore` в `android/core/ar` і плагіні AR-мосту: стан «Restore position» і впізнання місця за ADR-006 (механізм нейтрально, до ADR-006 — заглушка з подією впізнання), перехід у «Ready for placement» з моделями з `design-persistence`. Перевірка: тести `arSessionSetup_restoreSessionStart_restoredDesignBecomesReady`, `arSessionSetup_restoreSessionStart_restoreSessionFails`, `arSessionSetup_restoreSessionStart_retryAfterFailureInARestoredDesign`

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
- KAN-41: 3.4, 4.3, 5.3 залежать від `add-design-persistence` («Restore a saved design in AR») і `add-media-capture` («Editor during recording»); впізнання місця і сценарій `snapshotKeptWithTheDesignWhenAdr006RequiresIt` — від ADR-006; надсилання `restore_position` — від 1.2.
- KAN-42: 3.6 і 4.4 залежать від `add-scan-design-link` («Plan alignment when creating a design», «Restore a linked design», «Return to the plan from the editor»); автоматичне відновлення на iOS — від ADR-006; надсилання `plan_alignment` — від 1.3.
- Залежить від `device-support`, `permissions`, `onboarding`, `localization`, `analytics`, `connectivity`.
