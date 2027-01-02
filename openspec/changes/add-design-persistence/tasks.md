# Tasks

Нових операцій API немає. Назви тестів — `designPersistence_<requirementLowerCamel>_<scenario>`, напр. `designPersistence_saveDesignOnDevice_saveOffline`. Тексти — з ресурсів (`localization`), події — з каталогу `analytics` (надсилаються, коли відновлять зріз 5).

Формат файлу, координати, вміст каталогу дизайну й правила читання — `contracts/saved-design/README.md`. Тут їх не повторено.

## Межа між ролями

Щоб Android, Flutter і AR робили одночасно, AR-модулі не знають про файл дизайну, а застосунки — про координати AR-сесії:

| Хто | Дає | Не робить |
| --- | --- | --- |
| `android/core/ar`, `ar_bridge` | **Збереження:** чи готова сесія; знімок сцени — поза кожної моделі відносно місця відліку, габарити, JPEG стартового виду, мініатюра. **Відкриття:** приймає моделі (ключ, файл, поверхня, поза відносно місця відліку), повідомляє, чи можна підтвердити місце, приймає підтвердження; додає модель, довантажену пізніше | Не читає й не пише файлів дизайну, не знає назв і каталогу |
| Застосунок (`android`, `flutter_app`) | Читання й запис `design.json` за схемою, назва, дата, файли, дані каталогу для кожної моделі; відсутні моделі переносить зі старого файлу з тією самою позою | Не рахує координат |

Порядок: 1.1 → одразу 3.1, 4.1 (сховище, без AR) і 5.1 (API й фейки) → 3.2, 3.3, 4.2, 4.3 на фейках паралельно з 5.2–5.5 → зʼєднання на телефонах і вимірювання 6.1.

## 1. architect

- [x] 1.1 Формат збереженого дизайну в `contracts/` з версією, межами значень, правилами читання й прикладами. Виконано (KAN-51): `contracts/saved-design.schema.json`, `contracts/saved-design/README.md`, приклади в `contracts/examples/saved-design/`, пози — `contracts/examples/design-start-place/poses.json`; окремий PR, гілка `feat/KAN-51-design-format`
- [x] 1.2 Правки змерджених змін — KAN-41 (координатор): «Restore session start» і `stage` = `restore_position` (`ar-session-setup`), `design_saved.save_mode` (`analytics`), незбережені зміни, вихід без діалогу й «Save as Copy» на панелі «Editor action panel» (`ar-placement`); без змін `dialog_shown` з `dialog_type` = `discard_changes` не надсилається. Перевірка: KAN-41 змерджено
- [x] 1.3 Відновлення зі стартової позиції замість впізнання місця (KAN-51): дельти `design-persistence`, `ar-session-setup`, `scan-design-link`, `analytics`, виняток в ADR-011. Перевірка: `openspec validate --strict`

## 2. ui-designer

- [ ] 2.1 Макети збереження: «Save» і «Save as Copy» на панелі відкритого дизайну, діалог «Name of design» (порожній, з помилкою довжини, з назвою копії), стан збереження, повідомлення «додайте модель», підказка оглянути кімнату, помилки збереження й нестачі місця з повтором; найбільший шрифт. Перевірка: фрейм на кожен стан, посилання в `docs/design/`
- [ ] 2.2 Макет відновлення: живе зображення камери, знімок стартового виду, за яким легко стати на те саме місце (картка чи напівпрозоре накладання), текст без знімка, підтвердження неактивне й активне, підказка про підлогу, прогрес підготовки моделей, Cancel, повідомлення про відсутні й недоступні моделі; найбільший шрифт. Перевірка: як 2.1

## 3. android-dev

- [ ] 3.1 Сховище дизайнів у приватному каталозі за зразком сховища сканів: один каталог на дизайн, перевірка місця, атомарний запис і перезапис (попередня версія ціла після збою чи завершення процесу), копія зі своїми файлами, повне видалення, читання всіх версій формату; строге читання — непридатний дизайн не відкривається й не падає, ідентифікатор моделі не потрапляє в шлях кешу без перевірки; каталог поза хмарним бекапом і в `device-transfer`. Без AR. Перевірка: unit- й інструментальні тести `designPersistence_saveDesignOnDevice_*`, `designPersistence_saveFailures_*`, `designPersistence_savedDesignContent_olderDesignFormatAfterUpdate`, `designPersistence_savedDesignContent_unknownDataForRecognizingThePlace`, `designPersistence_startPlaceOfADesign_copyHasItsOwnSnapshot`, `designPersistence_savedDesignsStayPrivateOnTheDevice_*`; усі приклади з `contracts/examples/saved-design/`
- [ ] 3.2 Compose, збереження: «Save» з перевірками моделей і готовності, діалог назви (3–30 символів, обрізання, однакові назви), перезапис відкритого дизайну, «Save as Copy» з назвою «Kitchen(1)» і скороченням основи, стан збереження, помилки з повтором, перехід на Designs, `design_saved.save_mode`; ознака незбережених змін за `ar-placement`; текст діалогу переживає фон і завершення процесу (`SavedStateHandle`). Перевірка: Compose UI- і Roborazzi-тести на фейку 5.1 `designPersistence_saveDesignAction_*`, `designPersistence_designName_*`, `designPersistence_saveAnOpenedDesign_*`, `designPersistence_unsavedChangesOfAnOpenedDesign_*`, `designPersistence_saveAndRestoreAreAccessible_*`
- [ ] 3.3 Compose, відкриття з галереї: підготовка моделей з прогресом, знімок, підтвердження місця, повідомлення про відсутні й недоступні моделі, дозавантаження після появи мережі в тій самій сесії, збереження з відсутніми моделями на попередніх місцях. Перевірка: тести на фейку 5.1 `designPersistence_restoreASavedDesignInAr_*`, `designPersistence_modelsMissingOnTheDevice_*`, `designPersistence_modelsRemovedFromTheCatalog_*`, `arSessionSetup_restoreSessionStart_*`
- [ ] 3.4 (зріз 13) Дизайн на скані: посилання на скан і місце відліку на плані, атомарне прибирання цього блоку при видаленні скану, посилання на відсутній скан — дизайн без привʼязки, після збереження — план скану. Перевірка: `designPersistence_savingADesignOnAScan_*`, `designPersistence_designAfterItsScanIsDeleted_*`

## 4. flutter-dev

- [ ] 4.1 Сховище дизайнів (iOS і Android) з правилами 3.1. На iOS: каталог входить у бекап iCloud, файл знімка стартового виду позначено `isExcludedFromBackup` після кожного запису, клас Data Protection не слабший за `NSFileProtectionCompleteUntilFirstUserAuthentication`. Якщо для цього потрібен код Swift — окремий маленький канал, не `ar_bridge`. Без AR. Перевірка: unit-тести з назвами 3.1, тест атрибута файлу на iOS
- [ ] 4.2 UI збереження (iOS і Android), як 3.2; стан діалогу не скидається autoDispose у фоні. Перевірка: widget- і golden-тести на фейку 5.1 з назвами 3.2
- [ ] 4.3 UI відкриття, як 3.3, з доступністю (VoiceOver, TalkBack, найбільший шрифт). Перевірка: widget- і golden-тести на фейку 5.1 з назвами 3.3
- [ ] 4.4 (зріз 13) Дизайн на скані, як 3.4. Перевірка: unit-тести з назвами 3.4

## 5. ar-dev

- [ ] 5.1 **Спершу, малим PR:** API збереження й відкриття в `android/core/ar` і `ar_bridge` (Dart) за таблицею «Межа між ролями» і фейки, що проходять усі стани. Блокує 3.2, 3.3, 4.2, 4.3. Перевірка: тести фейків
- [ ] 5.2 `android/core/ar`: місце відліку в ту саму мить, що й знімок стартового виду, закріплене анкером; готовність (трекінг, підлога); пози відносно місця відліку; режим відкриття з підтвердженням; модель, додана посеред сесії. Перевірка: unit-тести `designPersistence_startPlaceOfADesign_*`, `designPersistence_savedDesignContent_positionsKeepTheirPrecision`, `designPersistence_restoreASavedDesignInAr_*`, `designPersistence_modelsMissingOnTheDevice_connectionRestoredInTheSession`; усі випадки `poses.json`
- [ ] 5.3 `ar_bridge`, iOS: те саме на ARKit. Нефатальні звіти — без назв дизайнів, шляхів і вмісту. Перевірка: тести плагіна з назвами 5.2, усі випадки `poses.json`
- [ ] 5.4 `ar_bridge`, Android: канал до `android/core/ar`. Перевірка: тести каналу
- [ ] 5.5 Мініатюра на обох платформах: знімок камери з моделями без інтерфейсу, прицілу й банерів, при кожному збереженні, без запису в галерею фото. Перевірка: тести `designPersistence_designThumbnail_*`

## 6. qa

- [ ] 6.1 Вимірювання точності на першій робочій збірці разом з техлідом: набір — ADR-011, п. 5. Лише числа, без знімків кімнати. Перевірка: таблиця в `docs/qa/parity/design-persistence.md`, рішення техліда про точність
- [ ] 6.2 Паритетні кейси в `docs/qa/parity/design-persistence.md` на фізичних пристроях (iPhone з LiDAR і без, Android з Depth API і без): збереження, перезапис, копія, вихід без змін, відкриття в тій самій і в іншій кімнаті, моделі без файлу онлайн і офлайн з появою мережі, модель, прибрана з каталогу, нестача місця, завершення процесу під час збереження, відновлення телефона з бекапу (iOS і Android). Перевірка: звіт прогону
- [ ] 6.3 Рядки `design-persistence` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога дельти має рядок

## 7. docs-writer

- [ ] 7.1 Запис у `CHANGELOG.md` під час archive; у примітках до релізу — обмеження бекапу на Android і те, що мініатюри (знімки кімнати) входять у бекап iCloud, а знімки стартового виду — ні; передати це для політики приватності. Перевірка: запис посилається на KAN-35

## Залежності й блокери

- ADR-006 цих задач не блокує (виняток в ADR-011). Від нього залежать автоматичне впізнання місця, його точність і параметр способу відновлення в `ar_session_ready`.
- `ar-placement` («Editor action panel», «Leave the editor»), `ar-session-setup` («Restore session start»), `gallery` («Open a saved design»), `model-catalog` («Downloaded models are cached on the device», «Model version updates»), `connectivity` — передумови 3.2–4.3.
- 3.4 і 4.4 — після `scan-design-link` («Linked design content», «Return to the plan from the editor», «Deleting a scan with linked designs»).
