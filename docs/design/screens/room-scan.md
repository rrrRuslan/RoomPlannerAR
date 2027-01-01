# Сканування кімнати (KAN-112, зріз 8)

Опис для нативного Android і Flutter (iOS і Android). Токени: [`../README.md`](../README.md). Одиниці екрана: dp і sp. **(П)**: пропозиція ui-designer поза специфікацією; будуємо так, техлід може змінити після спроби на телефоні.

## Вимоги й обсяг
`room-scan` (усі вимоги); `device-support` («Scan method by device capability», попередження про точність); `permissions` (камера); `localization` (система вимірювань і формати). Модель результату: `contracts/room-model/`. План збереженого скану (`floor-plan`) тут не описаний.

## Макети (орієнтир)
Секція Scans `3688:19883` файла `jPfoqe0FIzbTQxkrOl3e4c`: [поради](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=3883-22037), [iOS, перша стіна](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=3883-22799), [назва з помилкою](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=3883-20862). Керованого сканування Android у макетах немає.

---

## 1. Спільне

- Перед екраном: порядок і вигляд кроків з [`ar-session.md`](ar-session.md), розд. 1 (сервіси ARCore, камера, «Lower accuracy on this device»).
- Камера на весь екран, портрет; «оверлей» = `background` @75%; тема системна. Екран не гасне від старту сесії до «Scan preview» чи виходу.
- Компоненти: HintCard і pill 80×48 (`ar-session.md`, п. 2.1, 2.2), повідомлення редактора ([`ar-editor.md`](ar-editor.md), розд. 4), повноекранний State (`ar-session.md`, п. 3.8).
- **Starting:** `ar-session.md`, п. 3.1.
- **Помилка запуску:** State «Could not start scanning» **(П)**, «Close other apps that may be using the camera, then try again.», «Retry», «Close» (на вкладку Scans).

## 2. Поради

HintCard по центру з прокруткою. Заголовок `titleMedium` «For the best results…», три рядки (іконка 24, 12, `bodyMedium`). Внизу pill «Cancel» ліворуч, «Start» праворуч (`primary`). Камера видна, сканування ще не йде.

| # | iOS з LiDAR | Android **(П)** | Іконка |
|---|---|---|---|
| 1 | Turn on the lights in your room. | Turn on the lights in your room. | `lightbulb` |
| 2 | Close all the doors to create an enclosed shape. | Walk to each corner of the room. | `door_front` / `directions_walk` |
| 3 | Stand in the center of the room. | Aim where the floor meets the walls. | `pin_drop` |

## 3. iPhone з LiDAR: автоматичне сканування

`RoomCaptureView` сам малює камеру, контури й мініатюрну 3D-модель унизу. Власний coaching RoomPlan вимкнути (`isCoachingEnabled = false`): підказки лише з ресурсів застосунку.

Наше поверх нього:
- «Cancel» ліворуч унизу; «Get Scan» (`primary`) праворуч, **лише після першої стіни** (fade 200 мс);
- до першої стіни HintCard з іконкою телефона **(П)**: «Point the camera at the top edge of a wall»;
- підказки (розд. 5) **повідомленням угорі**, не карткою, щоб не закривати кімнату.

Нічого іншого. «Cancel» виходить одразу. «Get Scan»: обробка (розд. 7).

## 4. Android: сканування за кутами

Однією рукою на ходу: на екрані щонайбільше три керування.

### 4.1 Обведення контуру
- Ліворуч угорі: кругла кнопка `close` 48 на оверлеї (Cancel).
- Внизу по центру: кнопка 68 з внутрішнім колом 56 `primary` і `add` (позначити кут).
- Внизу ліворуч: pill «Undo» (з іконкою `undo`), зʼявляється з першим кутом.
- Угорі під кнопкою закриття: повідомлення **(П)** «Aim at a corner on the floor, then tap +». Поки підлогу не знайдено: «Move your phone slowly over the floor».

**Приціл** по центру екрана, на площині підлоги; стани відрізняються формою **(П)**:

| Стан | Вигляд | Центральна кнопка |
|---|---|---|
| Підлогу не знайдено | пунктирне кільце перед камерою | вигляд неактивної; тап показує підказку про підлогу |
| Можна ставити | суцільне кільце з крапкою | `add` |
| Біля першого кута (≤ 20 см, поріг уточнює `ar-dev`) | **подвійне** кільце, прилипає до кута, короткий відгук | `check`, повідомлення «Tap to close the room» |

Лінії `onImage` мають темний контур `scrim`.

**Сцена:** кути крапками 12 (перший із кільцем), стіни суцільною лінією, від останнього кута до прицілу пунктир. Біля кожної стіни й пунктиру плашка довжини (`surfaceElevated`, `labelLarge`): `3.45 m` чи `11 ft 4 in`.

Помилки кута повідомленням на 4 с:
- замикання з двома кутами: «You need at least 3 corners»;
- стіни перетинаються чи торкаються поза спільним кутом або кут ближче ніж 0,10 м до попереднього: **(П)** «Walls can't cross or be too short»; кут не ставиться.

### 4.2 Контур замкнено
Приціл і «+» зникають, користувач стоїть на місці. Внизу немодальна панель (`surfaceElevated`, верх `lg`, padding 16, не вище 55% екрана, вміст прокручується):
1. «Undo» (text button) і заголовок **(П)** «Room outline ready»;
2. поле **«Wall height»**: метричне одне (`2.50`, суфікс `m`, десяткова клавіатура), імперське два (`8 ft`, `0 in`);
3. список отворів (рядок 48: «Door · 0.90 × 2.10 m», шеврон) і вторинна «Add opening»;
4. «Finish» (Primary, на всю ширину, закріплена внизу).

Помилка під полем (`error`), «Finish» неактивна **(П)**:
- «Enter a height from 1.50 to 6.00 m» / «Enter a height from 4 ft 11 in to 19 ft 8 in»;
- «The walls must be at least as high as the openings».

Перевірка після кожної зміни; порожнє поле теж помилка. «Undo» тут розмикає контур (кути лишаються), далі прибирає останній кут; отвори на зниклих стінах видаляються, повідомлення «Openings on that wall were removed» **(П)**.

### 4.3 Отвори **(П)**
1. «Add opening»: шторка з рядками «Door», «Window», «Opening».
2. Панель ховається, повертаються приціл (на розрахованій площині стіни), «+» і «Undo». Повідомлення: «Aim at one corner of the door, then tap +», далі «Aim at the opposite corner, then tap +» (слово за типом). Прямокутник видно наживо. «close» тут скасовує лише отвір.
3. Шторка з виміряними «Width», «Height», для вікна «Sill height»; значення можна виправити. «Save», «Cancel». Двері й проріз починаються від підлоги.
4. Рядок у списку відкриває ту саму шторку з кнопкою «Delete» (`error`, без підтвердження). Тапати отвір у камері не треба.

Помилки в шторці, «Save» не додає: «The opening must fit on the wall», «Openings can't overlap», «The opening can't be taller than the walls» **(П)**.

## 5. Підказки умов

Одна за раз; зникає, коли умова покращилася (видно щонайменше 1 с). Android: замінює повідомлення кроку, постановка кута під час обмеженого трекінгу неможлива. Позначене не втрачається.

| Умова | Текст |
|---|---|
| Мало світла | Turn on the lights |
| Швидкий рух | Slow down |
| Однотонні поверхні | Point the camera at a surface with more detail |
| Надто близько | Move farther away |
| Надто далеко (лише iOS) **(П)** | Move closer to the wall |
| Відновлення трекінгу | Move your phone slowly |

## 6. Вихід і переривання

**Android, «close» чи «Назад»** з хоча б одним кутом: діалог (M3 / Cupertino) **(П)** «Discard scan?», «The corners you marked will be lost.», дії «Keep scanning», «Discard». Без кутів і на порадах: вихід одразу. Вихід веде на вкладку Scans.

**Переривання** (фон, дзвінок, трекінг втрачено остаточно): непрозорий State **(П)** «Scan interrupted», «Your scan was not saved. Start again.», Primary «Restart», вторинна «Close». Відкриті діалоги й шторки закриваються. «Restart»: одразу сканування без порад.

## 7. Обробка й перегляд

**Обробка:** непрозорий фон, спінер 32, **(П)** «Processing scan».

**Помилка** (зокрема без стін): State **(П)** «Could not process the scan», «Scan the room again slowly, with the lights on.», «Restart», «Close».

**«Scan preview»:** фон `background`, заголовок по центру; ліворуч угорі «Close». План **зверху, 2D**, без 3D-моделі (рішення техліда 2026-12-31, для MVP), вписаний з полями 24: стіни 3 `textPrimary`, двері й прорізи як розриви (двері з дугою), вікна подвійною лінією, обʼєкти iOS прямокутниками `surfaceStrong` з рамкою; довжини стін `labelMedium`. Без масштабування. Під планом «Wall height: 2.50 m» (лише Android). Внизу «Restart» (вторинна) і «Done» (Primary), рівної ширини.
- «Restart»: одразу нове сканування.
- «Close» і Android «Назад»: «Discard scan?», «This scan will be lost.», «Cancel», «Discard».
- iOS: свайп назад вимкнено.

## 8. Назва й збереження

Діалог (`surfaceElevated`, радіус `lg`, над клавіатурою): «Name of scan», «Your scan will be saved in the scan list.», порожнє поле з очищенням (× із зоною 48, ліміт 30, фокус одразу), «Cancel», «Save».

| Стан | Вигляд |
|---|---|
| Коротка назва після «Save» | «The field must contain from 3 to 30 characters» (`error`), рамка `error`; фокус у полі; зникає зі зміною тексту |
| Збереження | спінер 20 у «Save», поле й кнопки неактивні, «Назад» ігнорується |
| Брак місця **(П)** | «Not enough storage space. Free up space and try again.» під полем; назва лишається |
| Інша помилка **(П)** | «Could not save the scan. Please try again.» |
| Успіх | діалог закривається, відкривається план; «Назад» з нього веде на Scans |

«Cancel» і Android «Назад» (коли не зберігається): до того самого перегляду. Офлайн нічим не відрізняється, банерів на екранах сканування немає **(П)**.

## 9. Android «Назад»

| Де | Дія |
|---|---|
| Starting, помилка, поради | Scans |
| Обведення, замкнений контур | п. 6 |
| Позначення чи шторка отвору | скасувати отвір |
| Діалог | закрити («Keep scanning» / «Cancel») |
| Переривання, помилка обробки | «Close» |
| Обробка | ігнорується **(П)** |
| Перегляд | підтвердження відкинути |

Фон під час обробки, перегляду, назви й збереження нічого не втрачає.

## 10. Великий шрифт, малі екрани, доступність

- Усі зони дотику щонайменше 48×48; тексти переносяться, картки, State, діалоги й шторки прокручуються, головні кнопки досяжні.
- `fontScale` > 1,3 або ширина < 360: пара кнопок внизу стає одна під одною (головна зверху); на обведенні «+» (до 96) над «Undo». Панель п. 4.2 може займати до 75%, імперські поля одне під одним.
- Dark: ті самі розкладки; лінії в камері однакові в обох темах.
- Порядок фокуса: «close», повідомлення, «Undo», «+»; у панелі: «Undo», заголовок, висота, отвори, «Add opening», «Finish». Камера прихована.
- Підписи: «Cancel scan», «Mark corner», «Close room», «Undo last corner»; неактивні озвучуються як disabled.
- Оголошення без переносу фокуса **(П)**: повідомлення й підказки; «Floor found»; «Corner {n} marked», з другого кута ще «Wall length {length}»; «Ready to close the room»; помилки полів; «Processing scan». Помилки й переривання переносять фокус на заголовок.
- План у перегляді: один вузол «Room plan, {n} walls, {n} doors, {n} windows» (множина за `localization`).
- «Зменшити рух»: без fade і пульсацій.

## 11. Іконки (Material filled)
Є: `close`, `add`, `check`, `lightbulb`, `speed`, `texture`. Нові: `undo`, `door_front`, `directions_walk`, `pin_drop`, `chevron_right` (є лише в каталозі й гайді; перенести в `core/ui`).
