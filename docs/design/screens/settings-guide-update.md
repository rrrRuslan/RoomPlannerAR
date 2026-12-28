# Довідка, налаштування приватності, гайд

- Гайд (меню й плеєр): [`user-guide.md`](user-guide.md).
- Оновлення застосунку (блокуючий екран, діалог мʼякого оновлення, повідомлення для Flutter Android і «Store cannot be opened»): [`launch.md`](launch.md), розділи 5 і 6.

## Мета й вимоги OpenSpec
- `analytics`: «Consent can be changed later» (екран `privacy_settings`, розділ «Privacy» меню довідки).
- `permissions`: «Denied permission offers a way to Settings».

Окремого екрана налаштувань у специфікаціях немає: налаштування згоди живе у меню довідки.

## Екрани
1. **Розділ «Privacy» у меню гайду** (зріз 5): окремий розділ унизу меню з рядком «Privacy» (відкриває `privacy_settings`), див. [`user-guide.md`](user-guide.md), п. 2.6.
2. **Privacy settings**: Back, заголовок «Privacy», пояснення, перемикач «Analytics and crash reports» (Switch 48dp). Помилка збереження: toast/Snackbar з помилкою.
3. **Permission settings dialog**: назва дозволу, пояснення, «Open Settings», «Cancel».

## Компоненти й токени
Top app bar, рядок списку (`surfaceVariant`, радіус `md`, padding `lg`/`md`), Switch (`primary` у ввімкненому стані), Dialog, Button Primary/Text (діалоги оновлення: `launch.md`). Заголовки `headlineSmall`, пояснення `bodyMedium` `textSecondary`.

## Тексти (англійська)
«Privacy», «Open Settings», «Cancel». Тексти оновлення: `launch.md`.

## Аналог у Figma
Діалог з двома кнопками Main List `444:22522`. Екранів довідки й приватності немає.

## Відкриті питання
1. Текст про згоду потребує юридичного затвердження.
