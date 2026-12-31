## ADDED Requirements

### Requirement: New design opens the AR session
Дія нового дизайну SHALL відкривати екран AR-сесії після передумов: AR-підтримка й сервіси ARCore (`device-support`), доступ до камери (`permissions`), одноразове попередження про нижчу точність (його порядок на iOS і Android — `onboarding`). Якщо передумову не виконано, екран MUST NOT відкриватися. Мережа для відкриття не потрібна. Дизайн на скані запускається з плану (`scan-design-link`, «Create Design action on the plan») з `design_create_started` `source` = `scan`.

#### Scenario: New design on a supported phone
- GIVEN iPhone або Android-телефон з ARCore, доступ до камери надано, попередження не потрібне
- WHEN користувач запускає новий дизайн
- THEN відкривається екран AR-сесії в стані «Starting», і за згодою один раз надсилається `design_create_started` з `source` = `blank`

#### Scenario: Camera denied
- GIVEN доступ до камери заборонено
- WHEN користувач запускає новий дизайн
- THEN екран AR-сесії не відкривається, `design_create_started` не надсилається, діють правила відмови `permissions`

#### Scenario: New design on a scan
- GIVEN відкрито план скану «Kitchen», передумови виконано
- WHEN користувач натискає «Create Design»
- THEN відкривається екран AR-сесії в стані «Starting», і за згодою один раз надсилається `design_create_started` з `source` = `scan`

#### Scenario: New design offline
- GIVEN пристрій без мережі, передумови виконано
- WHEN користувач запускає новий дизайн
- THEN екран AR-сесії відкривається так само, як з мережею

### Requirement: AR session start states
Поки камера й AR-сесія запускаються, екран SHALL показувати стан «Starting» (завантаження). Якщо камера чи сесія не запустилися, екран MUST показати стан помилки з поясненням і діями Retry і Close, без системного тексту помилки.

#### Scenario: Session starts
- GIVEN відкрито екран AR-сесії
- WHEN камера й AR-сесія запустилися
- THEN стан «Starting» змінюється кроком стартової позиції поверх зображення камери

#### Scenario: Camera is busy
- GIVEN камеру використовує інший застосунок
- WHEN відкривається екран AR-сесії
- THEN показується стан помилки з Retry і Close, і надсилається `ar_session_failed` з `mode` = `new` і `error_code` = `camera_unavailable`

#### Scenario: Retry after the camera is released
- GIVEN показано стан помилки запуску, камеру звільнено
- WHEN користувач обирає Retry
- THEN сесія запускається і показується крок стартової позиції

#### Scenario: Close from the start error
- GIVEN показано стан помилки запуску
- WHEN користувач обирає Close
- THEN відкривається головний екран, дизайн не створюється

### Requirement: Start position step
Після запуску екран SHALL показувати підказку стати в центрі кімнати і дії Cancel, Scan і Skip. Scan і Skip MUST ставати активними лише тоді, коли трекінг встановлено. Scan показує інструкцію водити телефоном по сітці 5 с, потім сітку (відлік стоїть, поки трекінг обмежено чи застосунок у фоні); Skip показує сітку одразу. В обох випадках сітка ставиться від поточного положення телефона. Для дизайну на скані крок замінює «Align with plan» (`scan-design-link`).

#### Scenario: Actions wait for tracking
- GIVEN крок стартової позиції, трекінг ще не встановлено
- WHEN користувач натискає Scan
- THEN нічого не відбувається, Scan і Skip неактивні до встановлення трекінгу

#### Scenario: Scan with instruction
- GIVEN трекінг встановлено
- WHEN користувач натискає Scan
- THEN 5 с показується інструкція водити телефоном по сітці з прогресом 0 %, після чого перед користувачем зʼявляється сітка

#### Scenario: Instruction countdown pauses
- GIVEN інструкцію показано 2 с
- WHEN трекінг обмежено або застосунок іде у фон, а потім трекінг відновлюється
- THEN відлік продовжується з 2 с, і сітка зʼявляється ще через 3 с

#### Scenario: Skip the instruction after walking
- GIVEN користувач відійшов на 2 м від місця, де відкрився екран
- WHEN він натискає Skip
- THEN сітка зʼявляється одразу перед поточним положенням телефона, без інструкції

#### Scenario: Design on a scan skips the start position
- GIVEN новий дизайн на скані, Android або iPhone з LiDAR
- WHEN стан «Starting» завершується
- THEN показується «Align with plan» (`scan-design-link`, «Plan alignment when creating a design»), без кроку стартової позиції, сітки й прогресу

### Requirement: Surroundings scan progress
Під час сканування оточення екран SHALL показувати прогрес у відсотках, що росте, коли центр екрана проходить ще не покритими ділянками сітки, і MUST NOT зменшуватися. Без встановленого трекінгу прогрес MUST NOT рахуватися. Коли сітку покрито, показується «Success» і дія OK; OK переводить сесію в «Ready for placement». Для дизайну на скані замість сканування оточення — вирівнювання з планом (`scan-design-link`).

#### Scenario: Progress grows
- GIVEN сітку показано, прогрес 0 %
- WHEN користувач веде центр екрана по сітці
- THEN прогрес у відсотках зростає, а покриті ділянки позначаються на сітці

#### Scenario: Scan completed
- GIVEN покрито всю сітку за критерієм `ar-dev`
- WHEN прогрес досягає завершення
- THEN показується «Success» і дія OK, а після OK — «Ready for placement»

#### Scenario: Tracking limited during the surroundings scan
- GIVEN прогрес 40 %
- WHEN трекінг обмежено через швидкий рух
- THEN показується підказка «Tracking guidance hints», прогрес лишається 40 % до відновлення трекінгу

#### Scenario: Surroundings scan offline
- GIVEN пристрій без мережі
- WHEN користувач сканує оточення
- THEN прогрес, «Success» і перехід до «Ready for placement» працюють так само, як з мережею

### Requirement: Looking away from the scan grid
Якщо під час сканування оточення центр екрана не наведено на сітку, через 3 с SHALL показуватися підказка подивитися на вже відскановану ділянку, а ще через 10 с — пропозиція перезапустити і дія Restart. Restart MUST повертати до кроку стартової позиції з прогресом 0 %. Повернення погляду на сітку ховає підказку.

#### Scenario: Hint after looking away
- GIVEN сітку показано
- WHEN користувач тримає центр екрана поза сіткою 3 с
- THEN показується підказка подивитися на вже відскановану ділянку, прогрес не змінюється, і надсилається `ar_tracking_hint_shown` з `hint` = `off_grid`

#### Scenario: Back to the grid
- GIVEN показано підказку подивитися на відскановану ділянку
- WHEN користувач наводить центр екрана на сітку
- THEN підказка зникає, прогрес продовжує рости з попереднього значення

#### Scenario: Restart offered
- GIVEN підказка показана 10 с, центр екрана все ще поза сіткою
- WHEN користувач натискає Restart
- THEN показується крок стартової позиції, прогрес скинуто до 0 %

### Requirement: Exit before the session is ready
До стану «Ready for placement» Cancel SHALL закривати екран AR-сесії без підтвердження й відкривати головний екран (сесію з плану — план, `scan-design-link`); дизайн MUST NOT створюватися. На Android системне «назад» діє так само, як Cancel. За згодою надсилається `ar_session_cancelled` з `mode` і `stage` (`starting`, `start_position`, `surroundings_scan`, `plan_alignment`; для `restore` — завжди `restore_position`).

#### Scenario: Cancel during the surroundings scan
- GIVEN триває сканування оточення
- WHEN користувач натискає Cancel
- THEN без підтвердження відкривається головний екран, у списку дизайнів немає нового, і надсилається `ar_session_cancelled` з `mode` = `new` і `stage` = `surroundings_scan`

#### Scenario: Android back before ready
- GIVEN Android, крок стартової позиції
- WHEN користувач робить системне «назад»
- THEN відкривається головний екран без підтвердження, і надсилається `ar_session_cancelled` з `mode` = `new` і `stage` = `start_position`

#### Scenario: Cancel while starting
- GIVEN показано стан «Starting»
- WHEN користувач натискає Cancel
- THEN відкривається головний екран, і надсилається `ar_session_cancelled` з `mode` = `new` і `stage` = `starting`

#### Scenario: Cancel during plan alignment
- GIVEN новий дизайн на скані «Kitchen», показано «Align with plan»
- WHEN користувач натискає Cancel
- THEN без підтвердження відкривається план «Kitchen», і надсилається `ar_session_cancelled` з `mode` = `new` і `stage` = `plan_alignment`

### Requirement: Ready for placement state
Стан «Ready for placement» SHALL наставати після OK у скануванні оточення (для дизайну на скані — після вирівнювання з планом): показується повідомлення, що сцена готова до редагування, вмикаються елементи редактора `ar-placement`, сесія розпізнає горизонтальні й вертикальні поверхні. Розміщення моделей MUST NOT бути доступним до цього стану. Подія `ar_session_ready` (`mode` = `new`) надсилається один раз.

#### Scenario: Editor becomes ready
- GIVEN показано «Success»
- WHEN користувач натискає OK
- THEN показується повідомлення про готовність сцени, доступні дії редактора, і за згодою надсилаються `ar_session_ready` з `mode` = `new` і `screen_view` з `screen_name` = `ar_editor`

#### Scenario: No placement before ready
- GIVEN сканування оточення ще не завершено
- WHEN користувач торкається зображення камери
- THEN дій редактора (додати модель, зберегти) на екрані немає, і жодна модель не зʼявляється

#### Scenario: Return from the catalog keeps the session
- GIVEN «Ready for placement», розміщено дві моделі
- WHEN користувач відкриває каталог і повертається без вибору моделі
- THEN сесія не починається спочатку, обидві моделі на своїх місцях; якщо трекінг треба відновити — діє «Limited tracking in the editor»

### Requirement: Restore session start
Відкриття збереженого дизайну SHALL запускати сесію з `mode` = `restore`: «Starting» → «Restore position» з підказкою повернутися на місце збереження (спосіб — ADR-006) і дією Cancel → «Ready for placement» з відновленими моделями, без стартової позиції й сканування оточення. Cancel чи «назад» на Android до готовності — без підтвердження. Retry після збою повертає в «Starting». Дані дизайну й моделі — `design-persistence`. Дизайн на скані — «Plan alignment session states».

#### Scenario: Restored design becomes ready
- GIVEN збережений дизайн з трьома моделями, файли моделей на пристрої
- WHEN користувач відкриває його і місце збереження впізнано
- THEN настає «Ready for placement» з трьома моделями, без кроку стартової позиції й сканування оточення, і надсилається `ar_session_ready` з `mode` = `restore`

#### Scenario: Cancel while restoring the position
- GIVEN показано «Restore position»
- WHEN користувач натискає Cancel
- THEN без підтвердження відкривається головний екран, і надсилається `ar_session_cancelled` з `mode` = `restore` і `stage` = `restore_position`

#### Scenario: Android back while restoring the position
- GIVEN Android, показано «Restore position»
- WHEN користувач робить системне «назад»
- THEN без підтвердження відкривається головний екран, і надсилається `ar_session_cancelled` з `mode` = `restore` і `stage` = `restore_position`

#### Scenario: Restore session fails
- GIVEN показано «Restore position»
- WHEN AR-сесія зупиняється з помилкою, і користувач обирає Retry
- THEN за згодою надіслано `ar_session_failed` з `mode` = `restore` і `error_code` = `ar_session_runtime_failed`, а після Retry показуються «Starting» і «Restore position»

#### Scenario: Retry after failure in a restored design
- GIVEN відновлений дизайн, користувач перемістив модель і не зберіг зміни
- WHEN AR-сесія зупиняється з помилкою, і користувач обирає Retry
- THEN після «Starting» і «Restore position» настає «Ready for placement» з моделями на місцях з останнього збереження

#### Scenario: Linked design restored by corners
- GIVEN Android, збережений дизайн на скані з трьома моделями
- WHEN користувач відкриває його
- THEN «Restore position» показує вирівнювання за кутами плану (`scan-design-link`, «Restore a linked design»), а після вирівнювання настає «Ready for placement» з трьома моделями

#### Scenario: Restore session offline
- GIVEN пристрій без мережі, файли всіх моделей на пристрої
- WHEN користувач відкриває збережений дизайн
- THEN стани «Starting», «Restore position» і «Ready for placement» проходять так само, як з мережею

### Requirement: Plan alignment session states
Для дизайну на скані (`scan-design-link`) сесія SHALL після «Starting» показувати «Align with plan» замість стартової позиції й сканування оточення; у `restore` крок «Restore position» — вирівнювання за кутами (автоматичний режим iOS — ADR-006). Якщо сесію відкрито з плану, Cancel чи «назад» до готовності й Close після збою MUST вести на план, а Retry — знову до вирівнювання з планом. Кути, мініплан і допуск — `scan-design-link`.

#### Scenario: Close after failure on a scan design
- GIVEN новий дизайн на скані «Kitchen», відкритий з плану, показано стан помилки сесії
- WHEN користувач обирає Close
- THEN відкривається план «Kitchen», нового дизайну в списку немає

#### Scenario: Retry after failure on a scan design
- GIVEN дизайн на скані, відкритий з плану, сесія зупинилася з помилкою після вирівнювання
- WHEN користувач обирає Retry
- THEN після «Starting» показується вирівнювання з планом з першого кута, без кроку стартової позиції

#### Scenario: Restore of a linked design cancelled from the plan
- GIVEN збережений дизайн на скані «Kitchen» відкрито зі списку на плані, показано «Restore position»
- WHEN користувач натискає Cancel
- THEN без підтвердження відкривається план «Kitchen», і надсилається `ar_session_cancelled` з `mode` = `restore` і `stage` = `restore_position`

#### Scenario: Plan alignment states offline
- GIVEN пристрій без мережі, відкрито план скану
- WHEN користувач створює дизайн на скані
- THEN «Starting», «Align with plan» і «Ready for placement» проходять так само, як з мережею

### Requirement: Tracking guidance hints
Поки платформа повідомляє про обмежений трекінг, екран AR-сесії дизайну SHALL показувати одну підказку з ресурсів застосунку за причиною: швидкий рух — сповільнитися, мало світла — увімкнути світло, мало деталей — навести на поверхні з текстурою, ініціалізація чи відновлення — повільно рухати телефоном. Коли трекінг відновився, підказка MUST зникати.

#### Scenario: Excessive motion
- GIVEN AR-сесія дизайну, трекінг нормальний
- WHEN користувач різко рухає телефоном і платформа повідомляє про швидкий рух
- THEN показується підказка сповільнитися і надсилається `ar_tracking_hint_shown` з `hint` = `slow_down`

#### Scenario: Low light on a device with another OS language
- GIVEN мова пристрою `uk-UA`
- WHEN трекінг обмежено через мало світла
- THEN підказка увімкнути світло показується англійською з ресурсів застосунку, а не системним текстом, і надсилається `ar_tracking_hint_shown` з `hint` = `low_light`

#### Scenario: Few features
- GIVEN камеру наведено на однотонну стіну
- WHEN платформа повідомляє, що бракує деталей для трекінгу
- THEN показується підказка навести на поверхні з текстурою, і надсилається `ar_tracking_hint_shown` з `hint` = `low_features`

#### Scenario: Hint disappears after recovery
- GIVEN показано підказку про мало деталей
- WHEN трекінг відновився
- THEN підказка зникає

### Requirement: Limited tracking in the editor
Якщо в «Ready for placement» трекінг обмежено, екран SHALL ховати моделі й елементи редактора, крім виходу (під час запису відео — замість виходу зупинка запису, `media-capture`), і вимикати жести. Через 10 с без відновлення MUST показуватися підказка повернутися на стартову позицію зі знімком стартового виду. Дії перезапуску сесії MUST NOT бути (рішення 2026-12-15). Після відновлення моделі й елементи повертаються.

#### Scenario: Tracking lost with placed models
- GIVEN розміщено три моделі
- WHEN трекінг обмежено
- THEN моделі й елементи редактора сховано, жести не діють, видно підказку трекінгу і дію виходу, і надсилається `ar_tracking_hint_shown` з `hint` = `tracking_lost`

#### Scenario: Restore hint after 10 seconds
- GIVEN трекінг обмежений 10 с
- WHEN він не відновився
- THEN показується підказка повернутися на стартову позицію зі знімком стартового виду і надсилається `ar_tracking_hint_shown` з `hint` = `restore_tracking`

#### Scenario: Tracking never recovers
- GIVEN розміщено моделі, показано підказку повернутися на стартову позицію
- WHEN трекінг так і не відновлюється
- THEN на екрані лише підказки й дія виходу, дії перезапуску сесії немає

#### Scenario: Tracking recovered
- GIVEN моделі сховано через обмежений трекінг
- WHEN трекінг відновився
- THEN три моделі видно на тих самих місцях, елементи редактора й жести знову працюють

#### Scenario: Exit while tracking is lost
- GIVEN трекінг обмежений, моделі сховано
- WHEN користувач обирає вихід (на Android — також системне «назад»)
- THEN діє вихід з редактора за `ar-placement`

#### Scenario: Tracking limited while recording a video
- GIVEN триває запис відео (`media-capture`), розміщено дві моделі
- WHEN трекінг обмежено
- THEN моделі сховано, замість дії виходу доступна зупинка запису, запис триває

#### Scenario: Dialog open when tracking is lost
- GIVEN над редактором відкрито діалог з введеним текстом «Kitchen»
- WHEN трекінг обмежено, а потім відновлено
- THEN діалог показується з тим самим текстом

### Requirement: Start view snapshot stays private
Знімок стартового виду SHALL зберігатися лише в памʼяті або приватному кеші застосунку, MUST NOT потрапляти в галерею, аналітику, звіти про збої й логи, і MUST видалятися при виході з AR-сесії. Після завершення процесу знімок не відновлюється. Якщо ADR-006 вимагатиме знімок для відновлення, він зберігається приватно разом з дизайном і видаляється з ним; бекап — за `design-persistence` («Saved designs stay private on the device»). Мініатюра — окремо, за `design-persistence`.

#### Scenario: Snapshot deleted on exit
- GIVEN зроблено знімок стартового виду
- WHEN користувач виходить з AR-сесії
- THEN у памʼяті й кеші застосунку знімка немає

#### Scenario: Snapshot not in the gallery
- GIVEN зроблено знімок стартового виду
- WHEN користувач відкриває галерею пристрою
- THEN знімка там немає

#### Scenario: Snapshot after process death
- GIVEN Android, зроблено знімок стартового виду, застосунок у фоні
- WHEN система завершує процес, а користувач знову запускає застосунок
- THEN у кеші застосунку знімка немає

#### Scenario: Snapshot not in reports
- GIVEN за згодою збирається аналітика, і AR-сесія завершилась збоєм
- WHEN надсилаються `ar_session_failed` і нефатальний звіт
- THEN ні подія, ні звіт, ні лог не містять знімка чи шляху до нього

#### Scenario: Snapshot kept with the design when ADR-006 requires it
- GIVEN ADR-006 вимагає знімок стартового виду для відновлення
- WHEN користувач зберігає дизайн і виходить з AR-сесії
- THEN знімок лишається лише в приватних даних цього дизайну, у галереї пристрою його немає

#### Scenario: Snapshot deleted with the design
- GIVEN ADR-006 вимагає знімок, дизайн «Kitchen» збережено зі знімком
- WHEN користувач видаляє «Kitchen» у галереї застосунку (`gallery`)
- THEN у приватному сховищі застосунку не лишається знімка цього дизайну

### Requirement: Backgrounding and returning to the AR session
Коли застосунок іде у фон або сесію перериває дзвінок, AR-сесія SHALL призупинятися, а розміщені моделі й крок підготовки — зберігатися. Після повернення сесія MUST відновлювати трекінг (діють «Tracking guidance hints» і «Limited tracking in the editor»). Якщо система завершила процес, незбережений дизайн MUST NOT відновлюватися.

#### Scenario: Background in the editor
- GIVEN «Ready for placement», розміщено дві моделі
- WHEN користувач перемикається на інший застосунок і повертається
- THEN відкрито той самий редактор; після відновлення трекінгу обидві моделі на своїх місцях

#### Scenario: Background during the surroundings scan
- GIVEN прогрес сканування оточення 60 %
- WHEN застосунок іде у фон і повертається, а трекінг відновлюється
- THEN сканування продовжується з 60 %

#### Scenario: Incoming call on iOS
- GIVEN iPhone, «Ready for placement»
- WHEN надходить дзвінок і користувач завершує його
- THEN сесія продовжується з відновленням трекінгу, моделі не втрачено

#### Scenario: Process killed in background
- GIVEN Android, у редакторі незбережений дизайн з моделями
- WHEN система завершує процес, а користувач знову запускає застосунок
- THEN відкривається звичайний запуск, нового дизайну в списку немає

### Requirement: AR session failure
Якщо AR-сесія зупинилася з помилкою, екран SHALL показувати стан помилки з поясненням з ресурсів застосунку і діями Retry і Close, без системного тексту й налагоджувальної інформації. Retry починає нову сесію з кроку стартової позиції (у `restore` — за «Restore session start») і відкидає незбережені моделі; якщо вони є, стан помилки MUST попереджати про це до Retry. Close відкриває головний екран. Винятки — «Plan alignment session states» і «AR session failure while recording».

#### Scenario: Session fails during the surroundings scan
- GIVEN триває сканування оточення
- WHEN AR-сесія зупиняється з помилкою
- THEN показується стан помилки з Retry і Close без системного тексту, а за згодою надсилаються `ar_session_failed` з `mode` = `new` і `error_code` = `ar_session_runtime_failed` і нефатальний звіт з тим самим `error_code`

#### Scenario: Retry after failure
- GIVEN показано стан помилки сесії
- WHEN користувач обирає Retry
- THEN показується «Starting», потім крок стартової позиції з прогресом 0 %

#### Scenario: Failure in the editor with placed models
- GIVEN «Ready for placement», розміщено три моделі
- WHEN AR-сесія зупиняється з помилкою
- THEN стан помилки попереджає, що Retry відкине розміщені моделі, і за згодою надсилаються `ar_session_failed` з `error_code` = `ar_session_runtime_failed` і нефатальний звіт

#### Scenario: Retry discards placed models
- GIVEN стан помилки сесії з попередженням про три розміщені моделі
- WHEN користувач обирає Retry
- THEN нова сесія починається з кроку стартової позиції без жодної з трьох моделей

#### Scenario: Failure offline
- GIVEN пристрій без мережі
- WHEN AR-сесія зупиняється з помилкою
- THEN показується той самий стан помилки, а подія й звіт доставляються після появи мережі

### Requirement: AR session failure while recording
Якщо AR-сесія зупинилася з помилкою під час запису відео, запис SHALL зупинятися, а відео — зберігатися (`media-capture`), і стан помилки сесії («AR session failure») MUST показувати повідомлення «Video saved». Якщо відео зберегти не вдалося, спершу MUST показуватися діалог «Video not saved» з «Try Again» і «Discard» (`media-capture`), а після нього — стан помилки сесії з попередженням, що Retry відкине незбережені моделі (рішення координатора 2026-12-17).

#### Scenario: Session fails while recording
- GIVEN триває запис відео (`media-capture`), розміщено дві моделі
- WHEN AR-сесія зупиняється з помилкою, і відео збережено
- THEN запис зупинено, а стан помилки сесії показує повідомлення «Video saved» і попередження, що Retry відкине незбережені моделі

#### Scenario: Session fails while recording and the video cannot be saved
- GIVEN триває запис відео, розміщено дві моделі
- WHEN AR-сесія зупиняється з помилкою, а відео зберегти не вдалося
- THEN спершу показується діалог «Video not saved» з «Try Again» і «Discard» (`media-capture`), а після нього — стан помилки сесії з попередженням, що Retry відкине незбережені моделі

#### Scenario: Session fails while recording offline
- GIVEN пристрій без мережі, триває запис відео
- WHEN AR-сесія зупиняється з помилкою
- THEN відео зберігається на пристрої, і стан помилки сесії показує «Video saved» так само, як з мережею

### Requirement: Screen stays on during AR design sessions
Поки відкрито екран AR-сесії дизайну, екран пристрою SHALL не гаснути через бездіяльність. Після виходу з AR-сесії MUST діяти звичайний системний тайм-аут. Те саме для сканування кімнати вимагає `room-scan` (KAN-40), не ця вимога.

#### Scenario: Idle during the surroundings scan
- GIVEN системний тайм-аут екрана 30 с
- WHEN користувач 60 с тримає телефон без дотиків на екрані AR-сесії
- THEN екран не гасне і сесія триває

#### Scenario: Timeout restored after exit
- GIVEN користувач вийшов з AR-сесії на головний екран
- WHEN минає системний тайм-аут без дотиків
- THEN екран гасне за системним правилом

### Requirement: AR session hints are accessible
Підказки, прогрес, «Success» і стани помилки AR-сесії SHALL оголошуватися екранним читачем (VoiceOver, TalkBack) при появі, а з найбільшим системним шрифтом тексти MUST NOT обрізатися, і всі дії лишаються досяжними.

#### Scenario: Hint announced
- GIVEN увімкнено екранний читач
- WHEN зʼявляється підказка подивитися на відскановану ділянку
- THEN екранний читач оголошує її текст

#### Scenario: Largest font
- GIVEN найбільший системний шрифт
- WHEN показано стан помилки сесії
- THEN пояснення видно повністю, Retry і Close досяжні
