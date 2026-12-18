# План скану з розділом Designs

## Мета й вимоги OpenSpec
- `floor-plan`: «Floor plan screen», «Floor plan loading and error states», «Details panel», «Floor plan is view-only», «Floor plan accessibility».
- `scan-design-link`: «Create Design action on the plan», «Designs list on the plan», «Linked design furniture on the plan», «Return to the plan from the editor», «Deleting a scan with linked designs», «Design whose scan is unavailable».
- `gallery`: «Gallery item card» (картки дизайнів у списку), «Delete confirmation».

## Структура екрана
- Top app bar: Back, заголовок = назва скану (обрізається трикрапкою, скрінрідер зачитує повністю), дія завантаження/експорту з макета.
- Область 2D-плану (зум, панорама, поворот): стіни, підписи довжин, об’єкти скану. Вибраний дизайн малюється слідами моделей на підлозі в `primary` @40% з контуром `primary`, відмінно від об’єктів скану; без вибору слідів немає.
- Панель «Details» знизу (`surfaceElevated`, радіус `lg` зверху, grabber 36×4): два положення (згорнута/розгорнута). Вміст: метрики (Floor Area, Wall Area, Volume), «Storages», «Tables», розділ «Designs» та дія «Create Design» (Primary, 48dp), доступна в обох положеннях.
- Розділ «Designs»: картки Gallery card (мініатюра, назва, дата), найновіші першими; тап вибирає дизайн (рамка `primary`), повторний тап знімає; на картці дія «Open».

## Стани
- Loading: скелетон плану й панелі, без «Create Design».
- Content: як вище; Designs empty: «No designs for this scan yet. Tap Create Design to start.» (пропозиція).
- Error: закрити екран і відкрити Scans зі Snackbar «The scan could not be opened» (спец.: часткового плану немає).
- Design unreadable: Snackbar «The design could not be opened», план лишається.
- Plan unavailable for design (скан пошкоджено): повідомлення на екрані дизайну «The plan is not available».
- Delete dialog для скану з дизайнами: попередження про кількість дизайнів, що втратять план («2 designs will be kept without the plan»).
- Offline: без змін, мережа не потрібна; банер зʼєднання показується лише як банер.
- Camera denied: «Create Design»/«Open» ведуть у діалог дозволу камери, план лишається.
- Largest font: підписи плану й картки переносяться, панель прокручується; без обрізання.
- Доступність: опис області плану: назва скану, назва вибраного дизайну, «3 models»; вибрана картка має стан selected.

## Компоненти й токени
Top app bar, Detail panel (новий), Gallery card, Button Primary, Dialog, Snackbar, спінер. Токени: `background`, `surfaceElevated`, `surfaceVariant`, `primary`, `separator`, `textPrimary`/`textSecondary`; відступи `lg`/`md`; радіуси `md` (картки), `lg` (панель).

## Тексти (англійська)
«Details», «Floor Area», «Wall Area», «Volume», «Storages», «Tables», «Designs», «Create Design», «Open», «Delete», «Cancel». Пояснення — пропозиції вище.

## Аналог у Figma
Scan report: `3684:18754` (Frame 13904, панель Details над планом), `3688:19279` (Frame 13905, розгорнута), `3688:18998` (Frame 13932, Share), PDF `3691:20871`, `3691:20894`; Scan preview `3883:20750`/`3883:21744`; картки Designs `116:15080`. Розділу «Designs» і «Create Design» немає.

## Відкриті питання
1. Дія «Create Design» у панелі: кнопка в шапці панелі чи плаваюча (рекомендація: шапка панелі, видима в обох положеннях).
2. Колір слідів і напрямок меблів (стрілка фронту) на плані.
3. Чи залишати експорт/Share з макета в цьому ж екрані (потрібне уточнення з `export`).
