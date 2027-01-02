# Tasks

**Відкладено (техлід, 2027-01-02).** Не починати, доки в каталозі немає моделей з `canBePlacedOnItem`. Назви тестів — `itemStacking_<requirementLowerCamel>_<scenario>`.

## 1. architect

- [ ] 1.1 Узгодити з чинними вимогами: `ar-placement` «Placement surface by model type» (розміщена модель стає поверхнею), «Delete a selected model», «Replace a selected model»; нова версія формату збереженого дизайну з привʼязкою до основи. Перевірка: `openspec validate --strict`, приклад дизайну з предметом на основі

## 2. backend-dev

- [ ] 2.1 В імпорті каталогу є моделі з `canBePlacedOnItem` і `canHoldItems`. Перевірка: контрактний тест каталогу

## 3. ui-designer

- [ ] 3.1 Діалог видалення основи з кількістю предметів. Перевірка: стан описано в `docs/design/`

## 4. android-dev

- [ ] 4.1 Підтвердження видалення основи (множина за `localization`), умова вибору заміни для основи й предмета. Перевірка: тести `itemStacking_deleteABaseWithItems_*`, `itemStacking_replaceABaseOrAStackedItem_*`

## 5. flutter-dev

- [ ] 5.1 Те саме для iOS і Android; діалог уже є з KAN-110, але без даних про предмети недосяжний. Перевірка: widget-тести з назвами 4.1

## 6. ar-dev

- [ ] 6.1 `android/core/ar`: предмет на предметі за атрибутами, один рівень, рух разом з основою, видалення основи з предметами, заміна зі збереженням привʼязки, привʼязка в збереженому дизайні. Перевірка: unit-тести `itemStacking_*`
- [ ] 6.2 Плагін AR-мосту, iOS і Android: те саме; кількість предметів на основі для Dart. Перевірка: спільні сценарії розміщення дають той самий результат

## 7. qa

- [ ] 7.1 Паритетні кейси на телефонах і рядки `item-stacking` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога має рядок і звіт прогону

## 8. docs-writer

- [ ] 8.1 Запис у `CHANGELOG.md` під час archive
