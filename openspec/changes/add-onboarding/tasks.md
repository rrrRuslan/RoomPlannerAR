# Tasks: add-onboarding

Тікет: KAN-25. Гілка: `feat/KAN-25-add-onboarding`. API-контракт не змінюється, тож груп `architect` і `backend-dev` немає (вступне відео — перша тема розділу Designs у змісті гайду, `add-user-guide`). Назви тестів: `onboarding_<requirementLowerCamel>_<scenario>` з повною назвою вимоги, наприклад `onboarding_firstLaunchIntroScreen_guideContentIsUnavailable`. Тексти — з ресурсів (`localization`), події — лише з каталогу `analytics`.

## Залежності й блокери

- KAN-39 (змерджено) додав у каталог `analytics` діалог `lower_accuracy_warning`; події попередження в задачах 2.3 і 3.3 — після обгортки аналітики (`add-analytics` 3.3 і 4.3).
- `add-app-launch` — маршрутизація до онбордингу і читання позначки завершення (групи 2 і 3 після неї).
- `add-user-guide` — зміст гайду, теми розділу Designs, програвач відео, стани offline і error з «Retry»; задачі 2.2 і 3.2 після неї.
- `add-device-support` — правило й ознака підтвердження попередження (задачі ar-dev 1.6 і flutter-dev 3.4 там); задачі 2.3 і 3.3 після неї.
- `add-permissions` — екран-пояснення камери: на iOS іде після попередження, на Android — до нього.
- `add-analytics` — екран згоди до онбордингу, події `screen_view`, `onboarding_completed`, `guide_video_opened`.
- `ar-placement`, `ar-session-setup`, `media-capture` (наступні хвилі) — редактор і його елементи керування; задачі 2.4 і 3.4 блоковані до їх затвердження.

## 1. ui-designer — макети

- [ ] 1.1 Опис у `docs/design/` замість макетів (рішення техліда 2026-12-18): інтро, вступне відео в режимі онбордингу (усі стани зі «Skip»), екран порад, попередження про нижчу точність (тексти для iPhone без LiDAR і для Android без Depth API), шість підказок редактора з вказівниками, зокрема з найбільшим системним шрифтом; перевірка: опис і тексти прийняв техлід.

## 2. android-dev — нативний Android

- [x] 2.1 Інтро й екран порад, запис позначки завершення лише за «Continue», системна дія «Назад» на кожному кроці; перевірка: Compose UI-тести `onboarding_firstLaunchIntroScreen_*`, `onboarding_usageTipsConfirmationCompletesOnboarding_*`, `onboarding_onboardingCompletionIsRecordedOnlyOnFinish_*` зелені, зокрема `_guideContentIsUnavailable` і `_completionMarkCannotBeSaved`. Виконано: KAN-101, `feature:onboarding`; названі тести зелені.
- [ ] 2.2 Вступне відео в режимі онбордингу на програвачі `user-guide`: одна тема без перемикання й автопереходу, одна дія «Skip» у кожному стані, «Назад» повертає до інтро; перевірка: UI-тести `onboarding_introVideoDuringOnboarding_*` зелені на емуляторі з вимкненою мережею (`_introVideoOffline`).
- [ ] 2.3 Екран попередження в потоці входу в AR після перевірки ARCore й надання доступу до камери, перед AR-екраном (KAN-83); «Got it» продовжує дію, «Назад» скасовує її; діалог `lower_accuracy_warning` в аналітиці (KAN-39); перевірка: UI-тести `onboarding_lowerAccuracyWarningBeforeTheFirstArSession_*` з підробленим профілем зелені, ручний прогін на пристрої без Depth API (adb-mcp).
- [x] 2.4 Оверлей підказок редактора: два незалежні набори, показ лише у своєму стані, елементи керування доступні; перевірка: UI-тести `onboarding_editorBasicsTipsAreShownOnce_*`, `onboarding_modelEditingTipsAreShownOnce_*`, `onboarding_editorTipsDoNotBlockTheEditor_*` зелені.
  - Виконано: KAN-109, `feature:ar-session-setup` (`editor`); названі тести зелені, на телефоні не перевірено.
- [ ] 2.5 Найбільший системний шрифт; перевірка: UI-тести `onboarding_oneTimeScreensSupportLargeText_*` зелені.

## 3. flutter-dev — Flutter (iOS і Android)

- [x] 3.1 Інтро, екран порад і позначка завершення; «Назад» на Android; перевірка: widget-тести `onboarding_firstLaunchIntroScreen_*`, `onboarding_usageTipsConfirmationCompletesOnboarding_*`, `onboarding_onboardingCompletionIsRecordedOnlyOnFinish_*` зелені на iOS і Android.
- [ ] 3.2 Вступне відео в режимі онбордингу; перевірка: widget- та integration-тести `onboarding_introVideoDuringOnboarding_*` зелені, зокрема офлайн. Стан (KAN-102): екран і widget-тести є, зокрема офлайн; integration-тестів немає.
- [ ] 3.3 Попередження: на iOS — лише «Got it», без жестів закриття; на Android — після надання доступу до камери (KAN-83), «Назад» скасовує вхід; діалог `lower_accuracy_warning` в аналітиці (KAN-39); перевірка: тести `onboarding_lowerAccuracyWarningBeforeTheFirstArSession_*` з підробленим профілем зелені, ручний прогін на iPhone без LiDAR. Стан (KAN-88): попередження і тести є; подію аналітики не додано (аналітики ще немає, KAN-39), ручного прогону на iPhone без LiDAR не було.
- [x] 3.4 Підказки редактора; перевірка: тести `onboarding_editorBasicsTipsAreShownOnce_*`, `onboarding_modelEditingTipsAreShownOnce_*`, `onboarding_editorTipsDoNotBlockTheEditor_*` зелені. Виконано (KAN-110); на пристрої не перевірялося.
- [ ] 3.5 Найбільший системний шрифт; перевірка: тести `onboarding_oneTimeScreensSupportLargeText_*` зелені. Стан (KAN-102): згода, інтро, відео й поради покриті; підказки редактора покриті тестом `onboarding_oneTimeScreensSupportLargeText_editorTips` (KAN-110).

## 4. qa — паритетні кейси

- [ ] 4.1 Паритетні кейси в `docs/qa/parity/onboarding.md`: повний онбординг з відео, підказки редактора, попередження на iPhone без LiDAR і Android без Depth API; перевірка: кейси прогнані на Android (adb-mcp) і iOS, результат у PR.
- [ ] 4.2 Кейси свідомих відмінностей (`proposal.md`): інтро без гайду, перерваний онбординг з інтро, без попередження на LiDAR/Depth API, без чекбокса, незалежні набори підказок; перевірка: кейси прогнані на всіх трьох клієнтах.
- [ ] 4.3 Оновити рядки `onboarding` у `docs/qa/parity-matrix.md`; перевірка: кожна вимога дельти має рядок, статуси відповідають тестам.

## 5. docs-writer — документація

- [ ] 5.1 Запис KAN-25 у `CHANGELOG.md`, `[Unreleased]` → `Added`; перевірка: запис є в diff PR.

## Workflow follow-up

- Після merge архівувати зміну (`/openspec-archive-change add-onboarding`) і додати `## Purpose` у створену специфікацію, якщо OpenSpec залишить заглушку.
