## ADDED Requirements

### Requirement: Create Design action on the plan
Екран плану (`floor-plan`) SHALL мати дію «Create Design», доступну в обох положеннях панелі «Details», лише коли план показано. Дія MUST запускати новий дизайн, привʼязаний до цього скану, з передумовами «New design opens the AR session» (`ar-session-setup`) і надсилати `design_create_started` з `source` = `scan`. Повторні натискання під час запуску не відкривають другий екран. Дія нового дизайну в галереї створює дизайн без скану. Мережа не потрібна.

#### Scenario: Create a design on a scan
- GIVEN відкрито план скану «Kitchen», доступ до камери надано
- WHEN користувач натискає «Create Design»
- THEN відкривається AR-сесія нового дизайну, привʼязаного до «Kitchen», у стані «Starting», і надсилається `design_create_started` з `source` = `scan`

#### Scenario: No action while the plan is loading
- GIVEN план ще в стані завантаження
- WHEN користувач дивиться на екран
- THEN дії «Create Design» немає

#### Scenario: Camera denied
- GIVEN доступ до камери заборонено
- WHEN користувач натискає «Create Design»
- THEN AR-сесія не відкривається, `design_create_started` не надсилається, діють правила відмови `permissions`, план лишається на екрані

#### Scenario: New design from the gallery stays without a scan
- GIVEN на пристрої є скани
- WHEN користувач запускає новий дизайн дією створення в галереї
- THEN дизайн створюється без привʼязки, `design_create_started` має `source` = `blank`

#### Scenario: Create Design offline
- GIVEN пристрій без мережі, відкрито план
- WHEN користувач натискає «Create Design»
- THEN AR-сесія відкривається так само, як з мережею

### Requirement: Plan alignment when creating a design
Після «Starting» сесія дизайну на скані SHALL показувати стан «Align with plan» замість кроків стартової позиції й сканування оточення: мініплан скану, приціл і Cancel. Вирівнювання — за кутами кімнати на Android і iOS («Marking plan corners», «Alignment mismatch»); після його прийняття настає «Ready for placement» (`ar-session-setup`) і надсилається `plan_alignment_completed`. Cancel до готовності — без підтвердження.

#### Scenario: Aligned with two corners
- GIVEN Android або iPhone з LiDAR, дизайн на скані кімнати 4 × 3 м, показано «Align with plan»
- WHEN користувач позначає два кути кімнати, підсвічені на мініплані, розбіжність у межах допуску, і підтверджує вирівнювання
- THEN настає «Ready for placement», надіслано `plan_alignment_completed` з `mode` = `new`, `corner_count` = 2, `within_tolerance` = true і `ar_session_ready` з `mode` = `new`

#### Scenario: Cancel during alignment
- GIVEN показано «Align with plan», позначено один кут
- WHEN користувач натискає Cancel (на Android — або системне «назад»)
- THEN без підтвердження відкривається план скану, дизайн не створено, надіслано `ar_session_cancelled` з `mode` = `new` і `stage` = `plan_alignment`

#### Scenario: Floor not detected
- GIVEN показано «Align with plan», підлогу ще не розпізнано
- WHEN користувач намагається позначити кут
- THEN позначка не ставиться, показується підказка повільно оглянути підлогу (`ar-session-setup`, «Tracking guidance hints»)

#### Scenario: Alignment offline
- GIVEN пристрій без мережі
- WHEN користувач вирівнює сесію з планом
- THEN вирівнювання проходить так само, як з мережею

### Requirement: Marking plan corners
У «Align with plan» мініплан SHALL підсвічувати наступний кут; користувач наводить приціл на місце, де стіни сходяться з підлогою, і підтверджує позначку. Інший кут обирається натисканням на мініплані, останню позначку можна скасувати. Вирівнювання MUST обчислюватися після двох позначок різних кутів; третя необовʼязкова і уточнює його. Кути плану — кінці його стін.

#### Scenario: Mark a corner
- GIVEN підлогу розпізнано, на мініплані підсвічено кут A
- WHEN користувач наводить приціл на кут A в кімнаті і підтверджує
- THEN кут A позначено на мініплані, підсвічується наступний кут

#### Scenario: Corner hidden by furniture
- GIVEN підсвічений кут закрито шафою
- WHEN користувач натискає на інший кут мініплану
- THEN підсвічується вибраний кут, позначки не змінюються

#### Scenario: Undo the last mark
- GIVEN позначено кути A і B
- WHEN користувач скасовує останню позначку
- THEN позначка B знята, вирівнювання не прийнято, підсвічено кут B

#### Scenario: Third corner refines the alignment
- GIVEN позначено два кути, розбіжність показано
- WHEN користувач позначає третій кут
- THEN вирівнювання перераховується за трьома кутами, розбіжність оновлюється

#### Scenario: Plan with a single wall
- GIVEN iOS-скан з однією стіною (два кути)
- WHEN користувач позначає обидва кути
- THEN вирівнювання обчислюється, третій кут не пропонується

### Requirement: Alignment mismatch
Після кожного обчислення вирівнювання SHALL показуватися розбіжність — найбільша різниця між відстанями між позначеними кутами і відповідними відстанями на плані — в одиницях `localization` («Measurement display formats»). Якщо вона перевищує допуск (ADR-006), MUST показуватися попередження про неточне вирівнювання з «Mark Again» (позначки скидаються) і «Continue Anyway»; інакше доступне підтвердження вирівнювання.

#### Scenario: Within tolerance in metric units
- GIVEN метрична система, розбіжність 0.032 м у межах допуску
- WHEN вирівнювання обчислено
- THEN показується `0.03 m` і доступне підтвердження вирівнювання

#### Scenario: Imperial units
- GIVEN імперська система, розбіжність 0.04 м
- WHEN вирівнювання обчислено
- THEN показується `2 in` без нульових футів (`localization`, «Measurement display formats», сценарій «Short imperial length»)

#### Scenario: Above tolerance
- GIVEN розбіжність більша за допуск
- WHEN вирівнювання обчислено
- THEN показується попередження про неточне вирівнювання з «Mark Again» і «Continue Anyway», «Ready for placement» ще не настає, надіслано `dialog_shown` з `dialog_type` = `alignment_mismatch`

#### Scenario: Mark again
- GIVEN показано попередження про неточне вирівнювання
- WHEN користувач обирає «Mark Again»
- THEN усі позначки скинуто, підсвічено перший кут, надіслано `dialog_action` з `dialog_type` = `alignment_mismatch` і `action` = `cancel`

#### Scenario: Continue anyway
- GIVEN показано попередження про неточне вирівнювання, позначено два кути
- WHEN користувач обирає «Continue Anyway»
- THEN настає «Ready for placement» з поточним вирівнюванням, надіслано `dialog_action` з `action` = `confirm` і `plan_alignment_completed` з `corner_count` = 2 і `within_tolerance` = false

### Requirement: Re-align with the plan
Редактор дизайну на скані SHALL мати дію «Re-align», доступну, коли жодна модель не очікує вставки й не вибрана. Вона відкриває «Align with plan» за тими самими правилами; моделі зберігають положення на плані й після нового вирівнювання стають відповідно до нього. Повторне вирівнювання MUST NOT вважатися незбереженою зміною; Cancel під час нього лишає попереднє вирівнювання. У дизайні без скану дії немає.

#### Scenario: Models follow the new alignment
- GIVEN дизайн на скані, крісло стоїть на плані за 1 м від стіни A, але в камері зсунуте на 20 см
- WHEN користувач обирає «Re-align» і позначає кути з розбіжністю в межах допуску
- THEN крісло в камері стоїть за 1 м від стіни A, його положення на плані не змінилося, надіслано `plan_alignment_completed` з `mode` = `realign`

#### Scenario: Cancel re-alignment
- GIVEN показано «Align with plan» після «Re-align»
- WHEN користувач натискає Cancel
- THEN редактор повертається з попереднім вирівнюванням, моделі на тих самих місцях; сесія не скасовується, тож ні `plan_alignment_completed`, ні `ar_session_cancelled` не надсилаються

#### Scenario: Re-align is not an unsaved change
- GIVEN відкрито збережений дизайн на скані без змін
- WHEN користувач виконує «Re-align», а потім Cancel редактора
- THEN без діалогу «Discard Changes» відкривається попередній екран

#### Scenario: No re-align without a scan
- GIVEN відкрито дизайн без скану
- WHEN користувач дивиться на панель редактора
- THEN дії «Re-align» немає

### Requirement: Linked design content
Дизайн на скані SHALL містити, крім «Saved design content» (`design-persistence`), посилання на скан (непрозорий ідентифікатор, не шлях) і місце відліку дизайну в координатах плану: з нього обчислюються положення, поворот і слід кожної моделі на плані. Місце відліку й знімок стартового виду («Start place of a design») MUST теж зберігатися, щоб дизайн лишався придатним після видалення скану. «Save» і «Save as Copy» зберігають привʼязку.

#### Scenario: Design saved on a scan
- GIVEN дизайн, створений на скані «Kitchen», з трьома моделями
- WHEN користувач зберігає його як «Kitchen chairs»
- THEN дизайн привʼязано до «Kitchen», надіслано `design_saved` з `model_count` = 3, `save_mode` = `new` і `linked_to_scan` = true

#### Scenario: Copy keeps the link
- GIVEN відкрито дизайн на скані «Kitchen»
- WHEN користувач обирає «Save as Copy»
- THEN копія теж привʼязана до «Kitchen» і зʼявляється в списку дизайнів цього скану

#### Scenario: Position in plan coordinates
- GIVEN крісло поставлено в AR за 1.20 м від стіни A кімнати
- WHEN дизайн збережено, і план скану показує цей дизайн
- THEN слід крісла на плані — за 1.20 м від стіни A з точністю вирівнювання

#### Scenario: Linked design saved offline
- GIVEN пристрій без мережі
- WHEN користувач зберігає дизайн на скані
- THEN дизайн зберігається з привʼязкою, `design_saved` доставляється після появи мережі

### Requirement: Restore a linked design
Відкриття дизайну на скані (з галереї чи зі списку на плані) SHALL запускати сесію з `mode` = `restore` і надсилати `design_opened` з `linked_to_scan` = true. Крок «Restore position» (`ar-session-setup`) — це вирівнювання з планом за «Marking plan corners» і «Alignment mismatch»; чи є на iOS ще й автоматичне відновлення — лише за ADR-006. Після вирівнювання моделі MUST ставати на свої положення на плані.

#### Scenario: Restore by corners
- GIVEN Android або iPhone з LiDAR, збережений дизайн на скані з трьома моделями, файли моделей на пристрої
- WHEN користувач відкриває його, позначає два кути з розбіжністю в межах допуску і підтверджує
- THEN три моделі стоять на своїх місцях відносно стін, настає «Ready for placement», надіслано `plan_alignment_completed` з `mode` = `restore`, `corner_count` = 2, `within_tolerance` = true і `ar_session_ready` з `mode` = `restore`

#### Scenario: iOS automatic restore
- GIVEN iPhone з LiDAR, ADR-006 передбачає автоматичне відновлення, дизайн на скані
- WHEN користувач відкриває його і місце впізнано автоматично
- THEN моделі стоять на своїх місцях відносно стін плану без позначення кутів

#### Scenario: Restore in a different room
- GIVEN дизайн на скані кімнати 4 × 3 м відкрито в кімнаті 5 × 5 м
- WHEN користувач позначає два кути
- THEN показується попередження про неточне вирівнювання з «Mark Again» і «Continue Anyway»

#### Scenario: Cancel the restore alignment
- GIVEN відновлення на стані вирівнювання
- WHEN користувач натискає Cancel
- THEN без підтвердження відкривається попередній екран, надіслано `ar_session_cancelled` з `mode` = `restore` і `stage` = `restore_position`

#### Scenario: Restore offline
- GIVEN пристрій без мережі, файли всіх моделей на пристрої
- WHEN користувач відкриває дизайн на скані
- THEN вирівнювання й відновлення проходять так само, як з мережею

### Requirement: Designs list on the plan
Панель «Details» (`floor-plan`) SHALL мати розділ «Designs» з дизайнами, привʼязаними до скану: картки як «Gallery item card» (`gallery`), найновіші першими. Натискання на картку вибирає дизайн для показу на плані, дія «Open» на картці відкриває його за «Open a saved design» (`gallery`). Без привʼязаних дизайнів MUST показуватися порожній стан з підказкою про «Create Design». Список читається разом з планом, без мережі.

#### Scenario: Several linked designs
- GIVEN до скану «Kitchen» привʼязано дизайни «Chairs» (вчора) і «Table» (сьогодні), до іншого скану — «Sofa»
- WHEN відкрито план «Kitchen»
- THEN розділ «Designs» показує «Table», потім «Chairs», без «Sofa»

#### Scenario: No linked designs
- GIVEN до скану не привʼязано жодного дизайну
- WHEN відкрито план
- THEN розділ «Designs» показує порожній стан з підказкою створити дизайн через «Create Design»

#### Scenario: Open a design from the list
- GIVEN у списку є «Table», доступ до камери надано
- WHEN користувач натискає «Open» на картці «Table»
- THEN відкривається відновлення «Table» («Restore a linked design»)

#### Scenario: Unreadable design in the list
- GIVEN файл дизайну «Chairs» пошкоджено
- WHEN користувач натискає «Open» на його картці
- THEN показується повідомлення, що дизайн не вдалося відкрити, план лишається на екрані, надіслано `design_open_failed` з `error_code` = `file_corrupted`

### Requirement: Linked design furniture on the plan
Коли в розділі «Designs» вибрано дизайн, план SHALL показувати його моделі слідами на підлозі в їхніх положеннях і поворотах, відмінно від обʼєктів скану. Показується один дизайн; повторне натискання знімає вибір; початково вибору немає. Метрики, масштаб і поворот плану MUST NOT змінюватися. Моделі без файлу на пристрої чи прибрані з каталогу теж показуються.

#### Scenario: Show furniture of a design
- GIVEN план скану «Kitchen», дизайн «Table» має стіл і два стільці
- WHEN користувач натискає на картку «Table»
- THEN картку позначено вибраною, на плані показано три сліди в їхніх положеннях і поворотах

#### Scenario: Deselect
- GIVEN вибрано «Table»
- WHEN користувач натискає на «Table» ще раз
- THEN моделей на плані немає, план і метрики ті самі

#### Scenario: Model removed from the catalog
- GIVEN модель дизайну прибрано з каталогу, її файлу на пристрої немає
- WHEN дизайн вибрано на плані
- THEN слід цієї моделі показано так само, як інших

#### Scenario: Furniture offline
- GIVEN пристрій без мережі
- WHEN користувач вибирає дизайн
- THEN сліди моделей показуються без мережевих запитів

### Requirement: Return to the plan from the editor
Якщо AR-сесію відкрито з плану («Create Design» чи «Open»), вихід із неї (Cancel до готовності, вихід з редактора, Close після збою) SHALL повертати на план цього скану, а успішне збереження — на план з цим дизайном першим у списку й вибраним. Сесія, відкрита з галереї, MUST повертати на головний екран, як у `ar-placement` і `design-persistence`.

#### Scenario: Saved from the plan
- GIVEN дизайн створено через «Create Design» на плані «Kitchen»
- WHEN користувач зберігає його як «Table»
- THEN відкривається план «Kitchen», «Table» перший у списку й вибраний, його моделі на плані

#### Scenario: Discarded from the plan
- GIVEN дизайн створено з плану, розміщено модель
- WHEN користувач натискає Cancel і «Discard»
- THEN відкривається план «Kitchen», нового дизайну в списку немає

#### Scenario: Opened from the gallery
- GIVEN дизайн на скані відкрито з вкладки Designs
- WHEN користувач виходить з редактора без змін
- THEN відкривається головний екран, як для будь-якого дизайну

### Requirement: Deleting a scan with linked designs
Якщо серед сканів, що видаляються, є скани з привʼязаними дизайнами, діалог видалення (`gallery`, «Delete confirmation») SHALL попереджати, скільки дизайнів утратять план і вирівнювання за кутами. Після видалення ці дизайни MUST лишатися у вкладці Designs з тим самим вмістом, але без привʼязки. Видалення дизайну скан не змінює. Мережа не потрібна.

#### Scenario: Warning in the delete dialog
- GIVEN до скану «Kitchen» привʼязано два дизайни
- WHEN користувач видаляє «Kitchen»
- THEN діалог видалення попереджає, що два дизайни лишаться, але без плану

#### Scenario: Designs kept after scan deletion
- GIVEN скан «Kitchen» з дизайном «Table» видалено
- WHEN користувач відкриває «Table» з вкладки Designs
- THEN дизайн відкривається без плану, надіслано `design_opened` з `linked_to_scan` = false

#### Scenario: Delete all scans
- GIVEN три скани, до двох привʼязано по одному дизайну
- WHEN користувач видаляє всі скани через «Delete All»
- THEN діалог попереджає про два дизайни, після видалення обидва дизайни у вкладці Designs

#### Scenario: Delete a linked design
- GIVEN до скану «Kitchen» привʼязано «Table» і «Chairs»
- WHEN користувач видаляє «Table»
- THEN скан не змінено, у списку плану «Kitchen» лише «Chairs»

#### Scenario: Delete offline
- GIVEN пристрій без мережі
- WHEN користувач видаляє скан з дизайнами
- THEN видалення й відвʼязування проходять так само, як з мережею

### Requirement: Unlinking designs on scan deletion
Видалення скану SHALL атомарно, разом з видаленням скану, прибирати з кожного привʼязаного дизайну посилання на скан, положення моделей у координатах плану й дані вирівнювання з планом; власне місце відліку, знімок стартового виду й решта вмісту MUST лишатися. Ідентифікатори сканів MUST NOT використовуватися повторно. Дизайн з посиланням на неіснуючий скан читається як дизайн без привʼязки, без помилки («Design whose scan is unavailable»).

#### Scenario: Plan data removed from linked designs
- GIVEN до скану «Kitchen» привʼязано «Table» з трьома моделями
- WHEN користувач видаляє «Kitchen»
- THEN у «Table» немає посилання на скан і положень у координатах плану, а назва, мініатюра, три моделі, місце відліку й знімок стартового виду лишилися

#### Scenario: Scan deletion fails
- GIVEN до скану «Kitchen» привʼязано «Table», видалити скан не вдається
- WHEN користувач підтверджує видалення
- THEN «Kitchen» лишається з повідомленням про помилку (`gallery`, «Deleted items are removed completely»), «Table» привʼязаний до нього як раніше

#### Scenario: New scan does not inherit links
- GIVEN скан «Kitchen» з дизайном «Table» видалено
- WHEN користувач зберігає новий скан
- THEN у списку дизайнів нового скану немає «Table», а «Table» лишається без привʼязки

#### Scenario: Reference to a missing scan
- GIVEN дизайн «Table» містить посилання на скан, якого на пристрої немає
- WHEN користувач відкриває «Table»
- THEN дизайн відкривається як дизайн без скану без повідомлення про помилку, надіслано `design_opened` з `linked_to_scan` = false

### Requirement: Design whose scan is unavailable
Дизайн, чий скан видалено, SHALL відкриватися як дизайн без скану: зі стартової позиції (`design-persistence`, «Restore a saved design in AR»), без «Re-align», `design_opened` з `linked_to_scan` = false, збереження — без привʼязки. Якщо скан є, але не читається, MUST показуватися повідомлення, що план недоступний, дизайн відкривається так само без плану, але привʼязка лишається: її знімає лише видалення скану («Deleting a scan with linked designs»).

#### Scenario: Scan deleted earlier
- GIVEN скан дизайну «Table» видалено
- WHEN користувач відкриває «Table»
- THEN дизайн відновлюється як дизайн без скану, дії «Re-align» немає

#### Scenario: Scan file corrupted
- GIVEN файл скану дизайну «Table» пошкоджено
- WHEN користувач відкриває «Table»
- THEN показується повідомлення, що план недоступний, дизайн відновлюється без плану й без «Re-align», надіслано `design_opened` з `linked_to_scan` = true

#### Scenario: Save while the scan is unreadable
- GIVEN файл скану дизайну «Table» пошкоджено, «Table» відкрито, користувач перемістив модель
- WHEN він обирає «Save»
- THEN надіслано `design_saved` з `save_mode` = `overwrite` і `linked_to_scan` = true, «Table» лишається привʼязаним до скану

#### Scenario: Save after losing the scan
- GIVEN відкрито дизайн, чий скан видалено, користувач перемістив модель
- WHEN він обирає «Save»
- THEN надіслано `design_saved` з `save_mode` = `overwrite` і `linked_to_scan` = false

### Requirement: Plan alignment across interruptions
Після фону чи дзвінка під час «Align with plan» позначені кути SHALL зберігатися, якщо трекінг відновився (`ar-session-setup`, «Backgrounding and returning to the AR session»); якщо трекінг не відновився чи сесію перезапущено, позначки MUST скидатися, вирівнювання починається з першого кута. Вибраний на плані дизайн зберігається після фону. Після завершення процесу — звичайний запуск (`app-launch`, «Launch routing»).

#### Scenario: Marks kept after background
- GIVEN позначено один кут
- WHEN застосунок іде у фон і повертається, трекінг відновлюється
- THEN позначка лишається, підсвічено наступний кут

#### Scenario: Marks reset after lost tracking
- GIVEN позначено два кути, показано розбіжність
- WHEN після повернення з фону трекінг не відновлюється, і сесію перезапущено
- THEN позначок немає, підсвічено перший кут

#### Scenario: Selected design kept on the plan
- GIVEN на плані вибрано «Table»
- WHEN застосунок іде у фон і повертається
- THEN «Table» вибраний, його моделі на плані

#### Scenario: Process killed during alignment
- GIVEN Android, триває вирівнювання нового дизайну, застосунок у фоні
- WHEN система завершує процес, і користувач запускає застосунок
- THEN відкривається звичайний запуск, нового дизайну немає, скан без змін

### Requirement: Scan-design link accessibility
Стан «Align with plan» SHALL оголошувати скрінрідером, який кут позначати («кут N з M») і скільки позначено, а розбіжність — з повною назвою одиниць; кути мініплану мають назви для вибору. План з вибраним дизайном MUST мати опис з назвою дизайну й кількістю моделей. На найбільшому шрифті підказки, розбіжність і картки переносяться, а не обрізаються.

#### Scenario: Screen reader during alignment
- GIVEN увімкнено скрінрідер, план з чотирма кутами, позначено один
- WHEN підсвічується наступний кут
- THEN зачитується, що позначено один кут і треба позначити кут 2 з 4

#### Scenario: Plan description with a design
- GIVEN увімкнено скрінрідер, на плані вибрано «Table» з трьома моделями
- WHEN фокус на області плану
- THEN зачитується назва скану, назва дизайну «Table» і «3 models»

#### Scenario: Largest font
- GIVEN у системі обрано найбільший шрифт
- WHEN показано «Align with plan» і розділ «Designs»
- THEN підказки, розбіжність і назви дизайнів видно повністю
