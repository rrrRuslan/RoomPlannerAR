# Tasks: add-app-launch

Тікет: KAN-19. Гілка: `feat/KAN-19-add-app-launch`. API-контракт змінюється, тому перша група — `architect`, окремим PR. Відкриті питання техліду (тайм-аут, інтервал повтору мʼякого оновлення, «Continue» без каталогу, кешована мінімальна версія) закриваються до старту групи 3.

## 1. architect — контракт (окремий PR)

- [ ] 1.1 Додати в `contracts/openapi.yaml` операцію отримання конфігурації клієнта: мінімальна й рекомендована версії і посилання на сторінку в магазині для кожного клієнта (нативний Android, Flutter iOS, Flutter Android); перевірка: lint контракту в CI зелений, приклади відповіді покривають сценарії «Version below minimum», «Version below recommended», «Invalid version value».
- [ ] 1.2 Визначити операцію (або набір операцій) стартових даних каталогу й гайду — меню категорій, теги, список моделей, зміст гайду — узгоджено зі зміною `add-model-catalog`, з полем версії або ETag для кешу; перевірка: ревʼю контракту техлідом і власником `add-model-catalog`, генерація клієнтів проходить.
- [ ] 1.3 Описати відповіді помилок (5xx, невалідне тіло) і обмеження розміру відповіді; перевірка: схеми помилок є в контракті, lint зелений.

## 2. backend-dev — видача конфігурації й стартових даних

- [ ] 2.1 Реалізувати видачу конфігурації клієнта за контрактом 1.1 з налаштуванням версій і посилань для кожного клієнта без перевипуску застосунку; перевірка: контрактні й інтеграційні тести `app-launch: Forced update blocks the app` і `app-launch: Soft update can be postponed` (дані бекенду) зелені.
- [ ] 2.2 Реалізувати видачу стартових даних каталогу й гайду за контрактом 1.2 з підтримкою умовних запитів (ETag або версія); перевірка: інтеграційні тести `app-launch: Launch data cache` (повторний запит без змін) і `app-launch: Launch data parts are validated independently` (порожній каталог валідний) зелені.
- [ ] 2.3 Задокументувати в `backend/` налаштування версій для кожного клієнта; перевірка: опис у README модуля відповідає фактичним параметрам.

## 3. android-dev — нативний Android

- [ ] 3.1 Splash: повна анімація на першому запуску, пропуск дотиком на наступних, статичний запасний екран, системний splash на Android 12+; перевірка: UI-тести `app-launch: Branded splash on cold start` зелені.
- [ ] 3.2 Одноразове завантаження стартових даних паралельно зі splash, екран завантаження й тайм-аут; перевірка: unit-тести `app-launch: Launch data is loaded once per cold start` і `app-launch: Launch loading state` зелені, зокрема рівно один запит на шляху з онбордингом.
- [ ] 3.3 Локальний кеш стартових даних з окремою перевіркою кожної частини; перевірка: unit-тести `app-launch: Launch data cache` і `app-launch: Launch data parts are validated independently` зелені.
- [ ] 3.4 Екрани помилки й офлайну запуску з «Retry», «Continue» і автоповтором при відновленні мережі; перевірка: UI-тести `app-launch: Launch error state without cached catalog` і `app-launch: Launch offline state without cached catalog` зелені на емуляторі з вимкненою мережею.
- [ ] 3.5 Порівняння версій, блокуючий екран примусового оновлення (зокрема системна дія «Назад»), діалог мʼякого оновлення з «Later» та інтервалом повтору, відкриття Google Play з веб-запасним варіантом; перевірка: unit- і UI-тести `app-launch: Version comparison`, `app-launch: Forced update blocks the app`, `app-launch: Soft update can be postponed`, `app-launch: Update action opens the store page` зелені.
- [ ] 3.6 Маршрутизація й правило «онбординг до завершення»; перевірка: UI-тести `app-launch: Launch routing` і `app-launch: Onboarding is shown until completed` зелені, зокрема сценарій «Onboarding interrupted».
- [ ] 3.7 Тексти екранів запуску лише з ресурсів (англійська), портретна орієнтація, великий шрифт; перевірка: lint на hard-coded рядки без помилок, UI-тести `app-launch: Launch texts come from localization resources` і `app-launch: Launch screens are portrait on phones` зелені.

## 4. flutter-dev — Flutter (iOS і Android)

- [ ] 4.1 Splash з тими самими правилами, системний екран запуску iOS і системний splash Android 12+; перевірка: widget- і integration-тести `app-launch: Branded splash on cold start` зелені на iOS і Android.
- [ ] 4.2 Одноразове завантаження, екран завантаження, тайм-аут і кеш з окремою перевіркою частин; перевірка: unit-тести `app-launch: Launch data is loaded once per cold start`, `app-launch: Launch loading state`, `app-launch: Launch data cache`, `app-launch: Launch data parts are validated independently` зелені.
- [ ] 4.3 Екрани помилки й офлайну з «Retry», «Continue» і автоповтором; перевірка: widget-тести `app-launch: Launch error state without cached catalog` і `app-launch: Launch offline state without cached catalog` зелені.
- [ ] 4.4 Перевірка версії, примусове й мʼяке оновлення, відкриття App Store на iOS і Google Play на Android; перевірка: тести `app-launch: Version comparison`, `app-launch: Forced update blocks the app`, `app-launch: Soft update can be postponed`, `app-launch: Update action opens the store page` зелені на обох платформах.
- [ ] 4.5 Маршрутизація, онбординг до завершення, тексти з ресурсів локалізації, портрет; перевірка: тести `app-launch: Launch routing`, `app-launch: Onboarding is shown until completed`, `app-launch: Launch texts come from localization resources`, `app-launch: Launch screens are portrait on phones` зелені, `flutter analyze` без попереджень про hard-coded рядки.

## 5. qa — паритетні кейси

- [ ] 5.1 Паритетні E2E-кейси з референсом: перший і повторний запуск, пропуск splash, примусове й мʼяке оновлення, запуск офлайн з кешем; перевірка: кейси описані в `docs/qa/` і прогнані на Android (adb-mcp) і iOS, результат у PR.
- [ ] 5.2 E2E-кейси свідомих відмінностей (proposal.md): «Later» не повторюється, екран помилки замість порожнього каталогу, один запит стартових даних, перерваний онбординг показується знову, примусове оновлення з кешу офлайн; перевірка: кейси прогнані на всіх трьох клієнтах, результат у PR.

## 6. docs-writer — документація

- [ ] 6.1 Оновити рядки `app-launch` у `docs/qa/parity-matrix.md` за результатами груп 2–5; перевірка: кожна вимога `app-launch` має рядок і статуси колонок відповідають тестам.
- [ ] 6.2 Додати запис KAN-19 у `CHANGELOG.md`, `[Unreleased]` → `Added`; перевірка: запис є в diff PR.

## Workflow follow-up

- Після merge `docs-writer` архівує зміну (`/openspec-archive-change add-app-launch`), і `app-launch` зʼявляється в `openspec/specs/`; під час архівації додати `## Purpose` у створену специфікацію, якщо OpenSpec залишить заглушку.
