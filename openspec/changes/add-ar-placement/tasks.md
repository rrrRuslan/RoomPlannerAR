# Tasks

Нових операцій API немає; атрибути розміщення й файли моделей віддає каталог (`add-model-catalog`). Назви тестів — `arPlacement_<requirementLowerCamel>_<scenario>`, напр. `arPlacement_confirmPlacement_modelPlacedOffline`. Тексти — з ресурсів (`localization`), події — наявні з каталогу `analytics`.

## 1. architect

- [x] 1.1 Додати або перевірити в контракті каталогу (окремий PR `architect`, разом із задачею 1.2 `add-app-launch` або після неї) атрибути розміщення: поверхня (підлога, стіна, стеля), «можна ставити на іншу», «на неї можна ставити». Зафіксувати угоди щодо файлів моделей: метри, осі, точка опори, фронт настінної моделі, GLB для Android і USDZ для iOS (розділ 11.1). Перевірка: угоди в `docs/` або ADR, приклад моделі кожного типу в контракті. Виконано: PR #48 (KAN-50), `Placement` і `Dimensions`; угоди зафіксовано в описі схеми `ModelFiles` у `contracts/openapi.yaml`, а не в `docs/` чи ADR; приклади всіх типів — `contracts/examples/catalog-models.json`; чекає апруву техліда

## 2. backend-dev

- [ ] 2.1 Каталог віддає атрибути розміщення для кожної моделі й обидва файли з однаковими габаритами (±1 см) за угодами 1.1. Перевірка: контрактний тест каталогу й перевірка габаритів пари файлів під час публікації моделі

## 3. ui-designer

- [ ] 3.1 Макети редактора: панель у трьох станах; приціл «підходить» і «не підходить», що відрізняються не лише кольором; напівпрозора модель; підсвічена вибрана модель; повідомлення й підказка поверхні; помилки додавання й заміни; діалоги «Discard Changes» і видалення основи з кількістю предметів; найбільший шрифт. Перевірка: фрейм на кожен стан, посилання в `docs/design/`

## 4. android-dev

- [ ] 4.1 Екран редактора (Compose) поверх AR-перегляду з `android/core/ar`: панель у трьох станах, повідомлення, «Discard Changes» лише за незбережених змін (новий і відкритий дизайн), без виходу під час запису, підтвердження видалення основи (множина за `localization`), підказка поверхні, «Done», системне «назад» за станом, доступність. Перевірка: Compose UI- і Roborazzi-тести `arPlacement_editorActionPanel_*` (зокрема «Save as Copy»: `panelOfAnOpenedSavedDesign`, `saveAsCopyHiddenWhileRecording`), `arPlacement_editorActionsForADesignOnAScan_*`, `arPlacement_confirmPlacement_unavailableConfirmationTapped`, `arPlacement_selectAPlacedModel_modelSelectedAndReleased`, `arPlacement_cancelAPendingModel_*`, `arPlacement_deleteASelectedModel_*`, `arPlacement_leaveTheEditor_*` (зокрема `restoredDesignWithoutChanges`, `restoredDesignWithChanges`, `androidBackDuringRecording`), `arPlacement_editorExitDestination_*`, `arPlacement_selectAPlacedModel_gesturesWhileRecording`, `arPlacement_editorControlsAreAccessible_*`
  - Android (KAN-109), зроблено для нового дизайну (зріз 7a): панель у трьох станах («Save», фото, відео й «замінити» недоступні), повідомлення, підказка поверхні, «Discard Changes», «Done», «назад» за станом, обмежений трекінг, доступність; код у `feature:ar-session-setup` (пакет `editor`), тести на `FakeArSession`. Лишилось: предмет на предметі й заміна (7b, зокрема підтвердження видалення основи), запис відео (10), відкритий дизайн і «Save as Copy» (11), дизайн на скані й «Re-align» (13), перевірка на телефоні.
- [ ] 4.2 Навігація: «Ready for placement» → редактор; каталог і вибір заміни (з умовою для основи з предметами чи предмета на основі) і назад без перезапуску сесії; вихід на головний екран; модель на прицілі й вибір переживають фон (`SavedStateHandle`). Перевірка: тести `arPlacement_addAModelFromTheCatalog_*`, `arPlacement_replaceASelectedModel_*`, `arPlacement_editorStateSurvivesInterruptions_*`
  - Android (KAN-109), зроблено: «Ready for placement» → редактор, каталог поверх редактора без перезапуску сесії, вихід на головний екран. Модель на прицілі й вибір тримає сесія у ViewModel, у `SavedStateHandle` їх не записуємо: після завершення процесу дизайн не відновлюється. Лишилось: вибір заміни (7b), перевірка фону на телефоні.

## 5. flutter-dev

- [ ] 5.1 UI редактора у Flutter (iOS і Android) поверх AR-перегляду з плагіна AR-мосту: панель у трьох станах, повідомлення, діалоги виходу й видалення основи, підказка поверхні, «Done», жест «назад» на iOS не закриває редактор, системне «назад» на Android за станом, доступність (VoiceOver, TalkBack, найбільший шрифт). Перевірка: widget- і golden-тести `arPlacement_editorActionPanel_*` (зокрема «Save as Copy»: `panelOfAnOpenedSavedDesign`, `saveAsCopyHiddenWhileRecording`), `arPlacement_editorActionsForADesignOnAScan_*`, `arPlacement_confirmPlacement_unavailableConfirmationTapped`, `arPlacement_selectAPlacedModel_modelSelectedAndReleased`, `arPlacement_cancelAPendingModel_*`, `arPlacement_deleteASelectedModel_*`, `arPlacement_leaveTheEditor_*` (зокрема `restoredDesignWithoutChanges`, `restoredDesignWithChanges`, `androidBackDuringRecording`), `arPlacement_editorExitDestination_*`, `arPlacement_selectAPlacedModel_gesturesWhileRecording`, `arPlacement_editorControlsAreAccessible_*` Стан (KAN-110): зроблено панель у трьох станах, повідомлення, «Discard Changes», «Done», «назад», доступність і golden-тести; діалог видалення основи готовий, але без даних про предмети на ній недосяжний (7b); лишаються «Save as Copy», «Re-align» і поведінка під час запису (зрізи 10, 11, 13).
- [ ] 5.2 Стан редактора (Riverpod) на подіях плагіна: модель на прицілі, вибір, повернення з каталогу й вибору заміни з умовою для основи чи предмета; стан не скидається autoDispose під час переходів і у фоні; помилки додавання й заміни; Retry після збою сесії очищає сцену. Перевірка: тести `arPlacement_addAModelFromTheCatalog_*`, `arPlacement_replaceASelectedModel_*`, `arPlacement_editorStateSurvivesInterruptions_*` Стан (KAN-110): зроблено стан редактора, каталог і назад без перезапуску сесії, помилку додавання, фон і Retry після збою; лишаються вибір заміни й помилка заміни (7b).

## 6. ar-dev

- [ ] 6.1 `android/core/ar`: приціл у центрі (тип поверхні за орієнтацією площини, мінімум 40 × 40 см, 0,8 с), напівпрозора модель, вставка й скасування, вибір довгим натисканням, переміщення поверхнями свого типу, обертання лише підлогових і стельових, без масштабування й фізики, оклюзія з Depth API. Перевірка: unit-тести на синтетичних площинах `arPlacement_placementReticle_*`, `arPlacement_placementSurfaceByModelType_*`, `arPlacement_confirmPlacement_*`, `arPlacement_selectAPlacedModel_*`, `arPlacement_moveAPlacedModel_*`, `arPlacement_rotateAPlacedModel_*`
  - Зроблено в KAN-107: усе з 6.1, крім оклюзії з Depth API та нефатального звіту про збій показу; перевірка на телефоні ще попереду.
- [ ] 6.2 `android/core/ar`: предмет на предметі за атрибутами, лише один рівень, привʼязка до основи, видалення основи разом з предметами (`model_deleted` для кожної), заміна зі збереженням положення, повороту й привʼязки, перестановка предметів на верх нової основи. Перевірка: unit-тести `arPlacement_itemOnItemPlacement_*`, `arPlacement_stackedItemsFollowTheirBase_*`, `arPlacement_deleteASelectedModel_baseWithItemsDeletedAfterConfirmation`, `arPlacement_replaceASelectedModel_replacementOfABaseWithItems`, `arPlacement_replaceASelectedModel_replacementOfAnItemOnABase`
- [ ] 6.3 Плагін AR-мосту, iOS: поведінка 6.1–6.2 на ARKit; оклюзія лише з LiDAR, без оклюзії людьми без LiDAR; події для Dart (очікує вставки, розміщено, вибрано, видалено, замінено, стан прицілу, кількість предметів на основі, помилка показу). Нефатальний звіт про збій показу (тут і в 6.1) — лише `model_id`, версія й тип помилки, без шляхів до файлів, підписаних URL і даних пристрою. Перевірка: тести плагіна з назвами 6.1–6.2 і `arPlacement_occlusionOfPlacedModels_*`. Стан (KAN-108): готово для iOS і Dart частину 6.1: API редактора з фейком, приціл, 0,8 с, поверхні за типом, підтвердження й скасування, вибір, переміщення, обертання, видалення, помилка показу; правила й числа — `flutter_app/packages/ar_bridge/README.md`, «Placement rules», спільні сценарії — `test/fixtures/placement_scenarios.json` плагіна; на iPhone ще не перевірено; лишилося: 6.2, оклюзія (зріз 7b), нефатальний звіт (Firebase відкладено)
- [ ] 6.4 Плагін AR-мосту, Android: редактор з `android/core/ar` для Flutter. Перевірка: тест плагіна, що для тих самих площин і жестів положення моделей збігається з нативним клієнтом. Стан (KAN-107): готово для частини 6.1 — команди, стан, події й помилки з `android/core/ar`, дотики до моделей; `PlacementScenariosTest` програє `placement_scenarios.json` на моделі нативного клієнта; на телефоні ще не перевірено; лишилося: 6.2 (зріз 7b)
- [ ] 6.5 Скріншот-тести масштабу, орієнтації й PBR-матеріалів моделі кожного типу на iOS і Android (розділ 11.1). Перевірка: `arPlacement_modelsAreShownAtRealWorldScale_*` зелені на обох платформах. Стан (KAN-108): на iOS тест звіряє габарити, точку опори й наявність PBR-матеріалу з текстурою синтетичної моделі кожного типу в сцені RealityKit; лишилося: скріншоти й Android

## 7. qa

- [ ] 7.1 Паритетні кейси в `docs/qa/parity/ar-placement.md` на фізичних пристроях: iPhone з LiDAR і без, Android з Depth API і без; підлога, реальні меблі, стіна, стеля, предмет на предметі, оклюзія, габарити рулеткою. Перевірка: звіт прогону
- [ ] 7.2 Офлайн, обмежений трекінг, фон, завершення процесу, помилки показу моделі — на пристроях (adb-mcp) або тестами з підробленими станами. Перевірка: кожен сценарій має тест з назвою вимоги
- [ ] 7.3 Рядки `ar-placement` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога дельти має рядок

## 8. docs-writer

- [ ] 8.1 Запис у `CHANGELOG.md` під час archive. Перевірка: запис посилається на KAN-32

## Залежності й блокери

- 1.1 блокує 2.1, 6.1–6.5. Конвертер GLB → USDZ у CI (розділ 11.1) блокує 2.1 і 6.5.
- `ar-session-setup`, PR #32 («Ready for placement state», «Limited tracking in the editor», «Backgrounding and returning to the AR session», «AR session failure») блокує 4.2, 5.2.
- `model-catalog` («Catalog entry and exit», «Model replacement selection» з умовами заміни з KAN-40, PR #33) блокує 4.2, 5.2.
- `design-persistence` і `media-capture` (хвиля 4) визначають «Save», фото й відео; до них сценарій «Save, photo and video entry points» перевіряє лише наявність дій. Тести KAN-41 залежать від `media-capture` («Editor during recording») і відновлення дизайну (`design-persistence`): вихід з відкритого дизайну й поведінка під час запису. Тести KAN-42 (`arPlacement_editorActionsForADesignOnAScan_*`, `arPlacement_editorExitDestination_*`) залежать від `scan-design-link` («Re-align with the plan», «Return to the plan from the editor»).
- Підказки редактора — `onboarding`; оклюзія — `device-support`; ADR-006 цю зміну не блокує.

## Відкриті питання

- Чи має нефатальний звіт про модель, яку не вдалося показати, містити `error_code` і стек? Тут дозволено лише `model_id`, версію й тип помилки («Add a model from the catalog»), а `analytics` («Non-fatal error reporting») вимагає ще `error_code` і стек. Вирішити до задач 6.1 і 6.3.
