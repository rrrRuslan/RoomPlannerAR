# Підготовка AR-сесії (KAN-84, зріз 6)

Опис для нативного Android і Flutter (iOS і Android). Figma лише для читання. Токени: [`../README.md`](../README.md). Одиниці: dp і sp. **(П)**: пропозиція ui-designer (тексту, вигляду чи поведінки немає ні в специфікації, ні в макеті). Техлід прийняв їх 2026-12-24 (KAN-84); тексти ще вичитати перед релізом.

## Мета й вимоги OpenSpec
- `ar-session-setup`: «New design opens the AR session», «AR session start states», «Start position step», «Surroundings scan progress», «Looking away from the scan grid», «Exit before the session is ready», «Ready for placement state», «Tracking guidance hints», «Backgrounding and returning to the AR session», «AR session failure», «Screen stays on during AR design sessions», «AR session hints are accessible», «Start view snapshot stays private».
- `permissions` (камера), `device-support` («On-device AR support detection», «ARCore services install and update on Android», «Unsupported device state»), `onboarding` («Lower-accuracy warning before the first AR session»), `gallery` («Create actions on the main screen»).
- Поза зрізом: відновлення дизайну, вирівнювання з планом, обмежений трекінг у редакторі, збій під час запису.

Повʼязані описи: [`gallery.md`](gallery.md) (FAB і спінер, п. 2.1), [`onboarding-and-consent.md`](onboarding-and-consent.md), [`states-error-offline-loading.md`](states-error-offline-loading.md) (компонент State), [`connectivity-banners.md`](connectivity-banners.md).

## Макети
Файл `jPfoqe0FIzbTQxkrOl3e4c`, сторінка `13:8676`, секція New session `489:13756`. Посилання: `https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=<вузол з "-" замість ":">`.

| Стан | Light | Dark |
|---|---|---|
| Попередження про точність | [1207:25701](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1207-25701) | [1207:25189](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1207-25189) |
| Стартова позиція | [1207:25674](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1207-25674) | [1056:48319](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1056-48319) |
| Інструкція | [1207:25722](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1207-25722) | [1048:34855](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1048-34855) |
| Сітка, 25% | [1207:25800](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1207-25800) | [1048:34802](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1048-34802) |
| Поза сіткою | [1207:26737](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1207-26737) | [1056:44425](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1056-44425) |
| Restart | [1207:26758](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1207-26758) | [1056:48513](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1056-48513) |
| Швидкий рух | [1207:26779](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1207-26779) | [1056:48560](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1056-48560) |
| Success | [1239:21187](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1239-21187) | [1239:21105](https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR?node-id=1239-21105) |

Макетів не знайдено: перевірка пристрою, пояснення камери, діалоги дозволу, ARCore, «не підтримується», «Starting», помилки запуску й збою, мало світла, мало деталей, «Ready for placement».

---

## 1. Перед AR

Порядок після «Add new design» (або FAB на iPhone без LiDAR):
- iOS: перевірка пристрою → попередження про точність → камера → AR-екран;
- Android **(П)**: перевірка пристрою → сервіси ARCore → камера → попередження про точність → AR-екран. ARCore повідомляє про Depth API лише після дозволу камери, тож показати попередження раніше неможливо. `onboarding` («Lower-accuracy warning before the first AR session») ставив його до камери на обох платформах; техлід прийняв новий порядок 2026-12-24, специфікацію править KAN-83.

Крок, умову якого вже виконано, не показується. До AR-екрана користувач лишається на головному.

### 1.1 Перевірка пристрою
FAB зі спінером, повторні тапи ігноруються: [`gallery.md`](gallery.md), п. 2.1. На iOS перевірка миттєва.

### 1.2 Екран-заслін AR
Повноекранний State ([`states-error-offline-loading.md`](states-error-offline-loading.md)) для станів нижче: фон `background`, ліворуч угорі «Close» (іконка 24, зона 48), по центру іконка 96, заголовок `titleLarge`, пояснення `bodyMedium` `textSecondary`, Primary-кнопка на всю ширину блоку. Прокручується; поля 32. «Close» і «Назад» (Android) повертають на головний екран.

| Стан | Іконка | Заголовок (П) | Пояснення (П) | Дія |
|---|---|---|---|---|
| Перевірка потребує мережі | wifi-off, `textSecondary` | No internet connection | Internet connection is required to check AR support on this device. | Retry |
| Встановлення чи оновлення сервісів потребує мережі | wifi-off | No internet connection | Internet connection is required to install or update Google Play Services for AR. | Retry |
| Перевірка не вдалася (після автоповтору); профіль не отримано | warning, `error` | Something went wrong | AR support could not be checked. Please try again. | Retry |
| Встановлення чи оновлення не вдалося | warning, `error` | Something went wrong | Google Play Services for AR could not be installed. Please try again. | Retry |
| Пристрій не підтримується | заборона (`block`), `textSecondary` | AR is not available | This device does not support AR, so you can't create designs on it. | немає, лише «Close» і Primary «OK» |

«Retry» показує спінер 20 у кнопці, доки триває перевірка; успіх продовжує розпочату дію.

### 1.3 Встановлення й оновлення ARCore (лише Android)
- Пропозицію й згоду показує офіційний механізм ARCore (Google Play). Власного діалогу перед ним немає **(П)**.
- **Триває:** на головному FAB зі спінером (як у п. 1.1), озвучення «Checking AR support». Після повернення зі встановленими сервісами дія продовжується без повторного тапу.
- **Відмова:** головний екран і діалог з однією дією «OK». Заголовок **(П)** «AR services needed», текст **(П)** «To use AR, install Google Play Services for AR. You can try again any time.»
- **Помилка, офлайн:** п. 1.2.

### 1.4 Попередження про нижчу точність
Не входить в онбординг ([`onboarding-and-consent.md`](onboarding-and-consent.md)): показується **над головним екраном, до AR-екрана** (місце в порядку кроків — на початку розд. 1), тому це звичайний діалог (`surfaceElevated`, радіус `lg`, `elevationDialog`, `scrim`), а не glass поверх AR, як на макеті.
- Заголовок `headlineSmall` по центру **(П)** «Lower accuracy on this device».
- Текст `bodyMedium` `textSecondary` по центру **(П)**:
  - iPhone без LiDAR: «Item placement may be less accurate on this device.»
  - Android без Depth API: «Item placement and room scanning may be less accurate on this device.»
- Одна Primary-кнопка «Got it» на всю ширину, мін. 48.
- Android «Назад»: закрити без підтвердження, дія скасовується. Тап поза діалогом: нічого на обох платформах **(П)** для Android.

### 1.5 Пояснення про камеру
Повноекранний екран, фон `background`, поля 32: іконка камери 96 `textSecondary`, 16, заголовок `titleLarge`, 8, текст `bodyMedium` `textSecondary`; Primary «Continue» внизу над safe area + 24. Інших дій і «Close» немає. Прокручується, кнопка закріплена.
- Заголовок **(П)** «Camera access».
- Текст **(П)**: пристрій зі сканами: «RoomPlannerAR uses the camera to show furniture in your room and to scan rooms.»; iPhone без LiDAR: «RoomPlannerAR uses the camera to show furniture in your room.»
- iOS: свайп назад і вниз вимкнено. Android: «Назад» закриває й скасовує дію.
- Далі системний запит. Дозволено: AR-екран. Відмовлено: головний екран, без повідомлень.
- Системний опис призначення iOS затвердив техлід (`add-permissions`, proposal, 2026-12-14): «Camera access lets you scan rooms and place furniture in augmented reality.»

### 1.6 Діалоги камери
Android: M3 `AlertDialog` за токенами; iOS: `CupertinoAlertDialog`. Тексти **(П)**, дії «Open Settings», «Cancel», «OK» зі специфікації.

| Випадок | Заголовок | Текст | Дії |
|---|---|---|---|
| Відмова, запит більше неможливий | Camera access is off | To create a design, allow camera access in Settings. | Cancel; Open Settings |
| Settings не відкрилися, iOS | Turn on the camera | Open Settings, tap RoomPlannerAR, and turn on Camera. | OK |
| Settings не відкрилися, Android | Turn on the camera | Open Settings, then Apps, RoomPlannerAR, Permissions, and allow Camera. | OK |
| Заблоковано політикою | Camera is blocked | Camera access is blocked by restrictions on this device. | OK |

Кнопки Android: text button, «Cancel» і «OK» `textAction`, «Open Settings» `textAction`, праворуч. «Назад» = «Cancel» / «OK». Після повернення із Settings дія сама не запускається.

---

## 2. AR-екран: спільна розкладка

Камера на весь екран, під системні панелі. Лише портрет. Екран не гасне, доки відкритий; після виходу звичайний тайм-аут.

- Статус-бар: світлі іконки, під ним градієнт від `scrim` до прозорого, висота safe area top + 24.
- **Оверлей камери** = `background` @75% (наявне значення README «overlay нижньої панелі»): фон карток і кнопок, тема системна, як на макетах. Blur на iOS допускається, для контрасту не потрібен.
- Верхньої панелі немає. Банер зʼєднання: safe area top + 8, темний варіант; Flutter `BannerInsetScope(extent: 0)`, `darkBanner: true`.

### 2.1 Картка підказки (HintCard)
По центру екрана. Ширина екран − 96, до 320; радіус `lg`; padding 24. Ілюстрація до 144 (іконка: 48), 16, текст `titleMedium` `textPrimary` по центру, без обмеження рядків. Без кнопок; дотики проходять крізь неї. Одночасно одна картка.

### 2.2 Ряд керування
Низ = safe area bottom + 8, поля 16, елементи центровані по вертикалі.
- **Ліворуч «Cancel»** і **праворуч «Skip»**: pill мін. 80×48, радіус `full`, оверлей, `titleMedium` `textPrimary`. Однакової ширини. Pressed: накладення `textPrimary` @12%.
- **Центральна кнопка**: коло 68 з оверлеєм, усередині коло 56.

| Стан центра | Вигляд |
|---|---|
| Активна («Scan», «OK») | внутрішнє коло `primary`, `titleSmall` `onPrimary` |
| Неактивна | внутрішнього заливу немає, текст `textTertiary` |
| Прогрес | дуга 4 `textAction` по краю кола, доріжка `separatorTranslucent`, по центру «25%» `titleSmall` `textPrimary` |
| Restart | внутрішнє коло `primary`, іконка оновлення 24 `onPrimary` |

Дуга кольором `textAction`, а не жовтим макета **(П)**: у Light жовтий на оверлеї поверх темної сцени невидимий (близько 1:1).

---

## 3. Стани AR-екрана

| Стан | Картка | Ліворуч | Центр | Праворуч |
|---|---|---|---|---|
| Starting | спінер (п. 3.1) | Cancel | немає | немає |
| Помилка запуску / збій | повний екран (п. 3.8) | | | |
| Позиція, трекінг не готовий | «Move your phone slowly» | Cancel | Scan, неактивна | Skip, неактивна |
| Позиція, трекінг готовий | стартова позиція | Cancel | Scan | Skip |
| Інструкція 5 с | анімація сітки | Cancel | 0% | немає |
| Сканування | немає | Cancel | прогрес | немає |
| Поза сіткою, 3 с | повернення погляду | Cancel | прогрес | немає |
| Поза сіткою, ще 10 с | пропозиція перезапуску | Cancel | Restart | немає |
| Success | Success | Cancel | OK | немає |

### 3.1 Starting
Непрозорий фон `background`; по центру спінер 32 `textAction`, 16, «Starting» `titleMedium` `textPrimary`. Коли камера й сесія готові, crossfade 200 мс у зображення камери.

### 3.2 Стартова позиція
Картка: ілюстрація людини в центрі (`centerPoint`), «Stand in the center of the room». «Scan» і «Skip» активні лише з установленим трекінгом; поки його немає, замість цієї картки підказка трекінгу (п. 3.6).

### 3.3 Інструкція
5 с. Картка: анімація `initialization.json` (телефон над сіткою, по колу), «Move your phone over the grid to scan the room». Центр показує 0%. «Skip» зникає. Під час обмеженого трекінгу й у фоні відлік стоїть **(П)**. Далі картка зникає (fade 200 мс) і зʼявляється сітка. «Skip» на кроці позиції пропускає інструкцію.

### 3.4 Сітка й прогрес
Сітку рендерить `ar-dev` у сцені (розміри й критерій покриття за ним; референс 4×4 м, 2,5 м перед камерою).
- **Непокрита клітинка:** заливка `scrim`, обведення 1,5 `onImage`. На темній сцені видно білу рамку, на світлій сірий квадрат.
- **Покрита клітинка:** зникає повністю, заливка й обведення (fade 200 мс), видно саму кімнату. Різниця не тримається лише на кольорі.
- **Приціл** по центру екрана **(П)**, за референсом: кільце 24, 2 `onImage` із зовнішнім контуром 1 `scrim`. Декоративний.
- Прогрес: цілі відсотки за `localization`, не зменшується, без трекінгу стоїть.

### 3.5 Погляд поза сіткою
- Через 3 с: картка з іконкою `reply`, **(П)** «Look at the area you've already scanned». Прогрес на місці. Зникає, щойно центр знову на сітці.
- Ще через 10 с: картка з іконкою `hand`, **(П)** «Can't find the grid? Restart the scan.», центр стає Restart. Повернення погляду на сітку прибирає й те, й інше.
- Restart: крок стартової позиції, прогрес 0%, без підтвердження.

Тексти макета («Tracking lost! …», «Still can't get the tracking back?…») не беремо: трекінг тут не втрачено (proposal, відмінність 4).

### 3.6 Підказки трекінгу
Картка з іконкою 48. Замінює картку кроку й підказку «поза сіткою» (її таймери стоять). Після відновлення зникає, повертається картка кроку. Щоб не блимало, видно щонайменше 1 с **(П)**. Сітка лишається видимою, прогрес стоїть.

| Причина | Іконка | Текст |
|---|---|---|
| Швидкий рух | `speed` | Slow down |
| Мало світла | `lightbulb` | **(П)** Turn on the lights |
| Мало деталей | `texture` | **(П)** Point the camera at a surface with more detail |
| Ініціалізація, відновлення | телефон (`screen_rotation_alt`) | **(П)** Move your phone slowly |

### 3.7 Success і «Ready for placement»
- На 100%: картка з іконкою `success`, «Success»; центр «OK». Поява: fade + scale 0,9→1, 200 мс.
- Після «OK»: картка й керування зникають (fade 200 мс), зʼявляється картка **(П)** «Your scene is ready» на 3 с. Далі елементи редактора `ar-placement` (зріз 7a). Інструкції про редактор тут немає.
- До редактора в зрізі 6 лишається тимчасова pill «Close» ліворуч **(П)**, що відкриває головний екран; інакше з iOS-збірки немає виходу.

### 3.8 Помилка запуску й збій сесії
Непрозорий повний екран `background` (камери не видно), State: іконка попередження 96 `error`, заголовок, пояснення, Primary «Retry», під нею Secondary «Close» (проміжок 12). Системних текстів і кодів немає.

| Випадок | Заголовок (П) | Пояснення (П) |
|---|---|---|
| Не запустилася | Could not start AR | Close other apps that may be using the camera, then try again. |
| Зупинилася | AR session stopped | Something went wrong. Please try again. |
| Зупинилася, є незбережені моделі (зі зрізу 7a) | AR session stopped | If you retry, the items you placed will be removed. |

«Retry»: Starting, далі стартова позиція з 0%. «Close» і Android «Назад»: головний екран.

### 3.9 Вихід, фон, повернення
- «Cancel» і Android «Назад» до готовності: одразу головний екран, без підтвердження. iOS: свайп назад вимкнено.
- Повернення з фону чи після дзвінка: камера й картка «Move your phone slowly», доки трекінг не відновиться; потім той самий крок і прогрес. Якщо сесія не відновилася: п. 3.8. Якщо процес завершено: звичайний запуск.
- Знімок стартового виду в цьому зрізі на екрані не показується.

---

## 4. Ассети
З `reference/ios-app/Resources/` (дозволено docs/PROJECT.md, розд. 2): `initialization.json`; `Assets.xcassets/InitialImages/` — `centerPoint`, `reply`, `hand`, `speed`, `update`; `Assets.xcassets/Icons/success`. Іконки й вектори фарбуються `textPrimary`, `success` лишає свої кольори. Решта іконок Material (filled), як у `StateView`.

## 5. Анімація
Картки: fade 200 мс, заміна одна одної crossfade 150 мс. **«Зменшити рух»:** лише fade 100 мс без scale; замість Lottie нерухомий кадр із телефоном над сіткою; клітинки зникають без fade; спінери за системною поведінкою.

## 6. Доступність

### 6.1 Порядок фокуса й озвучення
- AR-екран: картка або стан, «Cancel», центральна кнопка, «Skip». Зображення камери, сітка, приціл та ілюстрації приховані. Екран-заслін: «Close», заголовок, пояснення, дія. Пояснення камери: заголовок, текст, «Continue».
- Кожна нова картка, «Starting», «Success», «Your scene is ready» і помилка оголошуються без переносу фокуса (Android `liveRegion=polite`, iOS announcement). Помилка й екран-заслін переносять фокус на заголовок.
- Підказку після повернення тієї самої причини повторно не озвучувати частіше, ніж раз на 5 с **(П)**.
- Прогрес: роль progress bar, «Scanning progress, 25 percent»; оголошується на 25, 50, 75 **(П)**.
- Центр: «Scan», «OK», «Restart»; неактивні озвучуються як disabled.
- Фокус TalkBack/VoiceOver не скидається при зміні відсотка.

### 6.2 Великий шрифт (200%)
- `fontScale` понад 1,3: центральна кнопка переходить у свій ряд над «Cancel» і «Skip» (проміжок 12); коло росте разом із текстом (68 → до 112). «Cancel» і «Skip» ділять ширину порівну.
- Картка: ширина екран − 32; висота не більша за простір між safe area top і рядом керування (− 16 з кожного боку). Спершу ілюстрація стискається до 64, потім ховається, далі текст прокручується (тоді картка приймає дотики).
- Екрани-заслони, помилки, пояснення камери й діалоги прокручуються, дії досяжні. Нічого не обрізається.

### 6.3 Контраст і зони дотику
| Пара | Light | Dark |
|---|---|---|
| `textPrimary` на оверлеї, найгірша сцена (чорна для Light, біла для Dark) | 10:1 | 10:1 |
| дуга `textAction` на оверлеї, найгірша сцена | 10:1 | 6,7:1 |
| `onPrimary` на `primary` | понад 12:1 | понад 12:1 |

Нових токенів немає. Неактивні кнопки (`textTertiary`) вимога контрасту не охоплює. Усі дії щонайменше 48×48.

## 7. Android і iOS
| | Android (нативний і Flutter) | iOS (Flutter) |
|---|---|---|
| Сервіси ARCore, перевірка з мережею | є | немає |
| «Не підтримується» | реальний стан | лише захисний (тест із підробленим профілем) |
| «Назад» | Cancel / Close (п. 1, 3) | жест вимкнено на AR-екрані й поясненні камери |
| Діалоги | M3 | Cupertino |
| Пояснення камери після відмови | повторюється, доки система дозволяє | одразу діалог Settings |
| Спінери | M3 | `CupertinoActivityIndicator` |

Решта однакова.

## 8. Розбіжності макетів зі специфікацією
- Попередження: «Warning! Without LiDAR…», «Ok», поверх AR. Тут: без назви датчика, «Got it», над головним екраном.
- «Tracking lost!» і «Still can't get the tracking back?» для погляду поза сіткою: замінено (п. 3.5).
- Картка зі знімком стартового виду `1207:27719` — «Limited tracking in the editor», зріз 7a.
- Референс: «Return to previous position…» і блокування Scan/Skip на 2 с не переносяться.
