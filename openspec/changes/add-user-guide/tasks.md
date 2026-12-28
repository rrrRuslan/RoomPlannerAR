# Tasks: add-user-guide

Тікет: KAN-26. Гілка: `feat/KAN-26-add-user-guide`. Контракт змінюється — перша група `architect`, окремий PR. Тести: `userGuide_<requirementLowerCamel>_<scenario>`, напр. `userGuide_guideMenuSections_topicsForIosOnly`. Тексти — `localization`, події — каталог `analytics`, зʼєднання — `connectivity`, профіль пристрою — `device-support`.

## Залежності й блокери

- `app-launch` (KAN-19): завантаження й кеш змісту гайду; 1.1 розширює операцію змісту гайду з задачі 1.2 `app-launch`.
- `device-support` (KAN-22), `connectivity` (KAN-20), `gallery` (режим вибору для 4.1/5.1), `onboarding` (`add-onboarding`, PR #30: перевикористовує плеєр).
- KAN-39 (змерджено): `guide_video_opened` при кожній зміні поточної теми; `guide_video_failed`: offline → `network_unavailable`, тайм-аут → `timeout`, 404 → `not_found`, інша помилка сервера чи формату → `server_error`. Код для 404 уточнює техлід (ADR-013, питання 6). Події в задачах 4.5 і 5.5 — у зрізі 5, після обгортки аналітики (`add-analytics` 3.3 і 4.3).
- Групи 4 і 5 — після 1.1 (контракт) і 3.1 (макети).
- Відео можуть бути вертикальними чи горизонтальними, у першому змісті всі вертикальні, 384 × 848. Плеєри (4.3, 5.3) беруть пропорції із самого відео, а не з припущення 16:9.
- 2.1 і 2.2 не чекають групи 8: `guide.json` і маленькі файли для тестів створюють самі тести. Перший зміст (8.2) потрапляє в образ після merge 2.1–2.2 і копіювання файлів на середовище.

## 1. architect — контракт (окремий PR)

- [x] 1.1 Тема гайду в `contracts/openapi.yaml`: ідентифікатор, розділ (`designs`/`scans`), порядок, назва, іконка й відео (`format: uri`, HTTPS) і необовʼязкове поле платформ (`ios`, `android`; відсутнє — для всіх); перевірка: lint зелений, приклади покривають «Both sections present», «Topics for iOS only», тема лише для Android, «Invalid topic is skipped». Виконано: PR #48 (KAN-50), `getGuide`, приклад `contracts/examples/guide.json`; lint зелений локально, у CI — після KAN-53; чекає апруву техліда.
- [x] 1.2 Видача відео й іконок: HTTPS, лише за ідентифікатором із контракту з фіксованого сховища (без шляху від клієнта), один діапазон у range-запиті, rate limiting, `X-Content-Type-Options: nosniff`, `Cache-Control` для іконок; перевірка: ревʼю техліда. Виконано: PR #48 (KAN-50), `getAsset`: 404 для відсутнього файлу, невідомого чи невалідного id (зокрема `../`), як у 2.2; `nosniff` на всіх відповідях; чекає апруву техліда.

## 2. backend-dev — зміст гайду й медіа

- [x] 2.1 Зміст гайду за 1.1 з розділами, порядком і платформами: `guide.json` з ресурсів образу за [contracts/catalog/README.md](../../../contracts/catalog/README.md), розділ 4, зокрема кожен рядок таблиці станів; перевірка: контрактний і інтеграційний тести `userGuide_guideMenuSections_*`, інтеграційний тест «без `guide.json` каталог працює».
- [x] 2.2 Відео з range-запитами за 1.2 (`mp4` і `video/mp4` в `assets.json`) і 404 для відсутнього файлу, невідомого id і `../`; перевірка: інтеграційні тести `userGuide_guideVideoPlayback_*` і `userGuide_guideVideoLoadFailures_serverErrorOrMissingVideo`.

## 3. ui-designer — макети

- [x] 3.1 Figma й `docs/design/`: дія гайду, меню (content, empty, offline, error, loading), плеєр зі станами відео, найбільший шрифт; перевірка: затвердження техліда. Виконано: PR #172 (KAN-92), затверджено техлідом 2026-12-28; стани описано текстом, без Figma.

## 4. android-dev — нативний Android

- [x] 4.1 Дія гайду (прихована в режимі вибору), меню з фільтрацією за платформою, невалідних тем і розділу Scans за профілем; перевірка: Compose UI-тести `userGuide_guideEntryOnTheMainScreen_*`, `userGuide_guideMenuSections_*`, `userGuide_scansSectionFollowsScansModeAvailability_*`.
- [x] 4.2 Стани меню, «Retry» через операцію стартових даних `app-launch`, автозавантаження після відновлення зʼєднання; кеш іконок: імʼя файлу — хеш URL, лише `image/*`, до 512 КБ на файл і 4 МБ разом з витісненням найдавніше запитаної ([ADR-002](../../../docs/adr/ADR-002-contract-first-openapi.md), «Виняток: файли за URL»), оновлення лише валідною HTTPS-відповіддю; перевірка: тести `userGuide_guideMenuStates_*`, прогін з вимкненою мережею (adb-mcp).
- [x] 4.3 Плеєр: навігація, автостарт, автоперехід, повний екран з елементами Media3, «Назад», без редиректів, пауза у фоні, звук з гучністю медіа; перевірка: тести `userGuide_guidePlayerNavigation_*`, `userGuide_guideVideoPlayback_*`, `userGuide_guideVideoAdvancesToTheNextTopic_*`, `userGuide_guideFullScreenVideo_*`.
- [x] 4.4 Offline й error відео, тайм-аут 15 с, «Retry», автостарт після відновлення зʼєднання; перевірка: тести `userGuide_guideVideoLoadFailures_*`.
- [ ] 4.5 Доступність і події за каталогом після KAN-39; перевірка: тести `userGuide_guideScreensAreAccessible_*` і `analytics_onboardingAndUserGuideEvents_*` для гайду. Android: доступність і тести `userGuide_guideScreensAreAccessible_*` готові, порядок, подвійний дотик і повернення фокуса з TalkBack перевірено на емуляторі (озвучення оголошень не перевірено, фізичний пристрій теж); події `guide_video_*` (зріз 5) не зроблені.

## 5. flutter-dev — Flutter (iOS і Android)

- [x] 5.1 Дія гайду, меню з фільтрацією за платформою, невалідних тем і розділу Scans (на iPhone без LiDAR його немає); перевірка: widget-тести `userGuide_guideEntryOnTheMainScreen_*`, `userGuide_guideMenuSections_*`, `userGuide_scansSectionFollowsScansModeAvailability_*`. Виконано: KAN-96
- [x] 5.2 Стани меню, «Retry» й автозавантаження, кеш іконок за правилами 4.2; перевірка: тести `userGuide_guideMenuStates_*` на iOS і Android. Виконано: KAN-96; на пристроях і симуляторі не перевірено
- [ ] 5.3 Плеєр: навігація, автостарт, автоперехід, повний екран (власний, на тому самому плеєрі), перевірка URL (`https` і хост API) до передачі плеєру, «Назад» на Android, пауза у фоні, звук у беззвучному режимі iOS; перевірка: тести `userGuide_guidePlayerNavigation_*`, `userGuide_guideVideoPlayback_*` (зокрема `iosSilentMode` на пристрої), `userGuide_guideVideoAdvancesToTheNextTopic_*`, `userGuide_guideFullScreenVideo_*`.
- [x] 5.4 Offline й error відео, тайм-аут 15 с, «Retry», автостарт після відновлення зʼєднання; перевірка: тести `userGuide_guideVideoLoadFailures_*`. Виконано: KAN-96; на пристроях і симуляторі не перевірено.
- [ ] 5.5 Доступність (VoiceOver, TalkBack, шрифт) і події за каталогом після KAN-39; перевірка: тести `userGuide_guideScreensAreAccessible_*` і `analytics_onboardingAndUserGuideEvents_*` для гайду.

## 6. qa — паритет

- [ ] 6.1 Кейси в `docs/qa/parity/user-guide.md` для кожного сценарію і свідомих відмінностей з `proposal.md`; перевірка: прогін на трьох клієнтах, результат у PR.
- [ ] 6.2 Рядки `user-guide` у `docs/qa/parity-matrix.md`; перевірка: кожна вимога має рядок.

## 7. docs-writer — документація

- [ ] 7.1 Запис KAN-26 у `CHANGELOG.md`, `[Unreleased]` → `Added`; перевірка: запис у diff PR.

## 8. devops — гайд у конвертері й перший зміст

- [x] 8.1 Конвертер за [contracts/catalog/README.md](../../../contracts/catalog/README.md): опис `guide.json`, перевірка й перестановка блоків відео, lock `videos`, `guide.json` і доповнений `assets.json`, `E_VIDEO_UNSUPPORTED`; у `catalog.yml` — заборона відеофайлів у git; `docs/runbooks/catalog.md` — як додати чи замінити тему; перевірка: тести з розділу 3 того самого файлу зелені в CI, `render --check` без `guide.json` нічого не змінює.
- [ ] 8.2 Перший зміст за розділом 5: `infra/catalog/source/guide.json`, lock і згенеровані JSON. Відео лежать у каталозі оригіналів на машині техліда; перевірка: `convert`, `render`, `verify` без помилок, `avmediainfo` без помилок на семи готових файлах, `getGuide` на dev віддає сім тем, з них дві (Scans) з `platforms: ["ios"]`, а відео відтворюється за URL з них. Зроблено (KAN-93): опис, lock і JSON; `convert`, `render`, `verify` і `avmediainfo` без помилок. Лишилося: перевірка `getGuide` на dev і відтворення відео за URL — після merge KAN-94.

## Workflow follow-up

- Після merge — `/openspec-archive-change add-user-guide`, додати `## Purpose`, якщо OpenSpec залишить заглушку.
