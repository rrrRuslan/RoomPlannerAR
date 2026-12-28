# Налаштування приватності й дозволів

- Гайд (меню й плеєр, вхід «Privacy»): [`user-guide.md`](user-guide.md).
- Згода на першому запуску: [`onboarding-and-consent.md`](onboarding-and-consent.md).
- Оновлення застосунку: [`launch.md`](launch.md), розділи 5 і 6.

## Мета й вимоги OpenSpec
- `analytics`: «Consent can be changed later» (екран `privacy_settings`).
- `permissions`: «Denied permission offers a way to Settings».

Окремого екрана налаштувань у специфікаціях немає. Макетів приватності у Figma немає. **(П)** позначає пропозицію ui-designer; тексти чекають затвердження техліда.

---

## 1. `privacy_settings`

Вхід: меню гайду, рядок «Privacy». «Back» і системне «Назад» повертають у меню, фокус на рядку «Privacy». Мережа не потрібна: офлайн екран і перемикач працюють так само.

### 1.1 Розкладка
Верхня панель як у [`user-guide.md`](user-guide.md), п. 1.2: «Back», заголовок `privacy_title`. Нижче прокрутка, фон `background`, поля 16, зверху 16, знизу safe area + 24.

| Зверху вниз | Значення |
|---|---|
| Рядок перемикача | фон `surfaceVariant`, радіус `md`, padding 16×12, мін. висота 56; `privacy_switch` `titleMedium` `textPrimary`, праворуч Switch (M3 на Android, Cupertino на iOS; увімкнений `primary`). Натискається весь рядок |
| 16, три абзаци | `bodyMedium` `textPrimary`, поля 16 всередині, між ними 12: `privacy_collected`, `privacy_not_collected`, `privacy_off_note` |

### 1.2 Стани
| Стан | Вигляд і поведінка |
|---|---|
| On | перемикач увімкнений |
| Off | вимкнений; так само, коли рішення невідоме |
| Запис триває | перемикач у новому положенні, повторні тапи ігноруються; без спінера |
| Вимкнення збереглося | збір зупиняється одразу, ненадіслані події та звіти видаляються, ідентифікатор аналітики скидається; повідомлення немає |
| Увімкнення збереглося | збір починається з наступної дії |
| Помилка збереження | перемикач повертається в попереднє положення; Snackbar: `privacy_save_failed_on`, якщо попереднє рішення «увімкнено», інакше `privacy_save_failed_off` |

Loading, empty, offline і error для самого екрана не застосовуються: значення локальне й читається одразу.

Snackbar як у [`gallery.md`](gallery.md), п. 3.4: без дії, не менше 4 с (на Android за рекомендованим системою часом для доступності). Повторити можна тим самим перемикачем.

### 1.3 Великий шрифт і вузький екран
320dp, Android 2.0, iOS ≈3.1: підпис рядка переноситься між словами; при `fontScale` понад 1,3 Switch стає під підписом ліворуч **(П)**. Усе прокручується. Слова не розриваються ([`catalog.md`](catalog.md), п. 2.3). Заголовок панелі за [`user-guide.md`](user-guide.md), п. 1.2.

### 1.4 Банер, тема, рух
- Банер зʼєднання під верхньою панеллю + 8. Вміст опускається під нього **(П)**, бо постійний банер накрив би перемикач.
- Light і Dark за токенами. Стан видно положенням перемикача, не лише кольором.
- «Зменшити рух»: перемикач міняється без анімації; зсув під банер без анімації.

### 1.5 Читач екрана
Порядок: банер, «Back», заголовок (heading), перемикач, три абзаци. Рядок один вузол «Analytics and crash reports», роль switch, стан системний (on / off). Фокус при відкритті на заголовку; після помилки лишається на перемикачі, Snackbar озвучується.

### 1.6 Тексти
| Ключ | Текст |
|---|---|
| privacy_title | Privacy |
| privacy_switch | Analytics and crash reports |
| privacy_collected | When this is on, the app collects information about how you use it, and about crashes and errors. |
| privacy_not_collected | It does not collect the text you type, your photos and videos, or the shape and size of your rooms. |
| privacy_off_note | When you turn this off, the app stops collecting and deletes data on this device that has not been sent yet. |
| privacy_save_failed_on | Your choice was not saved. Analytics and crash reports are still on. |
| privacy_save_failed_off | Your choice was not saved. Analytics and crash reports are still off. |

---

## 2. Діалог дозволу
Назва дозволу, пояснення, «Open Settings», «Cancel». Компоненти: Dialog, Button Text. Аналог у Figma: діалог з двома кнопками Main List `444:22522`. Камера: [`ar-session.md`](ar-session.md).
