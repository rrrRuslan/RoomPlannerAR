# Довідка, налаштування приватності, гайд, оновлення

## Мета й вимоги OpenSpec
- `user-guide`: «Guide entry on the main screen», «Guide menu sections», «Scans section follows scans mode availability», «Guide menu states», «Guide player navigation», «Guide video playback», «Guide video advances to the next topic», «Guide full-screen video», «Guide video load failures», «Guide screens are accessible».
- `analytics`: «Consent can be changed later» (екран `privacy_settings`, розділ «Privacy» меню довідки).
- `app-launch`: «Forced update blocks the app», «Update action opens the store page», «Soft update can be postponed», «Launch screens support large text».
- `permissions`: «Denied permission offers a way to Settings».
Окремого екрана налаштувань у специфікаціях немає: налаштування згоди живе у меню довідки.

## Екрани
1. **Help menu** (вхід з головного екрана: іконка Guide, прихована у режимі вибору): заголовок «User Guide», Back. Розділи «Designs», «Scans» (`titleSmall`, `textSecondary`), рядки тем (іконка 24, назва, шеврон; висота ≥ 48), розділ «Privacy» з рядком «Privacy» (відкриває `privacy_settings`).
2. **Privacy settings**: Back, заголовок «Privacy», пояснення, перемикач «Analytics and crash reports» (Switch 48dp). Помилка збереження: toast/Snackbar з помилкою.
3. **Guide player**: Back, назва теми, позиція «2 of 3», відео 16:9, дії «Previous», «Next», повний екран, пауза. Свайп між темами.
4. **Forced update** (блокуючий, повний екран): іконка, пояснення, одна кнопка «Update». Без Back/закриття.
5. **Soft update dialog**: пояснення, дії «Update» і «Later». Скролиться на великому шрифті.
6. **Permission settings dialog**: назва дозволу, пояснення, «Open Settings», «Cancel».

## Компоненти й токени
Top app bar, рядок списку (`surfaceVariant`, радіус `md`, padding `lg`/`md`), Switch (`primary` у ввімкненому стані), Dialog, Button Primary/Text. Заголовки `headlineSmall`, назви тем `titleMedium`, пояснення `bodyMedium` `textSecondary`.

## Стани
- Меню: content, empty («No topics yet», без «Retry»), loading, offline («Retry»), error («Retry»). Контент з кешу показується без мережі; іконка теми без кешу — без іконки.
- Плеєр: loading (спінер), playing, paused, ended (replay), offline («Retry»), error («Retry»); тайм-аут 15 с, помилка однієї теми не впливає на інші.
- Розділ «Scans» прихований, коли режиму сканів немає на пристрої.
- Update: Flutter Android без магазину: повідомлення про встановлення з каналу тестової дистрибуції; «Store cannot be opened»: повідомлення, діалог лишається.
- Dark/Light; великий шрифт: назви переносяться, дії досяжні.

## Тексти (англійська)
«User Guide», «Designs», «Scans», «Privacy», «Retry», «Update», «Later», «Open Settings», «Cancel». Стани (пропозиції): «No guide topics yet», «Internet connection required», «Something went wrong», «An update is required to continue», «A new version is available», «The store could not be opened». Банер зʼєднання поверх плеєра: «Internet connection lost» (див. `connectivity-banners.md`).

## Аналог у Figma
Menu `489:13434` (список категорій `87:11259`), діалог з двома кнопками Main List `444:22522`, екрани Scans з картками. Екранів довідки, приватності й оновлення немає.

## Відкриті питання
1. Як у меню довідки позначається розділ «Privacy»: рядок усередині User Guide чи окрема секція внизу? Пропозиція: окрема секція внизу.
2. Текст про згоду потребує юридичного затвердження.
3. Куди веде іконка Guide (`?`) у верхній панелі макета: підтверджуємо, що це вхід у User Guide.
