## ADDED Requirements

### Requirement: Export PDF action
Екран плану (`floor-plan`) SHALL мати дію «Export PDF», доступну в обох положеннях панелі «Details», лише коли план показано. Під час завантаження плану дії MUST NOT бути. Для скрінрідера дія має назву з ресурсів (`localization`). Мережа не потрібна.

#### Scenario: Action on the plan
- GIVEN відкрито план скану «Kitchen»
- WHEN панель «Details» згорнута або розгорнута
- THEN дія «Export PDF» видима і доступна

#### Scenario: No action while loading
- GIVEN план ще в стані завантаження
- WHEN користувач дивиться на екран
- THEN дії «Export PDF» немає

#### Scenario: Screen reader label
- GIVEN увімкнено скрінрідер
- WHEN фокус на дії експорту
- THEN зачитується «Export PDF» як кнопка, а не назва зображення

#### Scenario: Export offline
- GIVEN пристрій без мережі, відкрито план
- WHEN користувач обирає «Export PDF»
- THEN PDF формується і відкривається меню «Поділитися», як з мережею (`connectivity` «On-device features work without connection», `localization` «Exported documents follow locale rules»)

### Requirement: PDF generation state
Після «Export PDF» екран SHALL показувати стан формування поверх плану; дія MUST бути недоступна до завершення, тож один запуск дає один файл і одне меню «Поділитися». План, панель і їхній вигляд не змінюються. Після успіху надсилається `floor_plan_export_completed` (`format` = `pdf`, `analytics`).

#### Scenario: Generation in progress
- GIVEN відкрито план
- WHEN користувач обирає «Export PDF»
- THEN показується стан формування, дія експорту недоступна, скрінрідер оголошує, що PDF готується

#### Scenario: Repeated tap
- GIVEN PDF формується
- WHEN користувач ще раз натискає «Export PDF»
- THEN другий PDF не формується, після завершення відкривається одне меню «Поділитися»

#### Scenario: View kept after export
- GIVEN план збільшено й повернуто, панель розгорнута
- WHEN PDF сформовано і меню «Поділитися» закрито
- THEN масштаб, поворот плану й положення панелі ті самі

#### Scenario: Completed event
- GIVEN аналітику дозволено
- WHEN PDF сформовано
- THEN надсилається одна подія `floor_plan_export_completed` з `format` = `pdf` (`analytics` «Floor plan export events»)

### Requirement: Share sheet
Сформований PDF SHALL передаватися в системне меню «Поділитися» одним файлом типу PDF з назвою за «Exported file name». Закриття меню без вибору повертає на план без повідомлень. Отримувач MUST отримати доступ лише на читання цього файлу, без доступу до інших файлів застосунку; дозволів застосунок не запитує. Окремої дії збереження на пристрій у першому релізі немає: зберегти файл можна лише через меню «Поділитися».

#### Scenario: iOS share sheet
- GIVEN iOS, PDF сформовано
- WHEN відкривається меню «Поділитися»
- THEN у ньому є системні дії для PDF, зокрема збереження у Files і друк

#### Scenario: Android share sheet
- GIVEN Android, PDF сформовано
- WHEN відкривається системне меню «Поділитися»
- THEN у ньому застосунки, що приймають PDF; обраний застосунок відкриває файл без запиту дозволів

#### Scenario: No separate save action on Android
- GIVEN Android, відкрито план
- WHEN користувач переглядає дії експорту
- THEN є лише «Export PDF» з меню «Поділитися», окремої дії «Save to device» немає

#### Scenario: Other app files not reachable
- GIVEN Android, обраний у меню «Поділитися» застосунок отримав доступ до PDF
- WHEN він намагається через той самий доступ прочитати інший файл кешу застосунку
- THEN читання відхиляється, доступним лишається лише цей PDF

#### Scenario: Share cancelled
- GIVEN відкрито меню «Поділитися»
- WHEN користувач закриває його без вибору
- THEN показується план без повідомлення про помилку

#### Scenario: iPad compatibility mode
- GIVEN застосунок запущено на iPad у режимі сумісності з iPhone
- WHEN PDF сформовано
- THEN меню «Поділитися» відкривається без збою застосунку

### Requirement: PDF generation errors
Якщо PDF не вдалося сформувати чи записати, застосунок SHALL зняти стан формування, не відкривати меню «Поділитися», не лишати частковий файл і показати повідомлення з ресурсів (`localization` «Platform messages are not shown verbatim»); брак місця і перевищення ліміту 10 МБ — окремими текстами. План лишається відкритим, повтор — тією ж дією. Надсилається `floor_plan_export_failed` з `error_code` з каталогу.

#### Scenario: Not enough storage
- GIVEN на пристрої немає місця для файлу
- WHEN користувач обирає «Export PDF»
- THEN показується повідомлення про брак місця, меню «Поділитися» не відкривається, надсилається `floor_plan_export_failed` з `error_code` = `storage_full`

#### Scenario: Unexpected failure
- GIVEN формування PDF завершилося непередбаченою помилкою
- WHEN знімається стан формування
- THEN показується загальне повідомлення про невдалий експорт, `error_code` = `unknown`, частковий файл не лишається

#### Scenario: PDF over the size limit
- GIVEN сформований PDF більший за 10 МБ
- WHEN завершується формування
- THEN файл видаляється, меню «Поділитися» не відкривається, показується повідомлення, що звіт завеликий для експорту, надсилається `floor_plan_export_failed` з `error_code` = `unknown`

#### Scenario: Retry after failure
- GIVEN експорт не вдався через брак місця
- WHEN користувач звільнив місце і знову обрав «Export PDF»
- THEN PDF формується і відкривається меню «Поділитися»

#### Scenario: Nothing personal in error reports
- GIVEN експорт скану «Ivan's bedroom» не вдався
- WHEN записуються подія, діагностичний лог і нефатальний звіт
- THEN вони не містять назви скану, шляху файлу і тексту системного винятку

### Requirement: Export interrupted
Вихід з екрана плану під час формування SHALL скасовувати експорт без меню «Поділитися» і без файлу. Після переходу у фон під час формування воно триває; після повернення на план показується стан формування до завершення, далі меню «Поділитися» або повідомлення про помилку («PDF generation errors»). Після завершення процесу системою при наступному запуску MUST NOT відкриватися меню «Поділитися», незавершений файл видаляється.

#### Scenario: Back during generation
- GIVEN PDF формується
- WHEN користувач обирає «назад»
- THEN відкривається вкладка Scans, меню «Поділитися» не зʼявляється, тимчасового файлу не лишається

#### Scenario: Background during generation
- GIVEN PDF формується
- WHEN користувач перемикається на інший застосунок і повертається після завершення формування
- THEN показується план і відкривається меню «Поділитися» з цим PDF

#### Scenario: Return before generation finishes
- GIVEN PDF формується, користувач перемкнувся на інший застосунок
- WHEN він повертається до завершення формування
- THEN показується план зі станом формування, а після завершення відкривається одне меню «Поділитися»

#### Scenario: Generation failed in background
- GIVEN PDF формувався у фоні і завершився помилкою браку місця
- WHEN користувач повертається на план
- THEN показується повідомлення про брак місця, меню «Поділитися» не відкривається, частковий файл не лишається

#### Scenario: Process killed during generation
- GIVEN PDF формувався, коли система завершила процес
- WHEN користувач знову запускає застосунок
- THEN відбувається звичайний запуск (`app-launch` «Launch routing») без меню «Поділитися», незавершеного файлу немає

### Requirement: PDF document layout
PDF SHALL мати портретні сторінки Letter, якщо код регіону пристрою на момент експорту — США чи Канада, і A4 для решти та без регіону; налаштування системи вимірювань формат MUST NOT змінювати. Тема завжди світла. Кожна сторінка має шапку (логотип застосунку, назва скану, «Created on» з локальною датою експорту за `localization`) і номер «Page n of N». Перша сторінка — план і метрики, списки — з другої. Тексти — з ресурсів.

#### Scenario: First page
- GIVEN скан «Kitchen» з 4 стінами і 1 дверима, дата експорту 17 грудня 2026, регіон США
- WHEN PDF сформовано
- THEN на першій сторінці шапка з «Kitchen» і «Created on» з датою 17 грудня 2026 у форматі США, план, метрики і «Page 1 of 2»

#### Scenario: Letter page in the US and Canada
- GIVEN регіон пристрою США або Канада
- WHEN PDF сформовано
- THEN усі сторінки формату Letter

#### Scenario: US region with metric measurement setting
- GIVEN iOS, регіон США, у системних налаштуваннях обрано систему вимірювань «Metric»
- WHEN PDF сформовано
- THEN сторінки формату Letter, а виміри в метричних одиницях (`localization` «Measurement system follows the device region»)

#### Scenario: A4 page in other regions
- GIVEN регіон пристрою Німеччина або регіон не визначено
- WHEN PDF сформовано
- THEN усі сторінки формату A4

#### Scenario: Dark theme on the device
- GIVEN у системі увімкнено темну тему
- WHEN PDF сформовано
- THEN сторінки, план і тексти мають ті самі світлі кольори, що й у світлій темі

#### Scenario: Long scan name
- GIVEN назва скану з 30 символів
- WHEN PDF сформовано
- THEN назва в шапці показана повністю, без обрізання й накладання на логотип

### Requirement: Whole plan in PDF
PDF SHALL містити увесь план з моделі скану в початковому вигляді (`floor-plan` «Floor plan drawing»): без повороту, по центру, вписаний в область плану зі збереженням пропорцій, з підписами за «Wall length labels» і обʼєктами на iOS. Вміст MUST NOT залежати від масштабу, зсуву й повороту на екрані, положення панелі, розміру екрана і MUST NOT містити підказок чи інших накладок.

#### Scenario: Zoomed plan on screen
- GIVEN план на екрані збільшено до 8×, зсунуто й повернуто на 90°
- WHEN PDF сформовано
- THEN у PDF увесь план без повороту, усі стіни видно повністю

#### Scenario: Proportions preserved
- GIVEN скан прямокутної кімнати 8 × 2 м
- WHEN PDF сформовано
- THEN відношення довжин сторін плану в PDF — 4 : 1, план вписано по ширині й центровано

#### Scenario: Different phones
- GIVEN той самий скан експортовано на телефонах з різним розміром екрана
- WHEN порівнюються PDF
- THEN область плану однакова

#### Scenario: iOS scan with objects
- GIVEN iOS-скан з ліжком і столом
- WHEN PDF сформовано
- THEN ліжко і стіл показані на плані прямокутниками габаритів, як на екрані

#### Scenario: Android guided scan
- GIVEN Android-скан з дверима і вікном
- WHEN PDF сформовано
- THEN показано стіни, двері й вікно з підписами довжин і ширин, обʼєктів немає

### Requirement: PDF metrics and units
PDF SHALL показувати Floor Area, Wall Area, Volume і Perimeter з тими самими значеннями й форматами, що панель «Details» (`floor-plan` «Floor plan metrics», «Metrics units and rounding»), в одиницях і форматах на момент експорту (`localization` «Exported documents follow locale rules»). Некоректні значення MUST бути `—`.

#### Scenario: Metric L-shaped room
- GIVEN метрична система, скан зі сценарію «L-shaped room» `floor-plan`
- WHEN PDF сформовано
- THEN Floor Area `18.00 m²`, Wall Area `46.43 m²`, Volume `45.00 m³`, Perimeter `20.00 m`

#### Scenario: Imperial L-shaped room
- GIVEN імперська система, той самий скан
- WHEN PDF сформовано
- THEN Floor Area `193.75 ft²`, Wall Area `499.77 ft²`, Volume `1,589.16 ft³`, Perimeter `65 ft 7 in`

#### Scenario: Decimal comma region
- GIVEN регіон Німеччина, той самий скан
- WHEN PDF сформовано
- THEN Floor Area `18,00 m²`, а дата — день перед місяцем

#### Scenario: Missing floor area
- GIVEN iOS-скан з двома незамкненими стінами без контуру підлоги
- WHEN PDF сформовано
- THEN Floor Area і Volume — `—`, Wall Area і Perimeter — числа, як на екрані

### Requirement: PDF lists and pagination
Після метрик PDF SHALL містити ті самі розділи, порядок, назви, нумерацію й розміри, що панель «Details» (`floor-plan` «Surfaces list», «Objects list»), для Android-скану — ту саму примітку про меблі. Заголовок розділу MUST NOT лишатися без рядків унизу сторінки; продовження розділу на новій сторінці повторює заголовок. N — справжня кількість сторінок.

#### Scenario: Small room
- GIVEN скан з 4 стінами і 1 дверима
- WHEN PDF сформовано
- THEN на другій сторінці Walls («Wall 1»…«Wall 4») і Doors з елементом «Door» без номера

#### Scenario: Section split across pages
- GIVEN iOS-скан з 60 обʼєктами однієї категорії
- WHEN PDF сформовано
- THEN розділ продовжується на наступній сторінці з повтореним заголовком, жоден рядок не обрізано і не пропущено

#### Scenario: Header at the page bottom
- GIVEN місця внизу сторінки вистачає на заголовок розділу, але не на його перший рядок
- WHEN PDF сформовано
- THEN заголовок і перший рядок переносяться на наступну сторінку

#### Scenario: Page count
- GIVEN PDF має 3 сторінки
- WHEN користувач відкриває останню
- THEN на ній «Page 3 of 3»

#### Scenario: Android note
- GIVEN Android-скан
- WHEN PDF сформовано
- THEN після розділів поверхонь є примітка, що меблі на цьому пристрої не розпізнаються, розділів обʼєктів немає

### Requirement: Exported file name
Назва файлу SHALL бути назвою скану з `.pdf`, без дати. На `_` замінюються `/ \ : * ? " < > |`, керівні й невидимі символи форматування (зміна напрямку тексту, нульова ширина), крім частин емодзі; назва без `.pdf` обрізається по цілих видимих символах до 200 байтів UTF-8; пробіли й крапки на краях прибираються; порожній результат дає `Scan report.pdf`. Метадані MUST NOT містити імені пристрою чи користувача, шляхів, геолокації.

#### Scenario: Plain name
- GIVEN скан «Kitchen»
- WHEN відкривається меню «Поділитися»
- THEN файл має назву `Kitchen.pdf`

#### Scenario: Forbidden characters
- GIVEN скан «Living/Dining: 1»
- WHEN PDF сформовано
- THEN файл має назву `Living_Dining_ 1.pdf`

#### Scenario: Bidirectional override character
- GIVEN назва скану «Room», символ зміни напрямку тексту U+202E і «fdp.exe»
- WHEN PDF сформовано
- THEN файл має назву `Room_fdp.exe.pdf`, і в отримувача вона показується зліва направо, закінчуючись на `.pdf`

#### Scenario: Long name of emoji
- GIVEN скан, назва якого — 30 емодзі-родин, кожна понад 20 байтів UTF-8
- WHEN PDF сформовано
- THEN назва файлу без `.pdf` не більша за 200 байтів, складається з цілих емодзі без розірваних символів і закінчується на `.pdf`

#### Scenario: Truncation leaves a trailing space
- GIVEN після обрізання до 200 байтів назва закінчується пробілом
- WHEN PDF сформовано
- THEN пробіл у кінці прибрано, назва файлу закінчується видимим символом перед `.pdf`

#### Scenario: Name of dots only
- GIVEN скан «...»
- WHEN PDF сформовано
- THEN файл має назву `Scan report.pdf`

#### Scenario: Document metadata
- GIVEN PDF скану «Kitchen» сформовано
- WHEN читаються властивості документа
- THEN назва документа «Kitchen», автор чи творець — назва застосунку, технічні поля платформи (програма-генератор, дата створення) допустимі; імені пристрою чи користувача, шляхів і геолокації немає

### Requirement: Temporary export files
PDF SHALL зберігатися лише в приватному кеші застосунку, не в галереї, спільних каталогах і резервних копіях пристрою чи хмари, і MUST NOT бути більшим за 10 МБ для скану в межах лімітів моделі кімнати. Одночасно зберігається не більше одного PDF: попередній видаляється на початку нового експорту, усі — при холодному старті і при видаленні скану, з якого їх сформовано (сценарій у `gallery` — KAN-41).

#### Scenario: Previous file removed
- GIVEN раніше експортовано PDF скану «Kitchen»
- WHEN користувач експортує скан «Bedroom»
- THEN у кеші лишається лише `Bedroom.pdf`

#### Scenario: Cleared on cold start
- GIVEN у кеші є PDF попереднього експорту
- WHEN застосунок запускається з нуля
- THEN PDF у кеші немає

#### Scenario: Removed with the scan
- GIVEN PDF скану «Kitchen» лежить у кеші
- WHEN користувач видаляє скан «Kitchen» у галереї
- THEN PDF цього скану теж видалено

#### Scenario: Not in the device gallery
- GIVEN PDF сформовано
- WHEN користувач відкриває системну галерею чи загальні файли пристрою
- THEN цього PDF там немає, доки користувач сам не зберіг його через меню «Поділитися»

#### Scenario: Not in device backups
- GIVEN у кеші є PDF експорту
- WHEN створюється резервна копія пристрою (Android — резервне копіювання застосунку, iOS — iCloud чи копія на компʼютері)
- THEN цього PDF у резервній копії немає

#### Scenario: Scan at model limits
- GIVEN скан з максимальною кількістю стін, отворів і обʼєктів, яку дозволяє схема моделі кімнати
- WHEN PDF сформовано
- THEN файл не більший за 10 МБ і містить усі елементи списків
