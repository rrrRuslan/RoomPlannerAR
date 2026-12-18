# Дизайн-система RoomPlannerAR (KAN-57)

Статус: **чернетка токенів, виведених з макетів**. У Figma вони ще НЕ створені: сервер `figma` дав доступ лише на читання (`use_figma` повертає `Can't call "createPage" in read-only mode`). Щойно в файлі буде право редагування, колекції й компоненти створюються за цим документом.

Figma-файл: https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR (fileKey `jPfoqe0FIzbTQxkrOl3e4c`).

## Джерела в макетах (сторінка `Design`, вузол `13:8676`)
Секції: Main List (`489:13433`), Menu (`489:13434`), Filter (`489:13755`), New session (`489:13756`), Saved session (`489:13757`), Scans (`3688:19883`); панелі навігації — `bottom app bar` (`3670:18290`). Усі екрани є у Light і Dark.
Стара колекція змінних «Variable collection» (26 кольорів) **застаріла**: без scopes і code syntax, з опечатками («Terhiary», «Eror»). Її не змінюємо й не видаляємо; нова система її замінює.

## Принципи
- Лише англійська (ADR-009), телефони, портрет. Тема Light/Dark.
- Зона дотику не менша за 48dp; контраст тексту не менший за AA (4.5:1 звичайний, 3:1 великий).
- Великий шрифт: розміри в sp (Android) і `textScaler` (Flutter); макети не повинні ламатися при масштабі 200%.
- Шрифт у коді системний (Roboto на Android, SF на iOS); у Figma Inter як замінник. Одна шкала розмірів.

## Токени

### Колір (Color: Light / Dark; значення зі старої колекції, де не сказано інше)
| Токен | Light | Dark | Compose `colorScheme` / Flutter `ColorScheme` |
|---|---|---|---|
| color/primary | #FFC424 | #F8CC37 | `primary` |
| color/on-primary | #020203 | #020203 | `onPrimary` |
| color/primary-container | #F5BA1A @20% | #FBE68D @20% | `primaryContainer` |
| color/on-primary-container | #7A5800 | #FBE68D | `onPrimaryContainer` |
| color/background | #F2F2F7 | #020203 | `background` / `surface` |
| color/surface-variant | #E5E5EA | #1C1C1E | `surfaceVariant` (поля, рядки) |
| color/surface-elevated | #FFFFFF | #1C1C1E | `surfaceContainerHigh` (діалоги, шторки) |
| color/surface-strong | #D7D7DD | #323235 | `surfaceContainerHighest` (вторинні кнопки) |
| color/outline | #C6C6C8 | #38383A | `outlineVariant` |
| color/text-primary | #020203 | #FFFFFF | `onSurface` |
| color/text-secondary | #3C3C43 @60% | #EBEBF5 @60% | `onSurfaceVariant` |
| color/text-tertiary | #3C3C43 @30% | #EBEBF5 @30% | лише неактивне (виняток із AA) |
| color/text-accent | #7A5800 | #F8CC37 | `ThemeExtension` |
| color/error | #C62828 | #FF6D6D | `error` |
| color/success | #2E7D32 | #85BD7C | `ThemeExtension` |
| color/glass | #BBBBBB @20% | #BBBBBB @20% | `ThemeExtension` (плашки на фото/AR) |
| color/scrim | #020203 @50% | #020203 @50% | `scrim` |

Відхилення від макетів задля AA (потрібне підтвердження): акцентний текст у Light у макеті #E5A700 (контраст приблизно 2:1) замінено на #7A5800 (приблизно 5.8:1); помилка у Light у макеті #FF3838 замінена на #C62828 (приблизно 5:1); успіх у Light #75DC64 замінений на #2E7D32 (приблизно 4.6:1). Заливка жовтої кнопки #FFC424 з текстом #020203 має контраст понад 10:1.

Примітиви (Primitives, приховані, scope порожній): `yellow/300…800`, `neutral/0…950`, `red/400,700`, `green/400,700`, `alpha/*`. Семантичні токени лише посилаються (alias) на примітиви.

### Відступи (Spacing)
`2xs`=2, `xs`=4, `sm`=8, `md`=10, `lg`=16, `xl`=24, `2xl`=32, `3xl`=48 (dp). Значення 4/8/10/16/24/32 взяті з auto-layout макетів (10 зустрічається 21 раз, тому збережено).

### Радіуси (Radius)
`sm`=10 (поле пошуку), `md`=12 (рядки списку, чіпи), `lg`=28 (кнопки, діалоги, картки), `xl`=48 (таб-бар), `full`=999 (FAB, кола).

### Типографіка (Inter у Figma; ролі макетів змаплені на M3)
| Стиль | Розмір/інтервал | Накреслення | Роль макета | M3 / Flutter `TextTheme` |
|---|---|---|---|---|
| display/medium | 34/41 | Bold | Large Title («Sessions») | `displayMedium` |
| headline/large | 28/34 | Bold | Title1 | `headlineLarge` |
| headline/medium | 22/28 | Bold | Title2 | `headlineMedium` |
| headline/small | 20/25 | Semi Bold | Title3 | `headlineSmall` |
| title/large | 17/22 | Semi Bold | Headline | `titleLarge` |
| title/medium | 16/21 | Semi Bold | Callout emphasized | `titleMedium` |
| title/small | 15/20 | Semi Bold | Subheadline emphasized | `titleSmall` |
| body/large | 17/22 | Regular | Body | `bodyLarge` |
| body/medium | 15/20 | Regular | Subheadline | `bodyMedium` |
| body/small | 13/18 | Regular | Footnote | `bodySmall` |
| label/large | 13/18 | Semi Bold | Footnote emphasized | `labelLarge` |
| label/medium | 12/16 | Medium | Caption1 | `labelMedium` |
| label/small | 11/14 | Semi Bold | Caption2 | `labelSmall` |

### Ефекти
`elevation/dialog` (drop shadow Y8, blur 24, чорний 24%), `elevation/floating` (Y4, blur 12, чорний 20%): для діалогів/шторок і FAB/таб-бару над контентом.

## Code syntax (план)
Android: `MaterialTheme.colorScheme.primary`, `Spacing.md`, `AppShapes.lg`; Flutter (iOS-слот): `Theme.of(context).colorScheme.primary`, `AppSpacing.md`, `AppRadius.lg`. Без `var()`. Токени поза M3 (`text-accent`, `success`, `glass`) живуть у `ThemeExtension` / `CompositionLocal`.

## Компоненти v1 (план, з місць у макетах)
| Компонент | Варіанти/стани | Де в макетах |
|---|---|---|
| Button | Primary (жовта), Secondary (сіра «Back», «Cancel»), Text × Default/Pressed/Disabled; висота 48dp | Filter, діалоги |
| Text field | Default/Focused/Filled/Error/Disabled; пошук (r10, 36 → 48dp зона дотику) | Main List, діалог «Name of scan» |
| Dialog | Alert (Delete Session), Input (Name of scan, error 3–30 символів), Save/Discard | Main List, Scans, New session |
| Banner | Offline / Back online (нових макетів немає; стиль glass-плашок) | немає, створити |
| State | Empty («There are no sessions here!»), Error, Loading (спінер) | Main List, Menu |
| Gallery card | Дизайн/скан; сітка 2–3 колонки і список; вибір (чекбокс) | Main List, Scans |
| Top app bar | Large title; Back/Cancel/Done; іконки help/menu | Main List, Menu |
| Tab | Designs/Scans (pill r48, активна з тональним фоном) + FAB «+» | bottom app bar `3670:18290` |
| Chip | Тег-фільтр з закриттям («Room: Kitchen ×») | Filter, Menu |

## Мапінг на код
- Compose: `lightColorScheme`/`darkColorScheme` з таблиці кольорів; `Typography` з таблиці стилів; `Shapes` з радіусів; відступи й додаткові кольори через `CompositionLocal`.
- Flutter: `ThemeData(colorScheme: ColorScheme.light/dark(...), textTheme: ...)` + `ThemeExtension` (`AppSpacing`, `AppRadius`, `AppExtraColors`).

## Екрани для етапу 2: що вже є на сторінці Design
| Екран | Є в Design | Прогалини |
|---|---|---|
| 1 Онбординг і згода на аналітику | Ні | потрібен весь екран (Light/Dark) |
| 2 Головний екран Designs/Scans | Так (Main List, Scans: список, сітка, пошук, вибір, видалення, empty) | error, offline, loading |
| 3 Каталог моделей | Так (Menu: категорії, сітка, loading, empty, фільтри у Filter) | error, offline |
| 4 Деталі моделі | Частково (шторка Aurora 2D/3D, кольори) | розміри, «Place in AR», error |
| 5 AR-редактор | Так (New session: розміщення, трекінг, збереження, Discard) | стани ADR-006 лишаються нейтральними |
| 6 Вирівнювання за кутами | Частково (хід сканування Scans, підказки) | окремий екран кутів |
| 7 План скану з Designs | Частково (Scan report, PDF) | список Designs на скані |
| 8 Збережений дизайн | Так (Saved session) | rename, share |
| 9 Налаштування, User guide, оновлення | Ні | усі |
| 10 Загальні: banner, діалоги | Діалоги так, banner ні | Banner offline/restored |
