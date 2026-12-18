# Tasks

Нових операцій API немає, `architect` і `backend-dev` не потрібні; власного UI немає, `ui-designer` не потрібен. Назви тестів — `engagement_<requirementLowerCamel>_<scenario>`, напр. `engagement_reviewRequestEligibility_thirdDesignSaved`. Подія — наявна `review_prompt_requested` (`analytics`).

## 1. android-dev

- [ ] 1.1 Стан запиту оцінки в приватному сховищі застосунку: номер версії (versionName), початок версії, ознака спроби; новий номер версії обнуляє стан, нова збірка з тим самим номером — ні; порядок: перевірка переднього плану → запис ознаки → передача ОС; збій запису ознаки — запит не передається. Підрахунок дизайнів зі сховища `design-persistence` за датою останнього збереження, без сканів; помилка читання — умови не виконано. Початок версії й дата збереження — з одного джерела часу (системний годинник, UTC-мітки); якщо годинник переведено назад і дата збереження раніша за початок версії, дизайн не рахується (крайній випадок, окремого сценарію немає). Перевірка: unit-тести `engagement_reviewRequestEligibility_*`, `engagement_oneReviewRequestPerAppVersion_*`, `engagement_reviewRequestStateStaysPrivate_*`
- [ ] 1.2 Compose, головний екран: перевірка при кожній появі (холодний старт, повернення з екрана чи з фону), затримка 1 с, скасування без зарахування, якщо екран пішов з переднього плану чи поверх нього діалог, меню, режим вибору або клавіатура; завершення процесу до передачі — спроба не зарахована. Перевірка: Compose UI-тести `engagement_reviewRequestMoment_*`
- [ ] 1.3 Системний діалог оцінки Google Play: передача запиту без власного UI й переходу в магазин, помилка магазину й офлайн — без повідомлень і нефатальних звітів, спроба зарахована, `review_prompt_requested` надсилається після передачі, зокрема при помилці Google Play; помилки Google Play не логуються з деталями; журнали без назв і шляхів дизайнів. Перевірка: тести з підробкою системного запиту `engagement_systemRatingDialogOnly_*`, `engagement_reviewRequestWithoutConnection_*`, `engagement_reviewRequestByClient_nativeAndroidClient`

## 2. flutter-dev

- [ ] 2.1 Стан і умови як у 1.1 для iOS (номер версії — CFBundleShortVersionString), зокрема порядок дій і одне джерело часу; стан не скидається autoDispose. Перевірка: unit-тести з назвами 1.1
- [ ] 2.2 Головний екран Flutter, лише iOS: момент запиту як у 1.2 через спостереження за життєвим циклом і маршрутами. На Android перевірка умов і моменту не запускається взагалі. Перевірка: widget-тести `engagement_reviewRequestMoment_*` (iOS)
- [ ] 2.3 iOS: перевірка активної сцени на передньому плані перед записом ознаки, системний діалог оцінки App Store без власного UI; без активної сцени — без запису й без запиту. Android: запит вимкнено повністю, подія не надсилається. Перевірка: тести з підробкою платформного виклику `engagement_oneReviewRequestPerAppVersion_noActiveSceneOnIos`, `engagement_systemRatingDialogOnly_*`, `engagement_reviewRequestWithoutConnection_*`, `engagement_reviewRequestByClient_*`

## 3. qa

- [ ] 3.1 Паритетні кейси в `docs/qa/parity/engagement.md`: iOS debug-збірка (діалог показується щоразу) і нативний Android з внутрішнього тестового треку Google Play — третій дизайн, перезапис одного дизайну, вихід за 1 с, діалог видалення поверх, фон, перезапуск, нова версія, офлайн, Flutter Android без запиту; порівняння з референсом на iPhone. Перевірка: звіт прогону
- [ ] 3.2 Рядки `engagement` у `docs/qa/parity-matrix.md`. Перевірка: кожна вимога дельти має рядок

## 4. docs-writer

- [ ] 4.1 Запис у `CHANGELOG.md` під час archive. Перевірка: запис посилається на KAN-37

## Залежності й блокери

- `design-persistence` (дата останнього збереження, перезапис і копія) блокує 1.1 і 2.1; `gallery` («Gallery main screen», «Selection mode», «Delete confirmation») — передумова 1.2 і 2.2.
- `analytics` («Connectivity and engagement events») — подія вже в каталозі; змін не потрібно.
- 3.1 потребує запису застосунку в Google Play з внутрішнім тестовим треком і iOS debug-збірки; TestFlight діалог не показує.
