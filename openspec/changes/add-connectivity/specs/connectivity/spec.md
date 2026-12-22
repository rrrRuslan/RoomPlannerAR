## ADDED Requirements

### Requirement: Connection state is tracked across the app
Застосунок SHALL визначати, чи має пристрій мережу з доступом до інтернету: при запуску, при кожній зміні мережі й при поверненні на передній план. Стан MUST бути спільним для всіх екранів, і кожен екран MUST бачити однаковий поточний стан. Перемикання між мережами без втрати доступу (Wi-Fi → мобільна мережа) MUST NOT вважатися втратою зʼєднання.

#### Scenario: Launch with connection
- GIVEN пристрій підключений до інтернету
- WHEN користувач запускає застосунок
- THEN стан зʼєднання — «є зʼєднання»
- AND жоден банер зʼєднання не показується

#### Scenario: Launch without connection
- GIVEN на пристрої увімкнено режим польоту
- WHEN користувач запускає застосунок
- THEN стан зʼєднання — «немає зʼєднання»
- AND після splash, якщо зʼєднання немає понад 2 секунди, показується банер «Internet connection lost» (вимога «Connection banners wait for the launch splash»)

#### Scenario: Switching between networks without losing access
- GIVEN застосунок відкритий і підключений через Wi-Fi
- WHEN Wi-Fi вимикається, а мобільна мережа з інтернетом лишається доступною
- THEN стан лишається «є зʼєднання»
- AND банер «Internet connection lost» не показується

#### Scenario: State changed while the app was in background
- GIVEN застосунок згорнуто, коли зʼєднання було
- WHEN зʼєднання зникає і користувач повертає застосунок на передній план
- THEN стан оновлюється до «немає зʼєднання» і показується банер «Internet connection lost»

#### Scenario: Android network without internet access
- GIVEN Android-пристрій підключений до Wi-Fi, для якого система не підтвердила доступ до інтернету (наприклад, неавторизований captive portal)
- WHEN застосунок визначає стан зʼєднання
- THEN стан — «немає зʼєднання»
- AND через 2 секунди показується банер «Internet connection lost»

#### Scenario: iOS network without internet access
- GIVEN iPhone підключений до Wi-Fi без доступу до інтернету, а система не повідомляє, що доступу немає
- WHEN застосунок намагається завантажити дані
- THEN стан лишається «є зʼєднання», і банер «Internet connection lost» не показується
- AND запити, що не вдалися, переходять у стан error з «Retry» згідно з вимогою «Failed loads show offline or error state»

### Requirement: Connection lost banner
Якщо зʼєднання немає понад 2 секунди, застосунок SHALL показати банер «Internet connection lost» угорі будь-якого екрана, включно з повноекранними (відеоплеєр, AR, сканування), крім splash запуску. Банер MUST лишатися до відновлення зʼєднання і MUST NOT закриватися користувачем чи за таймером. Він MUST NOT блокувати решту екрана чи перекривати основні елементи керування. Одночасно показується щонайбільше один банер зʼєднання.

#### Scenario: Connection lost on a regular screen
- GIVEN користувач переглядає каталог і зʼєднання є
- WHEN зʼєднання зникає і не відновлюється понад 2 секунди
- THEN угорі екрана зʼявляється банер «Internet connection lost» з ознакою помилки
- AND кнопки й списки поза банером лишаються доступними

#### Scenario: Short outage does not show the banner
- GIVEN зʼєднання є
- WHEN зʼєднання зникає і відновлюється менш ніж за 2 секунди
- THEN жоден банер зʼєднання не показується

#### Scenario: Banner does not cover primary controls on full-screen screens
- GIVEN користувач сканує кімнату, а основні елементи керування сканування розташовані вгорі екрана
- WHEN показується банер «Internet connection lost»
- THEN банер не перекриває кнопку завершення сканування й інші основні елементи керування, і вони лишаються доступними

#### Scenario: Connection lost on a full-screen screen
- GIVEN користувач дивиться відео гайду в повноекранному плеєрі
- WHEN зʼєднання зникає понад 2 секунди
- THEN банер «Internet connection lost» видно поверх плеєра

#### Scenario: Banner persists across navigation
- GIVEN показано банер «Internet connection lost»
- WHEN користувач переходить на інший екран або повертається назад
- THEN банер лишається видимим на новому екрані, доки зʼєднання немає

#### Scenario: Repeated loss events do not stack banners
- GIVEN показано банер «Internet connection lost»
- WHEN система ще раз повідомляє про відсутність мережі (наприклад, зникла й мобільна мережа)
- THEN на екрані лишається один банер «Internet connection lost»

### Requirement: Connection banners wait for the launch splash
Під час брендового splash (`app-launch`, «Branded splash on cold start») банери зʼєднання MUST NOT показуватися. Відлік 2 секунд без зʼєднання триває і під час splash: якщо на момент його завершення зʼєднання немає понад 2 секунди, банер «Internet connection lost» SHALL зʼявитися одразу після splash. Якщо зʼєднання відновилося до завершення splash, жоден банер не показується.

#### Scenario: Offline splash longer than two seconds
- GIVEN зʼєднання немає від запуску, splash триває понад 2 секунди
- WHEN splash закінчується
- THEN під час splash банера не було, а на наступному екрані одразу показується «Internet connection lost»

#### Scenario: Splash ends before two seconds offline
- GIVEN зʼєднання немає, і splash закінчився (зокрема пропущений дотиком) менш ніж через 2 секунди після втрати
- WHEN минає 2 секунди без зʼєднання
- THEN банер «Internet connection lost» показується на поточному екрані

#### Scenario: Connection returns during the splash
- GIVEN зʼєднання зникло під час splash понад 2 секунди
- WHEN воно відновлюється до завершення splash
- THEN ні «Internet connection lost», ні «Internet connection restored» не показуються

### Requirement: Connection restored banner
Коли зʼєднання відновлюється після показаного банера про втрату, застосунок SHALL замінити його банером «Internet connection restored» з ознакою успіху, який сам ховається за 2–4 секунди. Банер про відновлення MUST NOT показуватися, якщо банера про втрату не було, зокрема після обриву, коротшого за 2 секунди. Якщо зʼєднання знову зникає, поки банер видно, він MUST одразу ховатися, а далі діє правило банера про втрату.

#### Scenario: Connection restored after loss
- GIVEN показано банер «Internet connection lost»
- WHEN зʼєднання відновлюється
- THEN банер про втрату зникає і зʼявляється банер «Internet connection restored»
- AND через 2–4 секунди банер про відновлення ховається сам

#### Scenario: No restored banner without previous loss
- GIVEN застосунок запущено з наявним зʼєднанням
- WHEN система повідомляє, що мережа доступна
- THEN жоден банер зʼєднання не показується

#### Scenario: Connection lost again while restored banner is visible
- GIVEN показано банер «Internet connection restored»
- WHEN зʼєднання знову зникає, поки банер ще видно, і не відновлюється понад 2 секунди
- THEN банер про відновлення одразу ховається
- AND через 2 секунди показується банер «Internet connection lost», який лишається до наступного відновлення

#### Scenario: Restored while the app was in background
- GIVEN застосунок згорнуто з показаним банером «Internet connection lost»
- WHEN зʼєднання відновлюється і користувач повертає застосунок на передній план
- THEN банер про втрату зникає, а банер «Internet connection restored» показується і сам ховається

### Requirement: Connection banners are accessible
Банери зʼєднання SHALL розташовуватися в безпечній зоні екрана й не перекриватися системними елементами. Текст MUST повністю показуватися при збільшеному системному шрифті. Ознака помилки чи успіху MUST передаватися не лише кольором, а й іконкою та текстом. Поява банера MUST озвучуватися програмою читання з екрана, не забираючи фокус з поточного елемента. Тексти банерів і станів беруться з мовних ресурсів за вимогою `localization` «Externalized interface strings».

#### Scenario: Banner on a phone with a display cutout
- GIVEN телефон з вирізом камери або Dynamic Island
- WHEN показується банер зʼєднання
- THEN банер повністю видно під вирізом, він не перекриває рядок стану

#### Scenario: Large system font
- GIVEN у системі вибрано найбільший доступний розмір шрифту
- WHEN показується банер «Internet connection restored»
- THEN текст банера видно повністю, без обрізання й трикрапки

#### Scenario: iOS VoiceOver announcement
- GIVEN на iPhone увімкнено VoiceOver
- WHEN зʼєднання зникає
- THEN VoiceOver озвучує «Internet connection lost»
- AND фокус VoiceOver лишається на елементі, де він був

#### Scenario: Android TalkBack announcement
- GIVEN на Android-пристрої увімкнено TalkBack
- WHEN зʼєднання відновлюється після втрати
- THEN TalkBack озвучує «Internet connection restored»
- AND фокус TalkBack лишається на елементі, де він був

### Requirement: Failed loads show offline or error state
Екран, дані якого не вдалося завантажити, SHALL показувати стан offline (немає зʼєднання) або error (зʼєднання є, але запит не вдався) з поясненням і кнопкою «Retry». Нескінченний індикатор завантаження й порожній список без пояснення MUST NOT показуватися замість цих станів. Повтор без зʼєднання MUST лишати стан offline і давати видимий відгук.

#### Scenario: Load fails because there is no connection
- GIVEN зʼєднання немає і раніше завантажених даних екрана немає
- WHEN користувач відкриває екран, що потребує даних з мережі
- THEN екран показує стан offline з поясненням, що потрібне інтернет-зʼєднання, і кнопкою «Retry»

#### Scenario: Load fails while connected
- GIVEN зʼєднання є, але сервер повертає помилку або не відповідає вчасно
- WHEN екран завантажує дані
- THEN екран показує стан error з поясненням і кнопкою «Retry», а не порожній список

#### Scenario: Manual retry succeeds
- GIVEN екран показує стан error або offline і зʼєднання є
- WHEN користувач натискає «Retry»
- THEN екран показує стан loading, а потім content або empty, якщо даних для показу немає

#### Scenario: Manual retry while still offline
- GIVEN екран показує стан offline і зʼєднання досі немає
- WHEN користувач натискає «Retry»
- THEN екран лишається в стані offline, і користувач бачить відгук, що зʼєднання досі немає

### Requirement: Previously loaded data stays available offline
Дані, які застосунок уже завантажив і зберіг (наприклад, каталог чи гайд), SHALL показуватися без зʼєднання замість стану offline. Що саме зберігається, визначає відповідна можливість. Збережені дані MUST замінюватися лише успішною відповіддю сервера з очікуваним форматом. Відсутність зʼєднання чи невалідна відповідь MUST NOT видаляти або псувати їх.

#### Scenario: Launch offline with stored data
- GIVEN каталог було завантажено під час попереднього запуску
- WHEN користувач запускає застосунок без зʼєднання і відкриває каталог
- THEN екран показує збережений каталог у стані content
- AND угорі показується банер «Internet connection lost», якщо зʼєднання немає понад 2 секунди

#### Scenario: First launch offline without stored data
- GIVEN застосунок щойно встановлено і даних ще немає
- WHEN користувач запускає його без зʼєднання і відкриває каталог
- THEN екран показує стан offline, а не порожній каталог

#### Scenario: Refresh fails while stored data is shown
- GIVEN екран показує збережені дані
- WHEN спроба оновити їх з мережі не вдається
- THEN збережені дані лишаються на екрані без змін

#### Scenario: Invalid response does not replace stored data
- GIVEN на пристрої збережено каталог, а iPhone підключений до Wi-Fi, який замість відповіді сервера повертає сторінку авторизації мережі
- WHEN застосунок намагається оновити каталог
- THEN збережений каталог лишається без змін і показується в стані content
- AND спроба оновлення завершується як невдала

### Requirement: Failed loads are retried after the connection is restored
Після відновлення зʼєднання застосунок SHALL без дії користувача повторити завантаження даних екранів, що не вдалися через відсутність мережі, і оновити ці екрани. Кожне MUST повторюватися один раз на відновлення, без дублікатів; успішні MUST NOT повторюватися; невдалий повтор MUST давати стан error. Завантаження файлів, які почав користувач, автоматично не повторюються (вимога «Interrupted downloads end in a retryable state»).

#### Scenario: Catalog loads after the connection returns
- GIVEN каталог не завантажився через відсутність зʼєднання, і екран показує стан offline
- WHEN зʼєднання відновлюється
- THEN каталог завантажується без дії користувача, і екран переходить у стан content

#### Scenario: Missing previews load after the connection returns
- GIVEN частина превʼю в списку не завантажилася через втрату зʼєднання
- WHEN зʼєднання відновлюється
- THEN ці превʼю завантажуються й зʼявляються в списку, а вже показані не завантажуються повторно

#### Scenario: Nothing failed before the connection was lost
- GIVEN усі дані поточної сесії завантажено успішно
- WHEN зʼєднання зникає і відновлюється
- THEN застосунок не робить повторних запитів цих даних

#### Scenario: Same data shown on several screens
- GIVEN кілька відкритих екранів чекають на одні й ті самі дані, що не завантажилися
- WHEN зʼєднання відновлюється
- THEN ці дані запитуються один раз, і всі ці екрани оновлюються

#### Scenario: Retry after restore fails
- GIVEN зʼєднання відновилося, але сервер недоступний
- WHEN автоматичний повтор не вдається
- THEN екран показує стан error з кнопкою «Retry»
- AND застосунок не повторює запит у циклі до наступного відновлення зʼєднання або дії користувача

#### Scenario: Connection restored while the app is in background
- GIVEN дані не завантажилися, і застосунок згорнуто
- WHEN зʼєднання відновлюється, а потім користувач повертає застосунок на передній план
- THEN повтор завантаження виконується після повернення на передній план

### Requirement: User network actions give feedback while offline
Дія користувача, що потребує мережі (завантаження файлу моделі, відтворення відео гайду, оновлення списку), без зʼєднання SHALL одразу давати видимий відгук, що потрібне інтернет-зʼєднання. Застосунок MUST NOT тихо ігнорувати таку дію або показувати нескінченне завантаження. Дії, для яких дані вже є на пристрої, MUST виконуватися без зʼєднання.

#### Scenario: Tap on a model that is not downloaded while offline
- GIVEN зʼєднання немає, а файл моделі ще не завантажено
- WHEN користувач вибирає цю модель
- THEN застосунок показує повідомлення, що для завантаження моделі потрібне інтернет-зʼєднання
- AND завантаження не починається, а модель лишається позначеною як незавантажена

#### Scenario: Tap on a downloaded model while offline
- GIVEN зʼєднання немає, а файл моделі вже є на пристрої
- WHEN користувач вибирає цю модель
- THEN модель відкривається для розміщення без повідомлення про зʼєднання

#### Scenario: Action succeeds with connection
- GIVEN зʼєднання є, а файл моделі ще не завантажено
- WHEN користувач вибирає цю модель
- THEN елемент показує індикатор завантаження, а після завершення — позначку, що модель доступна

### Requirement: Interrupted downloads end in a retryable state
Якщо завантаження файлу, яке почав користувач, переривається втратою зʼєднання або помилкою, застосунок SHALL зняти індикатор завантаження й показати для цього елемента стан помилки з можливістю повтору. Модель MUST ставати доступною лише після того, як файл завантажено повністю й перевірено; неповний файл MUST NOT використовуватися. Після відновлення зʼєднання таке завантаження MUST NOT перезапускатися автоматично: користувач повторює дію сам.

#### Scenario: Connection lost during model download
- GIVEN триває завантаження файлу моделі
- WHEN зʼєднання зникає
- THEN індикатор завантаження зникає, елемент показує стан помилки з можливістю повтору
- AND модель не позначається як доступна

#### Scenario: Download fails with a server error
- GIVEN зʼєднання є і триває завантаження файлу моделі
- WHEN сервер повертає помилку
- THEN індикатор зникає, а елемент показує стан помилки з можливістю повтору

#### Scenario: Retry after the connection returns
- GIVEN завантаження моделі перервалося, і зʼєднання відновилося
- WHEN користувач знову вибирає цю модель
- THEN завантаження починається спочатку і після завершення модель доступна для розміщення

#### Scenario: No automatic restart of an interrupted download
- GIVEN завантаження моделі перервалося через втрату зʼєднання
- WHEN зʼєднання відновлюється
- THEN завантаження не перезапускається саме, елемент лишається в стані помилки з можливістю повтору

#### Scenario: Truncated file is not marked as available
- GIVEN сервер завершив відповідь, але отриманий файл моделі коротший, ніж очікувалося, або не проходить перевірку
- WHEN завантаження закінчується
- THEN модель не позначається як доступна, а елемент показує стан помилки з можливістю повтору
- AND пошкоджений файл не зберігається як готовий

### Requirement: On-device features work without connection
AR-розміщення вже завантажених моделей, сканування кімнати, план кімнати, збережені дизайни й скани SHALL працювати без зʼєднання. Втрата чи відновлення зʼєднання MUST NOT перезапускати AR-сесію чи сканування, скидати навігацію, стан екрана чи незбережені зміни. На цих екранах показуються лише банери зʼєднання.

#### Scenario: Connection lost during room scan
- GIVEN користувач сканує кімнату
- WHEN зʼєднання зникає понад 2 секунди
- THEN сканування триває без перерви, і показується банер «Internet connection lost»

#### Scenario: Connection restored during AR placement
- GIVEN користувач розміщує моделі в AR без зʼєднання
- WHEN зʼєднання відновлюється
- THEN AR-сесія не перезапускається, розміщені моделі лишаються на місцях
- AND показується банер «Internet connection restored»

#### Scenario: Open a saved design offline
- GIVEN зʼєднання немає, а на пристрої є збережений дизайн, моделі якого вже завантажено
- WHEN користувач відкриває цей дизайн
- THEN дизайн відкривається так само, як із зʼєднанням

#### Scenario: Saved design needs a model that is not on the device
- GIVEN зʼєднання немає, а збережений дизайн містить модель, файлу якої немає на пристрої
- WHEN користувач відкриває цей дизайн
- THEN дизайн відкривається з доступними моделями
- AND користувач бачить повідомлення, що для завантаження відсутніх моделей потрібне інтернет-зʼєднання; як показуються відсутні моделі, визначає можливість `design-persistence`
