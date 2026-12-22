# Tasks: add-app-launch

Тікет: KAN-19. Гілка: `feat/KAN-19-add-app-launch`. API-контракт змінюється, тому перша група — `architect`, окремим PR. Значення тайм-ауту, інтервалу «Later», «Continue» без каталогу й кешованої мінімальної версії затверджено техлідом 2026-12-12 (KAN-17, розділ «Рішення техліда» в `proposal.md`). Наскрізні правила (мінімальні ОС, телефони й портрет, мова й тексти з ресурсів, події аналітики) реалізуються за `device-support`, `localization`, `analytics` і ADR-009, а не в цій зміні.

## Залежності й блокери

Групи 4 (`android-dev`) і 5 (`flutter-dev`) НЕ стартують, доки в `main` не змерджено всі три:

- ADR-009 «Цільові платформи, форм-фактор і мова інтерфейсу першого релізу» (прийнято; KAN-38, PR #24) — разом з оновленням docs/PROJECT.md і CLAUDE.md модулів (ресурси лише `en`);
- зміну `add-localization` (PR #22) — мова інтерфейсу, тексти лише з ресурсів, формати;
- зміну `add-device-support` (PR #20) — мінімальні ОС (iOS 17, Android 10), лише телефони, портрет.

Інші залежності:

- Задача 1.2 чекає затвердження зміни `add-model-catalog` (операції каталогу); до того `architect` описує лише конфігурацію клієнта (1.1, 1.3).
- Групи 4 і 5 також чекають на 1.4 (`design.md`) і на 3.1 (затверджені описи екранів).

## 1. architect — контракт і дизайн кешу (окремий PR)

- [x] 1.1 Додати в `contracts/openapi.yaml` публічну (`security: []`) операцію отримання конфігурації клієнта: мінімальна й рекомендована версії для кожного з трьох клієнтів (нативний Android `com.roomplannerar.native`, Flutter iOS і Flutter Android `com.roomplannerar.flutter`, ADR-009) і посилання на сторінку в магазині лише для нативного Android і Flutter iOS; посилання — `format: uri`; чи обмежувати його `pattern` у контракті, вирішує `architect` (ідентифікатор конкретного застосунку все одно перевіряє клієнт); перевірка: lint контракту в CI зелений, приклади відповіді покривають сценарії «Version below minimum», «Version below recommended», «Minimum is higher than recommended», «Invalid version value in configuration». Сценарій «Disallowed store link is replaced» покривають клієнтські тести (4.5, 5.4), а не приклади контракту. Виконано: PR #48 (KAN-50), `getClientConfig`; `storeUrl` обмежено `pattern` за схемою й хостом; lint зелений локально (`spectral lint --ruleset contracts/.spectral.yaml contracts/openapi.yaml`), у CI — після KAN-53; чекає апруву техліда.
- [x] 1.2 Визначити публічні операції стартових даних каталогу й гайду — меню категорій, теги, список моделей, зміст гайду — узгоджено зі зміною `add-model-catalog`, з ETag і `Cache-Control`; перевірка: ревʼю контракту техлідом і власником `add-model-catalog`, генерація клієнтів проходить. Виконано: PR #48 (KAN-50), `getCatalogMenu`, `getCatalogTags`, `getCatalogModels`, `getGuide` з `ETag`/304 і `Cache-Control`; генерація `kotlin-spring`, `kotlin` і `dart-dio` проходить; чекає апруву техліда.
- [x] 1.3 Описати відповіді помилок (5xx, 429 при перевищенні ліміту частоти, невалідне тіло) і обмеження розміру відповіді; перевірка: схеми помилок і 429 є в контракті, lint зелений. Виконано: PR #48 (KAN-50), Problem Details, 429/500/503 з `Retry-After`, ліміт тіла 4 MiB (`x-max-body-bytes`); невалідне тіло обробляє клієнт за «Launch data parts are validated independently»; lint зелений локально, у CI — після KAN-53; чекає апруву техліда.
- [x] 1.4 Написати `openspec/changes/add-app-launch/design.md`: модель локального кешу стартових даних, правила злиття свіжих і кешованих частин, зберігання позначки «Later» разом з рекомендованою версією й датою, клієнтський ліміт розміру відповіді й кешу; перевірка: ревʼю техліда, обидві клієнтські групи посилаються на документ. Виконано: KAN-60, `design.md` (посилання — у задачах 4.3 і 5.2); документ і рішення А1–А13 прийняв техлід 2026-12-22.

## 2. backend-dev — видача конфігурації й стартових даних

- [ ] 2.1 Реалізувати видачу конфігурації клієнта за контрактом 1.1 з налаштуванням версій для кожного з трьох клієнтів і посилань для нативного Android і Flutter iOS без перевипуску застосунку; перевірка: контрактні й інтеграційні тести `app-launch: Forced update blocks the app` (зокрема «Versions are set per client») і `app-launch: Soft update can be postponed` (дані бекенду) зелені.
- [ ] 2.2 Реалізувати видачу стартових даних каталогу й гайду за контрактом 1.2 з ETag; перевірка: інтеграційний тест `app-launch: Launch data parts are validated independently` (порожній каталог валідний) зелений; тест ETag/304 — нефункціональний, поза матрицею паритету, назва `app-launch (non-functional): conditional requests`.
- [ ] 2.3 Ліміт частоти для публічних стартових операцій з відповіддю 429; перевірка: інтеграційний тест перевищення ліміту зелений. Це нефункціональний захисний тест: він не трасується в матрицю паритету, назва — `app-launch (non-functional): rate limit`.
- [ ] 2.4 Задокументувати в README модуля бекенду налаштування версій і посилань для кожного клієнта; перевірка: опис відповідає фактичним параметрам.

## 3. ui-designer — описи екранів запуску

- [x] 3.1 Описи в `docs/design/screens/` (рішення техліда 2026-12-18: замість макетів у Figma): splash, екран завантаження, екрани помилки й офлайну запуску, блокуючий екран оновлення, діалог мʼякого оновлення, зокрема з найбільшим системним шрифтом; перевірка: описи затверджені техлідом, посилання додано в `docs/design/`. Виконано: KAN-61 (PR #62), `docs/design/screens/launch.md`; затвердив техлід 2026-12-22.

## 4. android-dev — нативний Android

- [x] 4.1 Splash: повна анімація на першому запуску, пропуск дотиком на наступних, статичний запасний екран, системний splash на Android 12+; за «зменшити рух» — статичний екран 2,5 с; перевірка: UI-тести `app-launch: Branded splash on cold start` зелені, зокрема `appLaunch_brandedSplashOnColdStart_reduceMotionOnFirstLaunch`, `appLaunch_brandedSplashOnColdStart_reduceMotionOnRepeatLaunch` і `appLaunch_brandedSplashOnColdStart_animationCannotBePlayedOnFirstLaunch`.
- [x] 4.2 Завантаження стартових даних паралельно зі splash; транспорт за ADR-010 (лише HTTPS, системне сховище сертифікатів, без cleartext, у release без довіри до користувацьких CA, без pinning); не більше одного виклику кожної операції за спробу, екран завантаження й тайм-аут 10 с; перевірка: unit-тести `app-launch: Launch data is loaded once per cold start` і `app-launch: Launch loading state` зелені, зокрема «Timeout during the first-launch splash».
- [x] 4.3 Кеш стартових даних у приватному сховищі з окремою перевіркою кожної частини, і свіжої, і кешованої, за `design.md`; перевірка: unit-тести `app-launch: Launch data cache` і `app-launch: Launch data parts are validated independently` зелені, зокрема «Corrupted cached part» і «Oversized response is invalid» (клієнтський ліміт розміру з `design.md`).
- [x] 4.4 Екрани помилки й офлайну запуску з «Retry», «Continue» і автоповтором лише після відновлення зʼєднання; перевірка: UI-тести `app-launch: Launch error state without cached catalog` і `app-launch: Launch offline state without cached catalog` зелені на емуляторі з вимкненою мережею. Системна «Назад» на Android згортає застосунок: тести вимоги «Android back on launch screens» (`appLaunch_androidBackOnLaunchScreens_backOnTheLaunchErrorScreen`, `appLaunch_androidBackOnLaunchScreens_backOnTheLaunchOfflineScreen`, `appLaunch_androidBackOnLaunchScreens_backWhileLaunchDataIsLoading`).
- [x] 4.5 Порівняння версій, блокуючий екран примусового оновлення (зокрема системна дія «Назад»), діалог мʼякого оновлення з «Later» на 7 днів, відкриття Google Play з перевіркою посилання (точні схема й хост, `id` цього застосунку) і веб-запасним варіантом; перевірка: unit- і UI-тести `app-launch: Version comparison`, `app-launch: Forced update blocks the app`, `app-launch: Soft update can be postponed`, `app-launch: Update action opens the store page` зелені, зокрема `appLaunch_forcedUpdateBlocksTheApp_freshConfigurationLiftsACachedForcedUpdate`, `appLaunch_forcedUpdateBlocksTheApp_cachedForcedUpdateStaysWhenRefreshFailsOrStillRequiresIt`, `appLaunch_softUpdateCanBePostponed_tapOutsideKeepsTheSoftUpdateDialog` і `appLaunch_softUpdateCanBePostponed_androidBackActsAsLater`.
- [ ] 4.6 Маршрутизація і правило «онбординг до завершення»; перевірка: UI-тести `app-launch: Launch routing` і `app-launch: Onboarding is shown until completed` зелені, зокрема «Onboarding interrupted» і «Completion mark cannot be read».
- [x] 4.7 Екрани запуску з найбільшим системним шрифтом; перевірка: UI-тести `app-launch: Launch screens support large text` зелені.
- [ ] 4.8 Фонове оновлення стартових даних у сеансі після відновлення зʼєднання; блокуючий екран одразу або після виходу з AR-сесії чи редагування дизайну; без мʼякого оновлення посеред сеансу; перевірка: unit- і UI-тести `app-launch: Cached launch data is refreshed in session` зелені, зокрема `appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateIsDeferredInTheCatalogOpenedFromTheEditor`, AR-сценарії — на фізичному пристрої (adb-mcp).

## 5. flutter-dev — Flutter (iOS і Android)

- [ ] 5.1 Splash з тими самими правилами, системний екран запуску iOS і системний splash Android 12+; за «зменшити рух» — статичний екран 2,5 с; перевірка: widget- і integration-тести `app-launch: Branded splash on cold start` зелені на iOS і Android, зокрема `appLaunch_brandedSplashOnColdStart_reduceMotionOnFirstLaunch`, `appLaunch_brandedSplashOnColdStart_reduceMotionOnRepeatLaunch` і `appLaunch_brandedSplashOnColdStart_animationCannotBePlayedOnFirstLaunch`.
- [ ] 5.2 Завантаження; транспорт за ADR-010 (лише HTTPS, системне сховище сертифікатів, ATS без винятків на iOS, без cleartext і без довіри до користувацьких CA в release на Android, без pinning); не більше одного виклику кожної операції за спробу, екран завантаження, тайм-аут 10 с і кеш з окремою перевіркою частин і клієнтським лімітом розміру за `design.md`; перевірка: unit-тести `app-launch: Launch data is loaded once per cold start`, `app-launch: Launch loading state`, `app-launch: Launch data cache`, `app-launch: Launch data parts are validated independently` зелені.
- [ ] 5.3 Екрани помилки й офлайну з «Retry», «Continue» і автоповтором лише після відновлення зʼєднання; перевірка: widget-тести `app-launch: Launch error state without cached catalog` і `app-launch: Launch offline state without cached catalog` зелені. Системна «Назад» на Android згортає застосунок: тести вимоги «Android back on launch screens» (`appLaunch_androidBackOnLaunchScreens_backOnTheLaunchErrorScreen`, `appLaunch_androidBackOnLaunchScreens_backOnTheLaunchOfflineScreen`, `appLaunch_androidBackOnLaunchScreens_backWhileLaunchDataIsLoading`).
- [ ] 5.4 Перевірка версії (зокрема `x.y.z+build`), примусове й мʼяке оновлення, відкриття App Store на iOS з перевіркою посилання (точні схема й хост, ідентифікатор цього застосунку); на Android «Update» лише показує повідомлення про тестову дистрибуцію й не відкриває посилань («Flutter Android has no store listing»), системна дія «Назад» на блокуючому екрані на Android; перевірка: тести `app-launch: Version comparison`, `app-launch: Forced update blocks the app`, `app-launch: Soft update can be postponed`, `app-launch: Update action opens the store page` зелені на обох платформах, зокрема `appLaunch_forcedUpdateBlocksTheApp_freshConfigurationLiftsACachedForcedUpdate`, `appLaunch_forcedUpdateBlocksTheApp_cachedForcedUpdateStaysWhenRefreshFailsOrStillRequiresIt`, `appLaunch_softUpdateCanBePostponed_tapOutsideKeepsTheSoftUpdateDialog` і (лише Android) `appLaunch_softUpdateCanBePostponed_androidBackActsAsLater`.
- [ ] 5.5 Маршрутизація, онбординг до завершення, найбільший системний шрифт; перевірка: тести `app-launch: Launch routing`, `app-launch: Onboarding is shown until completed`, `app-launch: Launch screens support large text` зелені.
- [ ] 5.6 Фонове оновлення стартових даних у сеансі після відновлення зʼєднання з відкладеним блокуючим екраном під час AR-сесії чи редагування дизайну; перевірка: тести `app-launch: Cached launch data is refreshed in session` зелені на iOS і Android, зокрема `appLaunch_cachedLaunchDataIsRefreshedInSession_forcedUpdateIsDeferredInTheCatalogOpenedFromTheEditor`, AR-сценарії — на фізичних пристроях.

## 6. qa — паритетні кейси

- [ ] 6.1 Паритетні кейси з референсом у `docs/qa/parity/app-launch.md`: перший і повторний запуск, пропуск splash, примусове й мʼяке оновлення, запуск офлайн з кешем; перевірка: кейси прогнані на Android (adb-mcp) і iOS, результат у PR.
- [ ] 6.2 Кейси свідомих відмінностей (proposal.md) у `docs/qa/parity/app-launch.md`: «Later» на 7 днів, екран помилки замість порожнього каталогу, одна спроба завантаження, перерваний онбординг показується знову, примусове оновлення з кешу офлайн, автоповтор лише після відновлення зʼєднання, оновлення в сеансі з відкладеним примусовим оновленням під час AR-сесії, «Update» у Flutter Android без посилань; перевірка: кейси прогнані на всіх трьох клієнтах, результат у PR.

## 7. docs-writer — документація

- [ ] 7.1 Оновити рядки `app-launch` у `docs/qa/parity-matrix.md` за результатами груп 2–6; перевірка: кожна вимога `app-launch` має рядок, статуси колонок відповідають тестам.
- [ ] 7.2 Додати запис KAN-19 у `CHANGELOG.md`, `[Unreleased]` → `Added`; перевірка: запис є в diff PR.

## Workflow follow-up

- Після merge `docs-writer` архівує зміну (`/openspec-archive-change add-app-launch`), і `app-launch` зʼявляється в `openspec/specs/`; під час архівації додати `## Purpose` у створену специфікацію, якщо OpenSpec залишить заглушку.
