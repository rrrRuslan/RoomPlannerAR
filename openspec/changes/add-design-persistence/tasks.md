# Tasks

Нових операцій API немає. Назви тестів — `designPersistence_<requirementLowerCamel>_<scenario>`, напр. `designPersistence_saveDesignOnDevice_saveOffline`. Тексти — з ресурсів (`localization`), події — з каталогу `analytics`.

## 1. architect

- [ ] 1.1 Вирішити, чи фіксувати формат збереженого дизайну (назва, дата, моделі з ідентифікатором, версією, назвою, атрибутами, положенням у метрах, поворотом і привʼязкою до основи; посилання на мініатюру й дані відновлення) схемою в `contracts/` з версією формату, як `room-model.schema.json`; якщо так — окремий PR. Зафіксувати правила читання: строга перевірка версії формату, межі значень (скінченні положення й повороти, назва 3–30 символів), allowlist-патерн ідентифікатора моделі. Перевірка: рішення в ADR або схема з прикладом дизайну
- [ ] 1.2 Правки змерджених змін — KAN-41 (координатор): «Restore session start» і `stage` = `restore_position` (`ar-session-setup`), `design_saved.save_mode` (`analytics`), незбережені зміни, вихід без діалогу й «Save as Copy» на панелі «Editor action panel» (`ar-placement`); без змін `dialog_shown` з `dialog_type` = `discard_changes` не надсилається. Перевірка: KAN-41 змерджено

## 2. ui-designer

- [ ] 2.1 Макети: «Save» і «Save as Copy» на панелі відкритого дизайну, діалог «Name of design» (порожній, з помилкою довжини, з назвою копії), стан збереження, повідомлення «додайте модель», підказка оглянути кімнату, помилки збереження й нестачі місця з повтором, стан відновлення з прогресом моделей, повідомлення про відсутні й недоступні моделі; найбільший шрифт. Перевірка: фрейм на кожен стан, посилання в `docs/design/`

## 3. android-dev

- [ ] 3.1 Локальне сховище дизайнів у приватному каталозі застосунку; `data_extraction_rules`: каталог дизайнів виключено з `cloud-backup` і включено в `device-transfer` (Android 12+); перевірка місця перед записом, атомарний запис і перезапис (без часткових дизайнів, попередня версія ціла після збою чи завершення процесу), мініатюра окремо від даних, читання старих версій формату, строга десеріалізація за правилами 1.1 (NaN чи Infinity, назва поза 3–30, ідентифікатор моделі поза allowlist — дизайн недоступний без падіння; ідентифікатор не потрапляє в шлях кешу без перевірки), повне видалення. Дизайн на скані: посилання на скан і положення на плані поряд із власними даними відновлення; при видаленні скану — атомарне прибирання посилання, положень на плані й кутів вирівнювання; ідентифікатори сканів — UUID без повторного використання; посилання на неіснуючий скан — дизайн без привʼязки. Перевірка: unit- і інструментальні тести `designPersistence_saveDesignOnDevice_*`, `designPersistence_savingADesignOnAScan_designOnAScan`, `designPersistence_designAfterItsScanIsDeleted_*`, `designPersistence_saveFailures_*`, `designPersistence_savedDesignContent_olderDesignFormatAfterUpdate`, `designPersistence_savedDesignsStayPrivateOnTheDevice_*`
- [ ] 3.2 Compose: «Save» з перевірками моделей і готовності, діалог назви (3–30 символів, обрізання, однакові назви), перезапис відкритого дизайну, «Save as Copy» з назвою «Kitchen(1)» і скороченням основи, стан збереження, помилки з повтором, перехід на Designs, `design_saved.save_mode`; ознака незбережених змін за `ar-placement`; текст діалогу переживає фон і завершення процесу (`SavedStateHandle`). Після збереження з плану скану — план цього скану з вибраним дизайном. Перевірка: Compose UI- і Roborazzi-тести `designPersistence_saveDesignAction_*`, `designPersistence_savingADesignOnAScan_savedFromThePlanOfAScan`, `designPersistence_savingADesignOnAScan_designOnAScanSavedOffline`, `designPersistence_designName_*`, `designPersistence_saveAnOpenedDesign_*`, `designPersistence_unsavedChangesOfAnOpenedDesign_*`, `designPersistence_saveAndRestoreAreAccessible_*`
- [ ] 3.3 Compose: стан відновлення з прогресом моделей, повідомлення про відсутні й недоступні моделі, дозавантаження відсутніх після появи мережі в тій самій сесії, збереження з відсутніми моделями на попередніх місцях. Перевірка: тести `designPersistence_restoreASavedDesignInAr_*`, `designPersistence_modelsMissingOnTheDevice_*`, `designPersistence_modelsRemovedFromTheCatalog_*`

## 4. flutter-dev

- [ ] 4.1 Локальне сховище дизайнів (iOS і Android) з правилами 3.1, зокрема строгою десеріалізацією; на iOS — у каталозі, що входить у бекап iCloud, з класом Data Protection не слабшим за `NSFileProtectionCompleteUntilFirstUserAuthentication`; на Android — `data_extraction_rules` як у 3.1 (виключено з `cloud-backup`, включено в `device-transfer`). Перевірка: unit-тести з назвами 3.1
- [ ] 4.2 UI збереження у Flutter (iOS і Android): «Save», «Save as Copy», діалог назви, перезапис, стан збереження, помилки з повтором, перехід на Designs, незбережені зміни; стан діалогу не скидається autoDispose у фоні. Перевірка: widget- і golden-тести з назвами 3.2
- [ ] 4.3 UI відновлення у Flutter поверх AR-перегляду з плагіна AR-мосту: стан відновлення, повідомлення про відсутні й недоступні моделі, дозавантаження після появи мережі, доступність (VoiceOver, TalkBack, найбільший шрифт). Перевірка: тести з назвами 3.3

## 5. ar-dev

- [ ] 5.1 `android/core/ar`: готовність до збереження, дані відновлення й відновлення на місці за ADR-006, розстановка моделей за збереженими положеннями, поворотами й привʼязками до основ, зокрема моделі, дозавантаженої посеред сесії. Перевірка: unit-тести `designPersistence_savedDesignContent_stackedModelsRestoredWithTheirBase`, `designPersistence_savedDesignContent_positionsKeepTheirPrecision`, `designPersistence_restoreASavedDesignInAr_*`, `designPersistence_modelsMissingOnTheDevice_connectionRestoredInTheSession`
- [ ] 5.2 `android/core/ar` і плагін AR-мосту: мініатюра — знімок камери з моделями без інтерфейсу, прицілу й банерів, при кожному збереженні, без запису в галерею фото. Перевірка: тести `designPersistence_designThumbnail_*`
- [ ] 5.3 Плагін AR-мосту, iOS: 5.1–5.2 на ARKit за ADR-006; події для Dart (готовність до збереження, прогрес моделей, місце впізнано, моделі розставлено, недоступні моделі). Дані відновлення й мініатюра — з класом Data Protection як у 4.1. Нефатальні звіти — без назв дизайнів, шляхів і вмісту. Перевірка: тести плагіна з назвами 5.1–5.2

## 6. qa

- [ ] 6.1 Паритетні кейси в `docs/qa/parity/design-persistence.md` на фізичних пристроях (iPhone з LiDAR і без, Android з Depth API і без): збереження, перезапис, копія, вихід без змін, відновлення в тій самій і в іншій кімнаті, моделі без файлу онлайн і офлайн з появою мережі, модель, прибрана з каталогу, нестача місця, завершення процесу під час збереження, відновлення телефона з бекапу (iOS і Android). Перевірка: звіт прогону
- [ ] 6.2 Рядки `design-persistence` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога дельти має рядок

## 7. docs-writer

- [ ] 7.1 Запис у `CHANGELOG.md` під час archive; у примітках до релізу — обмеження бекапу на Android і те, що мініатюри й дані відновлення (знімки кімнати) входять у бекап iCloud; передати це для політики приватності. Перевірка: запис посилається на KAN-35

## Залежності й блокери

- ADR-006 блокує 5.1, 5.3 і сценарії відновлення на місці в 3.3, 4.3, 6.1; до нього UI перевіряється з підробленими подіями AR.
- 1.1 блокує 3.1 і 4.1; KAN-41 (1.2) блокує 3.2–4.3. Реалізацію (3.x–5.x) не мерджити до merge KAN-41.
- `ar-placement` («Editor action panel», «Leave the editor»), `ar-session-setup` («Restore session start»), `gallery` («Open a saved design»), `model-catalog` («Downloaded models are cached on the device», «Model version updates»), `connectivity` — передумови 3.2–4.3.
- `scan-design-link` (KAN-42): «Linked design content», «Return to the plan from the editor» і «Deleting a scan with linked designs» блокують тести `designPersistence_savingADesignOnAScan_*` (3.1, 3.2, 4.1, 4.2) і `designPersistence_designAfterItsScanIsDeleted_*` (3.1, 4.1).
