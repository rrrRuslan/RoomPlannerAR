# Дизайн-система RoomPlannerAR (KAN-57)

Дизайн-система ведеться в цьому репозиторії. У Figma нічого не пишемо: файл читається лише через Figma MCP. Dev-агенти переносять токени з таблиць нижче в код без звернення до Figma.

Джерело макетів: https://www.figma.com/design/jPfoqe0FIzbTQxkrOl3e4c/PlannerAR (fileKey `jPfoqe0FIzbTQxkrOl3e4c`), сторінка `Design` (`13:8676`). Макети всіх екранів є у Light і Dark. Усі значення нижче виміряні на макетах; нічого не змінено задля контрасту (рішення техліда 2026-12-18).

**Застаріло:** колекція змінних Figma «Variable collection» (26 кольорів, без scopes і code syntax, з опечатками «Terhiary», «Eror»). Не використовувати; цей README її замінює. У Figma її не змінюємо.

## Принципи
- Лише англійська (ADR-009), телефони, портрет, Light і Dark.
- Зона дотику не менша за 48dp (візуально елемент може бути меншим, наприклад поле пошуку 36dp). Великий шрифт: sp (Android) і `textScaler` (Flutter); тексти переносяться, не обрізаються.
- Шрифти: у коді системні (Roboto на Android, SF на iOS) з однією шкалою розмірів; у Figma для нових вузлів Inter. Наявні макети використовують SF Pro.
- Іконки: `fi-sr-*` з UI-Kit (Flaticon, ліцензія є), нові малювати в тому ж стилі (суцільні, 24dp).

## Кольори
Значення Light / Dark. Для кольорів із прозорістю вказано `#RRGGBB @альфа` і ARGB для коду.

| Токен | Light | Dark | Old Figma |
|---|---|---|---|
| primary | #FFC424 | #F8CC37 | Containers-Primary |
| onPrimary | #020203 | #020203 | On Primary |
| primaryContainer (tonal) | #F5BA1A @20% (`0x33F5BA1A`) | #FBE68D @20% (`0x33FBE68D`) | Primary-Tonal |
| background | #F2F2F7 | #020203 | Background-Primary |
| surfaceVariant (поля, рядки) | #E5E5EA | #1C1C1E | Background-Secondary |
| surfaceElevated (діалоги, шторки) | #FFFFFF | #1C1C1E | з макетів |
| surfaceStrong (вторинні кнопки) | #D7D7DD | #323235 | Background-Quarterly |
| separator (opaque) | #C6C6C8 | #38383A | Separator-Opaque |
| separatorTranslucent | #3C3C43 @36% (`0x5C3C3C43`) | #545458 @65% (`0xA6545458`) | Separator-Non-Opaque |
| textPrimary | #020203 | #FFFFFF | Text-Primary |
| textSecondary | #3C3C43 @60% (`0x993C3C43`) | #EBEBF5 @60% (`0x99EBEBF5`) | Text-Secondary |
| textTertiary (неактивне) | #3C3C43 @30% (`0x4D3C3C43`) | #EBEBF5 @30% (`0x4DEBEBF5`) | Text-Tertiary |
| textAccent | #E5A700 | #F8CC37 | Text-Accent |
| textAction (текстові кнопки) | #020203 | #F8CC37 | textPrimary (Light), textAccent (Dark): жовтий на білому не проходить контраст |
| error | #FF3838 | #FF6D6D | Eror |
| success | #75DC64 | #85BD7C | Success |
| glass (плашки на фото/AR) | #BBBBBB @20% (`0x33BBBBBB`) | #BBBBBB @20% (`0x33BBBBBB`) | Containers-1 |
| onImage | #FFFFFF | #FFFFFF | On-Pictures |
| scrim | #020203 @50% (`0x80020203`) | #020203 @50% (`0x80020203`) | Container-6 (Dark) |
| imageScrim (під текстом на фото) | #020203 @70% (`0xB3020203`), вище градієнт до прозорого | те саме | новий (KAN-77) |
| onImageSecondary (другий рядок на фото) | #FFFFFF @80% (`0xCCFFFFFF`) | #FFFFFF @80% (`0xCCFFFFFF`) | новий (KAN-77) |

`imageScrim` і `onImageSecondary` (рішення ui-designer, KAN-77): назва й дата лежать на довільному фото картки галереї. `textSecondary` макета там не читається. Найгірший випадок (біле фото під 70% затемнення): `onImage` 8,3:1, `onImageSecondary` 6,0:1.

Додатково з макетів: selected-row tint = primary @10% (`0x1AF8CC37`); overlay нижньої панелі = background @75%.

### Мапінг на Compose `ColorScheme` / Flutter `ColorScheme`
| M3 роль | Токен | Примітка |
|---|---|---|
| primary / onPrimary | primary / onPrimary | |
| primaryContainer / onPrimaryContainer | primaryContainer / textPrimary | |
| secondary / onSecondary | surfaceStrong / textPrimary | вторинна кнопка («Back», «Cancel») |
| secondaryContainer / onSecondaryContainer | surfaceVariant / textPrimary | |
| tertiary / onTertiary | primary / onPrimary | не використовується |
| background / onBackground, surface / onSurface | background / textPrimary | |
| surfaceVariant / onSurfaceVariant | surfaceVariant / textSecondary | |
| surfaceContainerLowest, surfaceContainerLow | background | |
| surfaceContainer | surfaceVariant | |
| surfaceContainerHigh | surfaceElevated | діалоги, шторки |
| surfaceContainerHighest | surfaceStrong | |
| outline / outlineVariant | separatorTranslucent / separator | |
| error / onError | error / #FFFFFF (Light), #020203 (Dark) | |
| scrim | scrim | |
| inverseSurface / inverseOnSurface | textPrimary / background | |

Поза M3 (`ThemeExtension` у Flutter, `CompositionLocal` у Compose, клас `AppExtraColors`): `textAccent`, `textAction`, `textTertiary`, `success`, `glass`, `onImage`, `onImageSecondary`, `imageScrim`, `selectedTint`.

## Відступи (сітка 4)
`xxs`=2, `xs`=4, `sm`=8, `md`=12, `lg`=16, `xl`=24, `xxl`=32, `xxxl`=48 (dp). У макетах трапляється 10dp (21 раз у gap, ще в padding): відображати на 8, якщо це проміжок між повʼязаними елементами (іконка і підпис, чіпи, рядки в групі), і на 12, якщо це внутрішній відступ контейнера чи проміжок між блоками (картка, рядок списку, секції). Padding 16, 24, 32 лишаються як є. Горизонтальні поля екрана 16.

## Радіуси
`sm`=10 (поле пошуку, поля вводу), `md`=12 (рядки списку, чіпи), `lg`=28 (кнопки, картки, діалоги, шторки), `xl`=48 (таб-бар), `full`=999 (FAB, круглі кнопки). Радіуси не входять у сітку 4.
- Compose `Shapes`: `extraSmall`=4 (клавіші не використовуємо), `small`=10, `medium`=12, `large`=28, `extraLarge`=48.
- Flutter: `AppRadius` (`sm`,`md`,`lg`,`xl`,`full`), `ThemeData.cardTheme/dialogTheme/elevatedButtonTheme` використовують `lg`.

## Типографіка
Одна шкала для Android і iOS. Зростання за Dynamic Type/`fontScale` дозволене до 200%.

| M3 стиль (Compose `Typography` / Flutter `TextTheme`) | Роль макета | Розмір sp / lineHeight | Вага | Flutter `height` |
|---|---|---|---|---|
| displayMedium | Large Title («Sessions», «Scans») | 34 / 41 | 700 | 1.21 |
| headlineLarge | Title1 | 28 / 34 | 700 | 1.21 |
| headlineMedium | Title2 | 22 / 28 | 700 | 1.27 |
| headlineSmall | Title3 (заголовок діалогу) | 20 / 25 | 600 | 1.25 |
| titleLarge | Headline | 17 / 22 | 600 | 1.29 |
| titleMedium | Callout emphasized (кнопки) | 16 / 21 | 600 | 1.31 |
| titleSmall | Subheadline emphasized | 15 / 20 | 600 | 1.33 |
| bodyLarge | Body | 17 / 22 | 400 | 1.29 |
| bodyMedium | Subheadline | 15 / 20 | 400 | 1.33 |
| bodySmall | Footnote | 13 / 18 | 400 | 1.38 |
| labelLarge | Footnote emphasized | 13 / 18 | 600 | 1.38 |
| labelMedium | Caption1 | 12 / 16 | 500 | 1.33 |
| labelSmall | Caption2 emphasized | 11 / 14 | 600 | 1.27 |

Letter spacing 0. Шрифт: `FontFamily.Default` (Compose), без `fontFamily` у `TextStyle` (Flutter), щоб діяв системний.

## Ефекти
`elevationDialog`: тінь Y8, blur 24, #000000 @24%. `elevationFloating` (FAB, таб-бар над контентом): Y4, blur 12, #000000 @20%. Compose `tonalElevation` не використовувати: поверхні задаються токенами вище.

## Розміри компонентів
Мінімальна зона дотику 48×48dp. Button: висота 48 (макет 40 у тулбарі, довести до 48), радіус `lg`. FAB 56. Поле пошуку: видима висота 36, радіус `sm`, зона дотику 48 (прозорий padding). Таб-бар (pill) висота 56, радіус `xl`. Чекбокс у картці: візуально 24, зона 48. Діалог: ширина екран − 2×32, padding 16.

## Компоненти v1 (вузли Figma, лише для читання)
| Компонент | Стани / варіанти | Де у Figma |
|---|---|---|
| Button | Primary (жовта), Secondary («Back», «Cancel»), Text; Default/Pressed/Disabled | Filter sheets `367:27629`, `367:29606`; Button-dark `3759:30071`; Tool Bar `3759:30067` |
| Text field | Default, Focused, Filled з очищенням, Error | Search Field у Main List `116:11315`; діалог «Name of scan» `3883:20861`, з помилкою `3883:20862` |
| Dialog | Alert (Delete Session / Delete All Sessions), Input (Name of scan) | `444:22522`, `444:22623` (Main List), `3883:20861` (Scans) |
| Banner (connectivity) | Offline / Restored | у макетах немає; див. `screens/connectivity-banners.md` |
| Empty / Error / Loading | Empty («There are no sessions here!»), Loading-плитки каталогу | Main List `783:24135`, `783:24147`; Menu: loading `924:17309`, empty `1207:24690` |
| Gallery card | Дизайн/скан; список і сітка (3 колонки, 2 на великому шрифті); заглушка, pressed, відкриття, вибір. Опис: [`screens/gallery.md`](screens/gallery.md), розд. 4 | Main List `116:11315`, `116:15080`; Scans `3674:21301` |
| Top app bar | Large title, Back/Cancel/Done, іконки Guide і More | Main List `116:11315`; Menu `87:11259` |
| Tab + FAB | Designs/Scans, меню «Add new design / Add new scan» | bottom app bar `3670:18290` (`3666:18186`, `3744:23355`) |
| Chip (тег-фільтр) | «Room: Kitchen ×», горизонтальний скрол. Опис: [`screens/catalog.md`](screens/catalog.md), п. 3.1 | рядок чіпів вгорі екрана «Chairs» у Menu `489:13434` і Filter `489:13755` |
| Filter sheet | Filter, Room, Material, Colour («Sort by» з макета не реалізується). Опис: [`screens/catalog.md`](screens/catalog.md), розд. 5 | Filter `367:29606`, `378:30722`, `367:27653`, `367:27668`, `367:27687` |
| Room card, Category tile, Model card | вибір, «Coming soon», не завантажено / прогрес / помилка / завантажено, заглушка. Опис: [`screens/catalog.md`](screens/catalog.md), розд. 2–4 | Menu `87:11259`, `87:13823` |
| Іконки меблів | `fi-sr-*`, instance-и | UI-Kit `0:1`, Section `3801:20939` |

Секції макетів: Main List `489:13433`, Menu `489:13434`, Filter `489:13755`, New session `489:13756`, Saved session `489:13757`, Scans `3688:19883`.

## Екрани
Нові або доповнені екрани описані у `docs/design/screens/`. Наявність в макетах Design:
- Є: gallery (Designs/Scans, пошук, сітка/список, вибір, видалення, empty; повний опис і відсутні в макетах стани: [`screens/gallery.md`](screens/gallery.md)), каталог і фільтри (повний опис і відсутні в макетах стани: [`screens/catalog.md`](screens/catalog.md)), AR-редактор (New session), Saved session, скан і Scan report.
- Немає або частково: запуск і оновлення застосунку (`launch.md`), онбординг і згода, налаштування, гайд ([`screens/user-guide.md`](screens/user-guide.md)), банери зʼєднання, стани error/offline/loading, вирівнювання за кутами, план скану з Designs. Файли в `screens/`.
- Підготовка AR-сесії (перед AR, стартова позиція, сканування оточення, підказки трекінгу): [`screens/ar-session.md`](screens/ar-session.md). Поверхні поверх камери: `background` @75% («overlay»), тема системна.
