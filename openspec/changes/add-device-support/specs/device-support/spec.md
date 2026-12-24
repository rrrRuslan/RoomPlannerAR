## ADDED Requirements

### Requirement: Minimum OS versions
Застосунок SHALL встановлюватися й запускатися на iOS 17 і новіших та на Android 10 (API 29) і новіших. На старіших версіях ОС магазин MUST NOT пропонувати встановлення. Ця вимога — єдине джерело мінімальних версій ОС для всіх можливостей (рішення KAN-17, документується в ADR-009).

#### Scenario: iPhone with iOS 17 installs the app
- GIVEN iPhone з iOS 17.0
- WHEN користувач відкриває сторінку застосунку в App Store
- THEN застосунок доступний для встановлення і після встановлення запускається

#### Scenario: iPhone with iOS 16 cannot install the app
- GIVEN iPhone з iOS 16
- WHEN користувач відкриває сторінку застосунку в App Store
- THEN магазин повідомляє, що застосунок потребує новішої версії iOS, і не встановлює його

#### Scenario: Android 10 phone installs the app
- GIVEN Android-телефон з Android 10 (API 29) і підтримкою ARCore
- WHEN користувач відкриває сторінку застосунку в Google Play
- THEN застосунок доступний для встановлення і після встановлення запускається

#### Scenario: Android 9 phone cannot install the app
- GIVEN Android-телефон з Android 9 (API 28)
- WHEN користувач шукає застосунок у Google Play
- THEN магазин позначає застосунок як несумісний з пристроєм і не встановлює його

### Requirement: Phones only
Застосунок SHALL бути розрахований лише на телефони, без окремого макета для планшетів. Android-планшети MUST бути виключені з розповсюдження. iOS-збірка підтримує лише iPhone; встановлення на iPad у режимі сумісності, яке надає iOS, прийнятне й не відсікається (рішення KAN-17 і 2026-12-14, ADR-009).

#### Scenario: Android tablet is excluded from distribution
- GIVEN Android-планшет з ARCore і Android 10+
- WHEN користувач шукає застосунок у Google Play
- THEN магазин не пропонує застосунок для цього пристрою

#### Scenario: iOS build targets iPhone only
- GIVEN збірка застосунку для App Store
- WHEN перевіряються підтримувані сімейства пристроїв збірки
- THEN єдиним підтримуваним сімейством є iPhone, без макета й налаштувань орієнтацій для iPad

#### Scenario: iPad runs the iPhone app in compatibility mode
- GIVEN iPad з iOS 17+ і підтримкою ARKit
- WHEN користувач встановлює застосунок з App Store і запускає його
- THEN застосунок працює в режимі сумісності для iPhone, який надає iOS, з телефонним макетом у портретній орієнтації
- AND застосунок не блокує запуск і не показує окремого планшетного макета, а режими визначаються профілем можливостей пристрою

### Requirement: Portrait orientation only
Усі екрани застосунку, зокрема AR-екрани й сканування, SHALL показуватися лише в портретній орієнтації. Поворот телефона MUST NOT змінювати макет екрана чи переривати AR-сесію (рішення KAN-17, документується в ADR-009).

#### Scenario: Rotating the phone on a regular screen
- GIVEN користувач на головному екрані
- WHEN він повертає телефон в альбомну орієнтацію
- THEN екран лишається в портретній орієнтації без перебудови макета

#### Scenario: Rotating the phone during an AR session
- GIVEN триває AR-сесія розміщення моделей або сканування
- WHEN користувач повертає телефон в альбомну орієнтацію
- THEN інтерфейс лишається портретним, AR-сесія не перезапускається, розміщені моделі й прогрес сканування зберігаються

### Requirement: On-device AR support detection
Застосунок SHALL визначати AR-підтримку на пристрої, без акаунта і без мережі там, де платформа це дозволяє, і будувати з неї профіль можливостей: підтримка AR, дизайни, скани, методи сканування, оклюзія. Профіль MUST перевірятися повторно перед кожним входом в AR.

#### Scenario: Supported iPhone is detected offline
- GIVEN iPhone з iOS 17 і підтримкою AR-трекінгу без підключення до мережі
- WHEN застосунок запускається
- THEN профіль можливостей визначено без мережі, і AR-функції доступні відповідно до профілю

#### Scenario: Android with ARCore services is detected offline
- GIVEN Android-телефон з підтримкою ARCore і встановленими актуальними сервісами ARCore без підключення до мережі
- WHEN застосунок запускається
- THEN профіль можливостей визначено без мережі, і AR-функції доступні відповідно до профілю

#### Scenario: Android without ARCore services cannot be checked offline
- GIVEN Android-телефон без встановлених сервісів ARCore і без підключення до мережі, підтримку AR якого платформа без мережі не визначає
- WHEN користувач запускає дію входу в AR
- THEN показується офлайн-стан з поясненням, що для перевірки AR потрібен інтернет, і дією «Retry», а не стан «пристрій не підтримується»
- AND після появи мережі «Retry» повторює перевірку і далі діє за її результатом

#### Scenario: Android check is still in progress
- GIVEN Android-телефон, перевірка AR-підтримки якого ще не завершилась
- WHEN показується головний екран
- THEN збережені елементи показуються, а дії входу в AR перебувають у стані завантаження, поки перевірка не завершиться

#### Scenario: Android check ends without a result while online
- GIVEN Android-телефон з мережею, перевірка AR-підтримки якого завершилась без результату
- WHEN користувач запускає дію входу в AR
- THEN застосунок повторює перевірку і далі діє за її результатом, а за повторної невдачі показує стан помилки з дією «Retry»

#### Scenario: AR services removed while the app was in background
- GIVEN Android-телефон, на якому після запуску застосунку видалили сервіси ARCore
- WHEN користувач запускає дію входу в AR
- THEN застосунок виявляє відсутність сервісів і переходить до їх встановлення замість спроби відкрити AR

### Requirement: ARCore services install and update on Android
На Android-телефоні з підтримкою ARCore застосунок SHALL перед входом в AR перевіряти, що сервіси ARCore встановлені й актуальні, і, якщо ні, пропонувати їх встановити чи оновити лише з Google Play, через офіційний механізм встановлення ARCore і за згодою користувача, без сторонніх джерел і прямих посилань на файли. Відмова чи невдача MUST NOT блокувати функції без AR.

#### Scenario: Services not installed and user accepts
- GIVEN Android-телефон з підтримкою ARCore без встановлених сервісів ARCore і з мережею
- WHEN користувач запускає новий дизайн або скан
- THEN застосунок пропонує встановити сервіси ARCore, після встановлення повертає користувача в застосунок і відкриває AR-сесію

#### Scenario: Services outdated
- GIVEN Android-телефон із застарілою версією сервісів ARCore і з мережею
- WHEN користувач запускає дію входу в AR
- THEN застосунок пропонує оновити сервіси і після оновлення відкриває AR-сесію

#### Scenario: User declines installation
- GIVEN застосунок запропонував встановити сервіси ARCore
- WHEN користувач відмовляється
- THEN AR-сесія не відкривається, користувач повертається на попередній екран з поясненням, що для AR потрібні сервіси ARCore, і може повторити спробу пізніше
- AND збережені дизайни й скани лишаються доступними для перегляду

#### Scenario: Installation fails
- GIVEN користувач погодився встановити сервіси ARCore
- WHEN встановлення завершується помилкою
- THEN застосунок показує стан помилки з дією «Retry» і не відкриває AR-сесію

#### Scenario: Update needed while offline
- GIVEN Android-телефон із застарілими сервісами ARCore і без підключення до мережі
- WHEN користувач запускає дію входу в AR
- THEN застосунок показує офлайн-стан з поясненням, що для оновлення сервісів AR потрібен інтернет, і дією «Retry»
- AND після появи мережі «Retry» запускає оновлення

#### Scenario: iOS needs no extra services
- GIVEN iPhone з підтримкою AR-трекінгу
- WHEN користувач запускає дію входу в AR
- THEN AR-сесія відкривається без кроку встановлення додаткових сервісів

### Requirement: AR requirement declared in stores
Збірки для магазинів SHALL декларувати AR як обовʼязкову вимогу до пристрою: у Google Play застосунок публікується як «AR Required», в App Store збірка вимагає підтримки ARKit. Магазин MUST NOT пропонувати застосунок пристроям без AR-підтримки.

#### Scenario: Google Play listing is AR Required
- GIVEN Android-телефон з Android 10+, модель якого відсутня в списку ARCore-сумісних пристроїв
- WHEN користувач шукає застосунок у Google Play
- THEN магазин позначає застосунок як несумісний з пристроєм і не встановлює його

#### Scenario: Google Play installs ARCore services with the app
- GIVEN ARCore-сумісний Android-телефон без сервісів ARCore
- WHEN користувач встановлює застосунок з Google Play
- THEN магазин встановлює сервіси ARCore разом із застосунком

#### Scenario: App Store build requires ARKit
- GIVEN збірка застосунку для App Store
- WHEN перевіряються оголошені вимоги до пристрою
- THEN збірка вимагає підтримки ARKit

### Requirement: Unsupported device state
Якщо пристрій не підтримує AR, застосунок SHALL показувати стан «пристрій не підтримується» замість входу в AR, з поясненням причини, і MUST NOT пропонувати встановлення сервісів AR. Застосунок не падає, а функції без AR лишаються доступними. На iOS цей стан — захисна гілка: усі iPhone з iOS 17 підтримують AR-трекінг, тож її перевіряють лише тестом з підробленим профілем.

#### Scenario: Android phone not capable of ARCore
- GIVEN Android-телефон, модель якого відсутня в списку ARCore-сумісних пристроїв, а застосунок потрапив на нього в обхід фільтра магазину
- WHEN користувач запускає новий дизайн або скан
- THEN показується стан «пристрій не підтримується» з поясненням, що AR недоступний на цьому пристрої, без пропозиції встановити сервіси ARCore

#### Scenario: iPhone without AR tracking support
- GIVEN профіль можливостей iPhone повідомляє, що AR-трекінг світу не підтримується (захисна гілка, перевіряється з підробленим профілем)
- WHEN користувач запускає новий дизайн
- THEN показується стан «пристрій не підтримується» замість AR-сесії

#### Scenario: Unsupported result known on device offline
- GIVEN пристрій без підтримки AR, для якого цей результат визначено на пристрої, і без мережі
- WHEN користувач запускає дію входу в AR
- THEN показується стан «пристрій не підтримується», а не офлайн-стан

### Requirement: Designs mode on every supported device
Режим дизайнів (розміщення 3D-моделей в AR) SHALL бути доступним на кожному пристрої з підтримкою AR, незалежно від LiDAR чи Depth API.

#### Scenario: iPhone with LiDAR
- GIVEN iPhone з LiDAR
- WHEN користувач відкриває головний екран
- THEN доступні вкладка дизайнів і дія створення нового дизайну

#### Scenario: iPhone without LiDAR
- GIVEN iPhone без LiDAR з підтримкою AR-трекінгу
- WHEN користувач відкриває головний екран
- THEN доступні список збережених дизайнів і дія створення нового дизайну

#### Scenario: Android phone with ARCore
- GIVEN Android-телефон з підтримкою ARCore, з Depth API або без нього
- WHEN користувач відкриває головний екран
- THEN доступні вкладка дизайнів і дія створення нового дизайну

#### Scenario: Designs mode while ARCore services are missing
- GIVEN ARCore-сумісний Android-телефон без актуальних сервісів ARCore
- WHEN користувач відкриває головний екран
- THEN вкладка дизайнів і дія створення нового дизайну лишаються видимими, а запуск дизайну веде до встановлення чи оновлення сервісів ARCore

#### Scenario: Designs mode offline
- GIVEN пристрій з підтримкою AR без підключення до мережі
- WHEN користувач відкриває головний екран
- THEN вкладка дизайнів показує локально збережені дизайни або порожній стан, а дія створення нового дизайну лишається доступною

### Requirement: Scans mode availability
Режим сканів SHALL бути доступним на iPhone з LiDAR і на кожному Android-телефоні з підтримкою ARCore. На iPhone без LiDAR режим сканів MUST бути прихованим повністю, разом з усіма діями, що потребують скану.

#### Scenario: iPhone with LiDAR shows scans
- GIVEN iPhone з LiDAR
- WHEN користувач відкриває головний екран
- THEN показуються вкладки Designs і Scans, і зі вкладки Scans можна почати нове сканування

#### Scenario: iPhone without LiDAR hides scans
- GIVEN iPhone без LiDAR
- WHEN користувач відкриває головний екран
- THEN вкладки Scans і перемикача Designs / Scans немає, лічильник сканів не показується, а основна дія — лише створення нового дизайну
- AND жоден екран не пропонує почати скан чи привʼязати дизайн до скану

#### Scenario: Android phone without Depth API shows scans
- GIVEN Android-телефон з підтримкою ARCore без Depth API
- WHEN користувач відкриває головний екран
- THEN показуються вкладки Designs і Scans, і зі вкладки Scans можна почати нове сканування

#### Scenario: Scans tab while ARCore services are missing
- GIVEN ARCore-сумісний Android-телефон без актуальних сервісів ARCore
- WHEN користувач починає нове сканування зі вкладки Scans
- THEN вкладка Scans лишається видимою, а запуск сканування веде до встановлення чи оновлення сервісів ARCore

#### Scenario: Scans tab offline
- GIVEN пристрій з доступним режимом сканів без підключення до мережі
- WHEN користувач відкриває вкладку Scans
- THEN вкладка показує локально збережені скани або порожній стан і дозволяє почати нове сканування

### Requirement: Scan method by device capability
Метод сканування SHALL визначатися можливостями пристрою. На iPhone з LiDAR — автоматичне сканування кімнати. На Android кероване сканування по кутах SHALL бути доступним на кожному пристрої з ARCore (рішення KAN-17). Автоматичне сканування з глибини MUST NOT пропонуватися без Depth API. Чи пропонується воно з Depth API, визначає ADR-006; до його прийняття ця вимога цього не встановлює.

#### Scenario: iPhone with LiDAR scans automatically
- GIVEN iPhone з LiDAR
- WHEN користувач починає нове сканування
- THEN запускається автоматичне сканування кімнати без вибору методу

#### Scenario: Android without Depth API offers guided capture only
- GIVEN Android-телефон з ARCore без Depth API
- WHEN користувач починає нове сканування
- THEN запускається кероване сканування по кутах, а автоматичний режим не пропонується

#### Scenario: Android with Depth API keeps guided capture
- GIVEN Android-телефон з ARCore і Depth API
- WHEN користувач починає нове сканування
- THEN кероване сканування по кутах доступне так само, як на пристрої без Depth API

### Requirement: Depth-dependent occlusion
Оклюзія віртуальних моделей реальними обʼєктами SHALL вмикатися лише на пристроях з даними глибини середовища: iPhone з LiDAR і Android з Depth API. Без них оклюзію, зокрема оклюзію людьми, MUST бути вимкнено, а розміщення моделей MUST працювати без неї.

#### Scenario: iPhone with LiDAR occludes models
- GIVEN iPhone з LiDAR і модель, розміщена за реальним предметом
- WHEN користувач дивиться на модель через камеру
- THEN частину моделі, закриту реальним предметом, не видно

#### Scenario: iPhone without LiDAR places models without any occlusion
- GIVEN iPhone без LiDAR
- WHEN користувач розміщує модель в AR, а перед нею проходить людина або стоїть реальний предмет
- THEN модель ставиться на знайдену площину і завжди малюється поверх зображення камери, без оклюзії предметами чи людьми

#### Scenario: Android with Depth API occludes models
- GIVEN Android-телефон з Depth API і модель, розміщена за реальним предметом
- WHEN користувач дивиться на модель через камеру
- THEN частину моделі, закриту реальним предметом, не видно

#### Scenario: Android without Depth API places models without occlusion
- GIVEN Android-телефон з ARCore без Depth API
- WHEN користувач розміщує модель в AR
- THEN модель ставиться на знайдену площину без оклюзії, без помилок і без пропозиції увімкнути оклюзію

#### Scenario: Depth becomes unavailable during a session
- GIVEN пристрій із заявленою підтримкою глибини, на якому дані глибини не вдалося ввімкнути або вони зникли під час сесії
- WHEN користувач розміщує чи переглядає моделі
- THEN сесія триває без оклюзії, без повідомлення про помилку і без втрати розміщених моделей

### Requirement: Lower-accuracy warning eligibility
Одноразове попередження про нижчу точність SHALL бути потрібним лише на пристроях без даних глибини (iPhone без LiDAR, Android без Depth API): один раз на встановлення, перед першою AR-сесією, доки користувач його не підтвердить. Одне підтвердження діє і для дизайнів, і для сканів. На Android наявність Depth API відома лише після надання доступу до камери. На iPhone з LiDAR і Android з Depth API попередження MUST NOT показуватися.

#### Scenario: First AR session on iPhone without LiDAR
- GIVEN iPhone без LiDAR, на якому попередження ще не підтверджували
- WHEN користувач уперше запускає новий дизайн
- THEN попередження про нижчу точність потрібне і показується до початку розміщення моделей

#### Scenario: First AR session on Android without Depth API
- GIVEN Android-телефон з ARCore без Depth API, доступ до камери надано, попередження ще не підтверджували
- WHEN користувач уперше запускає новий дизайн або скан
- THEN те саме попередження про нижчу точність потрібне і показується до початку AR-сесії

#### Scenario: Android depth support is unknown before camera access
- GIVEN Android-телефон з ARCore, доступ до камери ще не надано
- WHEN визначається профіль можливостей
- THEN наявність Depth API невідома, і рішення, чи потрібне попередження, не приймається
- AND після надання доступу профіль перевіряється знову, перед AR-екраном, і рішення приймається за ним

#### Scenario: Warning already acknowledged
- GIVEN пристрій без даних глибини, на якому користувач уже підтвердив попередження
- WHEN користувач запускає новий дизайн або скан
- THEN попередження не показується

#### Scenario: One acknowledgement covers designs and scans on Android
- GIVEN Android-телефон з ARCore без Depth API, на якому користувач підтвердив попередження перед першим дизайном
- WHEN користувач уперше запускає скан
- THEN попередження не показується повторно

#### Scenario: App closed before acknowledgement
- GIVEN попередження показано на пристрої без даних глибини, але не підтверджено
- WHEN користувач закриває застосунок і знову запускає AR-сесію
- THEN попередження показується знову

#### Scenario: iPhone with LiDAR never gets the warning
- GIVEN iPhone з LiDAR
- WHEN користувач проходить онбординг і запускає перший дизайн
- THEN жодного попередження про нижчу точність чи обмежені функції не показується

#### Scenario: Android with Depth API never gets the warning
- GIVEN Android-телефон з ARCore і Depth API
- WHEN користувач уперше запускає новий дизайн або скан
- THEN попередження про нижчу точність не показується

#### Scenario: Warning eligibility offline
- GIVEN пристрій без даних глибини без підключення до мережі, на якому попередження ще не підтверджували
- WHEN користувач уперше запускає AR-сесію
- THEN попередження потрібне і показується так само, як з мережею

### Requirement: Consistent capability rules across clients
Нативний Android, Flutter Android і Flutter iOS SHALL застосовувати однакові правила профілю можливостей, тож на тому самому пристрої вони показують ті самі режими, методи сканування, оклюзію й стани.

#### Scenario: Native and Flutter on the same Android phone
- GIVEN той самий Android-телефон з ARCore без Depth API, на якому встановлено нативний і Flutter-застосунок
- WHEN користувач відкриває головний екран і починає сканування в кожному з них
- THEN обидва показують вкладку Scans і лише кероване сканування по кутах, без оклюзії

#### Scenario: Flutter iOS on iPhone without LiDAR
- GIVEN Flutter-застосунок на iPhone без LiDAR
- WHEN користувач відкриває головний екран
- THEN режим сканів приховано, як описано для iPhone без LiDAR

#### Scenario: Capability cannot be read by the client
- GIVEN клієнт не отримав від AR-модуля профіль можливостей через помилку
- WHEN користувач запускає дію входу в AR
- THEN клієнт не показує недоступні режими як доступні, повторює визначення профілю і за повторної невдачі показує стан помилки з дією «Retry»
