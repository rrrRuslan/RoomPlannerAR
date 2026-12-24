# Онбординг і згода на аналітику

## Мета й вимоги OpenSpec
- `analytics`: «Consent before data collection», «Consent can be changed later».
- `onboarding`: «First-launch intro screen», «Intro video during onboarding», «Usage tips confirmation completes onboarding», «Onboarding completion is recorded only on finish», «Lower-accuracy warning before the first AR session», «Editor basics tips are shown once», «Model editing tips are shown once», «Editor tips do not block the editor», «One-time screens support large text».
- `app-launch`: «Branded splash on cold start» (перед згодою), «Launch routing».
Порядок: splash, згода, (версія), інтро, вступне відео, поради, головний екран. Тексти беруться з ресурсів локалізації (англійська).

## Екрани й структура
Усі на фоні `background`, поля 16, головна дія внизу, `Button Primary` 48dp на всю ширину.
1. **Consent** (повноекранний, без Back): іконка-логотип 72, заголовок (`headlineMedium`), пояснення (`bodyLarge`, `textSecondary`), дві рівноцінні кнопки однакового розміру й ваги: «Allow» і «Don't allow» (обидві `Button Secondary` з однаковим стилем, жодна не акцентована). Без чекбоксів.
2. **Intro**: логотип, заголовок (`displayMedium`), опис можливостей (3 рядки з іконками `fi-sr-*`), основна дія «Continue» (Primary).
3. **Intro video**: відеоплеєр 16:9, назва теми (`titleLarge`), одна дія «Skip» у правому верхньому куті в усіх станах; кнопки Back немає. Після кінця: дія повторного відтворення й «Skip».
4. **Tips**: заголовок, 3 поради з іконками (освітлення, перешкоди між камерою і поверхнями: меблі, штори, рослини), одна дія «Continue», активна одразу.
5. **Lower-accuracy warning** (звичайний діалог над головним екраном, перед першим входом в AR): пояснення нижчої точності, одна дія «Got it». Без чекбокса; на iOS закривається лише кнопкою. Розміри й тексти: [`ar-session.md`](ar-session.md), п. 1.4.
6. **Editor tips** (по три підказки, два набори): плашка `glass` біля елемента керування зі стрілкою, дії «Next», «Next», «Start»; сцена лишається інтерактивною.

## Компоненти й токени
Button Primary/Secondary, Dialog, глас-плашка (`glass`, радіус `lg`, `onImage`-текст). Відступи `lg`/`xl`; заголовки `headlineMedium`/`displayMedium`; текст `bodyLarge`.

## Стани
- Content: як вище.
- Intro video: loading (спінер 15 с макс.), offline («Retry» + «Skip»), error («Retry» + «Skip»), playing, ended.
- Consent offline: працює без змін. Інтро offline: з ресурсів застосунку.
- Empty: не застосовується.
- Largest font: контент у scroll, основна дія завжди досяжна; тексти не обрізаються.
- Dark/Light обидва.

## Тексти (англійська, за специфікаціями)
Дії: «Allow», «Don't allow», «Continue», «Skip», «Retry», «Got it», «Next», «Start». Заголовки й пояснення в специфікаціях не зафіксовані, пропозиції: «Help us improve RoomPlannerAR», «Design your room in AR», «Tips for best results», «Lower accuracy on this device». Підказки редактора: add model, save design, take photo or video; delete model, confirm placement, replace model.

## Аналог у Figma
Діалоги/плашки: Scans `3883:20750` (Frame 13962, підказки скану) і New session `489:13756` (warning, plain glass-діалог). Екранів онбордингу й згоди немає.

## Відкриті питання
1. Логотип/іконка застосунку: взяти «iOS App Icon» з UI-Kit `3691:21625`?
2. Чи показувати відео-превʼю на інтро (так за специфікацією лише в наступному кроці)?
3. Точні тексти заголовків і порад затверджує продакт.
