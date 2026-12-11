# Tasks: add-localization

Тікет: KAN-24. Гілка: `feat/KAN-24-add-localization`. API-контракт у цій зміні не змінюється, тому окремого PR контракту немає. Назви тестів містять можливість `localization` і назву вимоги, напр. `localization_MeasurementDisplayFormats_imperialValues`.

## 1. architect — рішення без зміни контракту

- [ ] 1.1 Відповісти на відкрите питання про локалізований контент бекенду (каталог, теги, меню, гайд): як клієнт передає бажану мову, де живуть переклади, що повертати без перекладу; перевірка: ADR у `docs/adr/` або коментар у KAN-24 з рішенням, контракт першого релізу не змінено.
- [ ] 1.2 Підтвердити, що `contracts/room-model.schema.json` фіксує метри для всіх вимірів і не містить відформатованих рядків чи одиниць відображення (вимога «Locale-independent saved data»); перевірка: посилання на поле одиниць у схемі в коментарі до PR.

## 2. backend-dev — контент англійською

- [ ] 2.1 Переконатися, що тексти каталогу, тегів, меню й гайду, які віддає бекенд, англійською і не залежать від заголовків мови запиту (вимога «Backend content language»); перевірка: інтеграційний тест `localization_BackendContentLanguage_*` з різними `Accept-Language` повертає однаковий англійський контент.

## 3. android-dev — нативний Android

- [ ] 3.1 Винести всі тексти інтерфейсу, назви категорій, підписи одиниць і тексти пояснень дозволів у ресурси лише англійською; перевірка: lint на захардкоджені рядки без помилок, тест `localization_ExternalizedInterfaceStrings_*` з псевдолокаллю.
- [ ] 3.2 Fallback на англійську і список мов застосунку для Android 13+ лише з підтримуваних мов; перевірка: інструментальні тести `localization_FallbackToEnglish_*` для `en-GB`, `uk-UA`, некоректного тегу і мови застосунку, заданої в системних налаштуваннях.
- [ ] 3.3 Множинні форми й рядки з параметрами через ресурси; перевірка: unit-тести `localization_PluralAndParameterizedStrings_*` для 0, 1, 2 і для тестової мови з формами one/few/many/other.
- [ ] 3.4 Форматування чисел і дат за регіоном, часовим поясом і налаштуванням 24 год, назви місяців мовою інтерфейсу; перевірка: unit-тести `localization_LocaleAwareNumberFormatting_*` і `localization_LocaleAwareDateAndTimeFormatting_*` за сценаріями spec, включно з `uk-UA` і невідомим регіоном.
- [ ] 3.5 Визначення системи одиниць за регіоном (з пріоритетом системного налаштування, якщо воно є) і перерахунок при поверненні в застосунок; перевірка: тести `localization_MeasurementSystemFollowsDeviceRegion_*`.
- [ ] 3.6 Форматування вимірів (m/m²/m³, ft-in/ft²/ft³, прочерк для некоректних значень) для плану, деталей і PDF; перевірка: unit-тести `localization_MeasurementDisplayFormats_*` з точними значеннями зі spec і скриншот-тест плану в обох системах.
- [ ] 3.7 Незалежні від локалі збережені дані й експорт PDF за правилами локалі; перевірка: тести `localization_LocaleIndependentSavedData_*` (зміна регіону й часового поясу після збереження) і `localization_ExportedDocumentsFollowLocaleRules_*`.
- [ ] 3.8 Власні рядки замість системних повідомлень про помилки, системний текст лише в лог; перевірка: тест `localization_PlatformMessagesNotShownVerbatim_systemError`.

## 4. flutter-dev — Flutter (iOS + Android)

- [ ] 4.1 Винести всі тексти інтерфейсу, назви категорій, підписи одиниць і тексти пояснень дозволів (зокрема системні пояснення iOS) у ресурси лише англійською; перевірка: перевірка на захардкоджені рядки в CI без помилок, віджет-тест `localization_ExternalizedInterfaceStrings_*` з псевдолокаллю.
- [ ] 4.2 Fallback на англійську; на iOS вибір мови в налаштуваннях застосунку відсутній, на Android 13+ пропонуються лише підтримувані мови; перевірка: тести `localization_FallbackToEnglish_*` на обох платформах.
- [ ] 4.3 Множинні форми й рядки з параметрами через ресурси; перевірка: тести `localization_PluralAndParameterizedStrings_*`.
- [ ] 4.4 Форматування чисел і дат за регіоном, часовим поясом і налаштуванням 24 год, назви місяців мовою інтерфейсу, однаково на iOS і Android; перевірка: тести `localization_LocaleAwareNumberFormatting_*` і `localization_LocaleAwareDateAndTimeFormatting_*`.
- [ ] 4.5 Система одиниць: на iOS — системне налаштування системи вимірювань, на Android — регіон (або системне налаштування, якщо є); перерахунок при поверненні в застосунок; перевірка: тести `localization_MeasurementSystemFollowsDeviceRegion_*` для обох платформ.
- [ ] 4.6 Форматування вимірів для плану, деталей і PDF; перевірка: тести `localization_MeasurementDisplayFormats_*` зі значеннями зі spec і golden-тест плану в обох системах.
- [ ] 4.7 Незалежні від локалі збережені дані й експорт PDF за правилами локалі; перевірка: тести `localization_LocaleIndependentSavedData_*` і `localization_ExportedDocumentsFollowLocaleRules_*`.
- [ ] 4.8 Власні рядки замість системних повідомлень про помилки; перевірка: тест `localization_PlatformMessagesNotShownVerbatim_systemError`.

## 5. ar-dev — AR-модуль

- [ ] 5.1 AR-підказки стану трекінгу з ресурсів застосунку, а не системним текстом, на iOS і Android; перевірка: тест `localization_PlatformMessagesNotShownVerbatim_arTrackingHint` з мовою пристрою `uk-UA`.
- [ ] 5.2 Підписи вимірів у AR через спільні правила форматування вимірів, а дані `ar_bridge` лишаються в метрах; перевірка: тест `localization_MeasurementDisplayFormats_*` для AR-підписів у метричній і імперській системах.

## 6. qa — паритетні кейси

- [ ] 6.1 Паритетні E2E-кейси за сценаріями `localization` на Android, Flutter iOS і Flutter Android: `en-US`, `en-GB`, `uk-UA`, `de-DE`, невідомий регіон, зміна регіону й часового поясу під час роботи; перевірка: прогін на емуляторах і пристроях, результати в `docs/qa/parity-matrix.md`.
- [ ] 6.2 Прогін псевдолокалізованої збірки на найвужчому підтримуваному екрані (вимога «Layouts tolerate longer translations»); перевірка: звіт з переліком обрізаних чи перекритих елементів, без blocker.
- [ ] 6.3 Порівняти PDF з обох клієнтів для одного скану в регіонах США і Німеччини; перевірка: однакові значення, одиниці й формат дати.

## 7. docs-writer — документація

- [ ] 7.1 Узгодити `docs/PROJECT.md`, розділи 10 і 11 («ресурси uk, en») з рішенням KAN-17 (перший реліз лише `en`, нова мова — лише ресурсами); перевірка: розділи не суперечать spec `localization`.
- [ ] 7.2 Звірити рядки `localization` у `docs/qa/parity-matrix.md` з вимогами spec (по рядку на вимогу) і додати запис `KAN-24` у `CHANGELOG.md`; перевірка: кожна вимога має рядок, запис є в diff PR.

## Workflow follow-up

- Після merge реалізацій `docs-writer` архівує зміну (`/openspec-archive-change add-localization`), і `localization` зʼявляється в `openspec/specs/`.
