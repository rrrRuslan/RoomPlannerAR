# Tasks: add-app-launch

Тікет: KAN-19. Гілка: `feat/KAN-19-add-app-launch`. API-контракт змінюється, тому перша група — `architect`, окремим PR. Значення тайм-ауту, інтервалу «Later», «Continue» без каталогу й кешованої мінімальної версії затверджено техлідом 2026-12-12 (KAN-17, розділ «Рішення техліда» в `proposal.md`). Наскрізні правила (мінімальні ОС, телефони й портрет, мова й тексти з ресурсів, події аналітики) реалізуються за `device-support`, `localization`, `analytics` і ADR-009, а не в цій зміні.

## 1. architect — контракт і дизайн кешу (окремий PR)

- [ ] 1.1 Додати в `contracts/openapi.yaml` публічну (`security: []`) операцію отримання конфігурації клієнта: мінімальна й рекомендована версії і посилання на сторінку в магазині для кожного клієнта; посилання — `format: uri` з `pattern` на дозволені схеми й хости; перевірка: lint контракту в CI зелений, приклади відповіді покривають сценарії «Version below minimum», «Version below recommended», «Invalid version value in configuration», «Disallowed store link is replaced».
- [ ] 1.2 Визначити публічні операції стартових даних каталогу й гайду — меню категорій, теги, список моделей, зміст гайду — узгоджено зі зміною `add-model-catalog`, з ETag і `Cache-Control`; перевірка: ревʼю контракту техлідом і власником `add-model-catalog`, генерація клієнтів проходить.
- [ ] 1.3 Описати відповіді помилок (5xx, 429 при перевищенні ліміту частоти, невалідне тіло) і обмеження розміру відповіді; перевірка: схеми помилок і 429 є в контракті, lint зелений.
- [ ] 1.4 Написати `openspec/changes/add-app-launch/design.md`: модель локального кешу стартових даних, правила злиття свіжих і кешованих частин, зберігання позначки «Later» разом з рекомендованою версією й датою; перевірка: ревʼю техліда, обидві клієнтські групи посилаються на документ.

## 2. backend-dev — видача конфігурації й стартових даних

- [ ] 2.1 Реалізувати видачу конфігурації клієнта за контрактом 1.1 з налаштуванням версій і посилань для кожного клієнта без перевипуску застосунку; перевірка: контрактні й інтеграційні тести `app-launch: Forced update blocks the app` і `app-launch: Soft update can be postponed` (дані бекенду) зелені.
- [ ] 2.2 Реалізувати видачу стартових даних каталогу й гайду за контрактом 1.2 з ETag; перевірка: інтеграційні тести `app-launch: Launch data cache` (повторний запит без змін повертає 304) і `app-launch: Launch data parts are validated independently` (порожній каталог валідний) зелені.
- [ ] 2.3 Ліміт частоти для публічних стартових операцій з відповіддю 429; перевірка: інтеграційний тест перевищення ліміту зелений.
- [ ] 2.4 Задокументувати в README модуля бекенду налаштування версій і посилань для кожного клієнта; перевірка: опис відповідає фактичним параметрам.

## 3. ui-designer — макети екранів запуску

- [ ] 3.1 Макети в Figma і опис у `docs/design/`: splash, екран завантаження, екрани помилки й офлайну запуску, блокуючий екран оновлення, діалог мʼякого оновлення, зокрема з найбільшим системним шрифтом; перевірка: макети затверджені техлідом, посилання додано в `docs/design/`.

## 4. android-dev — нативний Android

- [ ] 4.1 Splash: повна анімація на першому запуску, пропуск дотиком на наступних, статичний запасний екран, системний splash на Android 12+; перевірка: UI-тести `app-launch: Branded splash on cold start` зелені.
- [ ] 4.2 Завантаження стартових даних паралельно зі splash лише через HTTPS (без cleartext-трафіку), не більше одного виклику кожної операції за спробу, екран завантаження й тайм-аут 10 с; перевірка: unit-тести `app-launch: Launch data is loaded once per cold start` і `app-launch: Launch loading state` зелені, зокрема «Timeout during the first-launch splash».
- [ ] 4.3 Кеш стартових даних у приватному сховищі з окремою перевіркою кожної частини, і свіжої, і кешованої, за `design.md`; перевірка: unit-тести `app-launch: Launch data cache` і `app-launch: Launch data parts are validated independently` зелені, зокрема «Corrupted cached part».
- [ ] 4.4 Екрани помилки й офлайну запуску з «Retry», «Continue» і автоповтором лише після відновлення зʼєднання; перевірка: UI-тести `app-launch: Launch error state without cached catalog` і `app-launch: Launch offline state without cached catalog` зелені на емуляторі з вимкненою мережею.
- [ ] 4.5 Порівняння версій, блокуючий екран примусового оновлення (зокрема системна дія «Назад»), діалог мʼякого оновлення з «Later» на 7 днів, відкриття Google Play з перевіркою посилання і веб-запасним варіантом; перевірка: unit- і UI-тести `app-launch: Version comparison`, `app-launch: Forced update blocks the app`, `app-launch: Soft update can be postponed`, `app-launch: Update action opens the store page` зелені.
- [ ] 4.6 Маршрутизація і правило «онбординг до завершення»; перевірка: UI-тести `app-launch: Launch routing` і `app-launch: Onboarding is shown until completed` зелені, зокрема «Onboarding interrupted» і «Completion mark cannot be read».
- [ ] 4.7 Екрани запуску з найбільшим системним шрифтом; перевірка: UI-тести `app-launch: Launch screens support large text` зелені.

## 5. flutter-dev — Flutter (iOS і Android)

- [ ] 5.1 Splash з тими самими правилами, системний екран запуску iOS і системний splash Android 12+; перевірка: widget- і integration-тести `app-launch: Branded splash on cold start` зелені на iOS і Android.
- [ ] 5.2 Завантаження лише через HTTPS (ATS на iOS, без cleartext на Android), не більше одного виклику кожної операції за спробу, екран завантаження, тайм-аут 10 с і кеш з окремою перевіркою частин за `design.md`; перевірка: unit-тести `app-launch: Launch data is loaded once per cold start`, `app-launch: Launch loading state`, `app-launch: Launch data cache`, `app-launch: Launch data parts are validated independently` зелені.
- [ ] 5.3 Екрани помилки й офлайну з «Retry», «Continue» і автоповтором лише після відновлення зʼєднання; перевірка: widget-тести `app-launch: Launch error state without cached catalog` і `app-launch: Launch offline state without cached catalog` зелені.
- [ ] 5.4 Перевірка версії (зокрема `x.y.z+build`), примусове й мʼяке оновлення, відкриття App Store на iOS і Google Play на Android з перевіркою посилання; перевірка: тести `app-launch: Version comparison`, `app-launch: Forced update blocks the app`, `app-launch: Soft update can be postponed`, `app-launch: Update action opens the store page` зелені на обох платформах.
- [ ] 5.5 Маршрутизація, онбординг до завершення, найбільший системний шрифт; перевірка: тести `app-launch: Launch routing`, `app-launch: Onboarding is shown until completed`, `app-launch: Launch screens support large text` зелені.

## 6. qa — паритетні кейси

- [ ] 6.1 Паритетні кейси з референсом у `docs/qa/parity/app-launch.md`: перший і повторний запуск, пропуск splash, примусове й мʼяке оновлення, запуск офлайн з кешем; перевірка: кейси прогнані на Android (adb-mcp) і iOS, результат у PR.
- [ ] 6.2 Кейси свідомих відмінностей (proposal.md) у `docs/qa/parity/app-launch.md`: «Later» на 7 днів, екран помилки замість порожнього каталогу, одна спроба завантаження, перерваний онбординг показується знову, примусове оновлення з кешу офлайн, автоповтор лише після відновлення зʼєднання; перевірка: кейси прогнані на всіх трьох клієнтах, результат у PR.

## 7. docs-writer — документація

- [ ] 7.1 Оновити рядки `app-launch` у `docs/qa/parity-matrix.md` за результатами груп 2–6; перевірка: кожна вимога `app-launch` має рядок, статуси колонок відповідають тестам.
- [ ] 7.2 Додати запис KAN-19 у `CHANGELOG.md`, `[Unreleased]` → `Added`; перевірка: запис є в diff PR.

## Workflow follow-up

- Після merge `docs-writer` архівує зміну (`/openspec-archive-change add-app-launch`), і `app-launch` зʼявляється в `openspec/specs/`; під час архівації додати `## Purpose` у створену специфікацію, якщо OpenSpec залишить заглушку.
