# Tasks

Зміна API-контракту не потрібна: задач для `architect` і `backend-dev` немає. Назви тестів містять `connectivity` і назву вимоги, наприклад `connectivity_ConnectionLostBanner_persistsAcrossNavigation`. Тексти інтерфейсу беруться з мовних ресурсів (лише `en`) за `localization` «Externalized interface strings» і ADR-009 (KAN-38).

## 1. ui-designer

- [x] 1.1 Описи в `docs/design/screens/` (рішення техліда 2026-12-18: замість макетів у Figma) банерів «Internet connection lost» і «Internet connection restored» (іконка, колір, текст, безпечна зона, найбільший шрифт) і спільних станів offline та error з «Retry». Перевірка: описано кожен стан, посилання додано в `docs/design/`. Виконано: KAN-61 (PR #62), `connectivity-banners.md` і `states-error-offline-loading.md`; затвердив техлід 2026-12-22
- [x] 1.2 Розташування банера на повноекранних екранах (сканування, AR, відеоплеєр), щоб він не перекривав основні елементи керування. Перевірка: опис розташування для кожного з цих екранів, за яким усі основні кнопки лишаються видимими. Виконано: KAN-61 (PR #62), `connectivity-banners.md`, «Розташування на повноекранних екранах»; затвердив техлід 2026-12-22

## 2. android-dev

- [x] 2.1 Спільне джерело стану зʼєднання: запуск, зміна мережі, повернення на передній план; мережа без підтвердженого доступу до інтернету — «немає зʼєднання»; Wi-Fi → мобільна мережа — не втрата. Перевірка: юніт-тести на кожен сценарій вимоги «Connection state is tracked across the app» проходять у `./gradlew testDebugUnitTest`
- [x] 2.2 Банери за описом 1.1–1.2 поверх усіх екранів, крім splash: банер про втрату — після 2 с без зʼєднання (якщо ці 2 с минули під час splash — одразу після нього), не перекриває основні елементи керування; банер про відновлення ховається за 2–4 с і без попереднього банера про втрату не показується; на екрані щонайбільше один банер. Тексти з мовних ресурсів (лише `en`) за `add-localization`. Перевірка: Compose UI Test на сценарії вимог «Connection lost banner», «Connection restored banner» і «Connection banners wait for the launch splash» (`connectivity_connectionBannersWaitForTheLaunchSplash_offlineSplashLongerThanTwoSeconds`, `…_splashEndsBeforeTwoSecondsOffline`, `…_connectionReturnsDuringTheSplash`), Roborazzi-знімки обох банерів Примітка: хук `ConnectionBannerController.setSuppressed` підключено до splash у add-app-launch (`LaunchViewModel`); три сценарії покриті Compose UI-тестом `LaunchSplashBannerUiTest` на справжньому екрані splash з оверлеєм банера.
- [x] 2.3 Доступність банерів: безпечна зона з вирізом, найбільший шрифт без обрізання, іконка й текст, оголошення TalkBack без перенесення фокусу. Перевірка: Roborazzi-знімки з максимальним шрифтом і вирізом, UI-тест семантики оголошення
- [x] 2.4 Спільні компоненти станів offline і error з «Retry» в `core:ui`; після повтору — content або empty. Перевірка: `@Preview` і Roborazzi-знімки кожного стану, юніт-тест повтору без зʼєднання
- [ ] 2.5 Автоматичний повтор після відновлення: лише дані екранів, що не завантажилися, по одному разу, без паралельних дублікатів; після повернення на передній план, якщо відновлення сталося у фоні; невдалий повтор дає стан error без циклу; завантаження файлів користувача не повторюються. Перевірка: юніт-тести на сценарії вимоги «Failed loads are retried after the connection is restored» Примітка: механізм (`ReconnectRetryCoordinator`) готовий і покритий юніт-тестами, але стартові дані (разом із каталогом) підключено в add-app-launch (`LaunchDataLoader`: `markFailed`/`markSucceeded`, юніт-тест порядку спроб); лишається сценарій «Missing previews load after the connection returns» (превʼю моделей, зріз 2 каталогу), тому пункт відкритий.
- [x] 2.6 Збережені дані офлайн: кеш оновлюється лише успішною відповіддю через HTTPS з очікуваним статусом і форматом; невалідна відповідь (наприклад, сторінка captive portal) кеш не змінює. Перевірка: юніт-тести репозиторію на сценарії вимоги «Previously loaded data stays available offline» Виконано: KAN-73, кеш стартових даних (`add-app-launch`) і `CatalogConnectivityTest` на чотирьох сценаріях вимоги.
- [ ] 2.7 Відгук на мережеві дії без зʼєднання; перервані завантаження — у стан помилки з повтором, без автоматичного перезапуску. Файл пишеться атомарно (тимчасовий файл, потім перейменування) і перевіряється за розміром, а якщо контракт дає хеш — і за хешем; лише після цього модель позначається доступною. Перевірка: юніт-тести й UI-тест на сценарії вимог «User network actions give feedback while offline» і «Interrupted downloads end in a retryable state»

## 3. flutter-dev

- [ ] 3.1 Спільний провайдер стану зʼєднання за правилами 2.1; поведінка iOS і Android для мережі без доступу до інтернету — в `core/platform/`. Перевірка: юніт-тести на кожен сценарій вимоги «Connection state is tracked across the app», зокрема окремі для iOS і Android, проходять у `flutter test` Стан: реалізовано (KAN-67); рішення платформи про інтернет перевірено лише на емуляторі Android, лишається прогін на пристроях iOS і Android.
- [x] 3.2 Банери за описом 1.1–1.2 і правилами 2.2 поверх усіх маршрутів і повноекранних екранів. Тексти з ARB-ресурсів (лише `en`) за `add-localization`. Перевірка: віджет-тести й golden обох банерів на сценарії вимог «Connection lost banner», «Connection restored banner» і «Connection banners wait for the launch splash» (`connectivity_connectionBannersWaitForTheLaunchSplash_offlineSplashLongerThanTwoSeconds`, `…_splashEndsBeforeTwoSecondsOffline`, `…_connectionReturnsDuringTheSplash`) Виконано: перемикач `bannerSuppressionProvider.suppress()/release()` підключено до splash (`add-app-launch` 5.1, KAN-66); три сценарії покриті тестами на справжньому splash маршруту запуску: `flutter_app/test/features/launch/splash_banners_test.dart`.
- [x] 3.3 Доступність банерів: безпечна зона (Dynamic Island, виріз), найбільший шрифт, оголошення VoiceOver і TalkBack без перенесення фокусу. Перевірка: golden з максимальним шрифтом, віджет-тест семантичного оголошення
- [x] 3.4 Спільні віджети станів offline і error з «Retry» в `core/ui`; після повтору — content або empty. Перевірка: golden кожного стану, віджет-тест повтору без зʼєднання
- [ ] 3.5 Автоматичний повтор після відновлення за правилами 2.5. Перевірка: юніт-тести провайдерів на сценарії вимоги «Failed loads are retried after the connection is restored» Стан: спільний механізм `ReconnectRetry` (`core/network`) зроблено й покрито юніт-тестами, але задача вимагає повтору реального завантажувача, а його ще немає; позначку знято. Підключення: завантажувач запуску (`add-app-launch` 5.2, 5.3, KAN-66) уже реєструє ключ `launch-data` і не губить відновлення під час спроби; лишається каталог (`add-model-catalog`) і превʼю, тому позначка залишається знятою.
- [ ] 3.6 Збережені дані офлайн, відгук на мережеві дії й перервані завантаження за правилами 2.6–2.7: валідна HTTPS-відповідь для кешу, атомарний запис і перевірка файлу моделі. Перевірка: юніт- і віджет-тести на сценарії відповідних вимог

## 4. ar-dev

- [ ] 4.1 Переконатися, що втрата й відновлення зʼєднання не перезапускають AR-сесію й сканування і не зсувають розміщені моделі в `core:ar` і `ar_bridge` (iOS і Android). Перевірка: тест на фізичному пристрої з режимом польоту під час сканування й розміщення за сценаріями вимоги «On-device features work without connection»

## 5. qa

- [ ] 5.1 Описати паритетні кейси для кожного сценарію в `docs/qa/parity/connectivity.md`: кроки з режимом польоту, коротким обривом менше 2 с і Wi-Fi без інтернету, очікуваний результат, позначені відмінності від референсу з proposal.md. Перевірка: кожен сценарій spec.md має кейс
- [ ] 5.2 Додати ручні кейси на фізичних пристроях для VoiceOver (iPhone) і TalkBack (Android): банер озвучується, фокус лишається на місці. Перевірка: кейси пройдено на обох платформах, результат записано в `docs/qa/parity/connectivity.md`
- [ ] 5.3 Автоматизувати E2E: Maestro або Compose UI Test для Android, patrol для Flutter на iOS-симуляторі й Android-емуляторі; AR-сценарії перевіряються вручну на пристроях через adb-mcp. Перевірка: нічний прогін зелений
- [ ] 5.4 Оновити статуси рядків `connectivity` у `docs/qa/parity-matrix.md` за результатами прогонів 5.2–5.3. Перевірка: статус кожного рядка відповідає останньому прогону

## 6. docs-writer

- [ ] 6.1 Додати запис про можливість `connectivity` у `CHANGELOG.md`. Перевірка: запис посилається на KAN-20 і перелічує банери, стани offline/error і повтор після відновлення

## Workflow follow-up

- Архівувати зміну після merge в `main`.
