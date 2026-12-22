# Стани error, offline, loading: головний екран, каталог, деталі моделі, запуск

## Мета й вимоги OpenSpec
- `connectivity`: «Failed loads show offline or error state», «Previously loaded data stays available offline», «Failed loads are retried after the connection is restored», «User network actions give feedback while offline», «Interrupted downloads end in a retryable state».
- `gallery`: «Gallery content loading», «Empty tab state».
- `model-catalog`: «Catalog availability states», «Model is downloaded on first selection», «Model download failures are reported».
- `app-launch`: «Launch loading state», «Launch error state without cached catalog», «Launch offline state without cached catalog».
- `floor-plan`: «Floor plan loading and error states».

## Єдиний шаблон стану (компонент State)
Вертикально по центру області контенту: ілюстрація/іконка 96 (стиль наявних empty-ілюстрацій), заголовок (`titleLarge`), пояснення (`bodyMedium`, `textSecondary`, до 3 рядків), кнопка «Retry» (Button Primary 48dp; відсутня в empty). Поля 32. Фон `background`. Loading: спінер 32 `primary` або skeleton-плитки; без кнопок.

| Стан | Іконка | Заголовок (пропозиція) | Пояснення | Дія |
|---|---|---|---|---|
| Loading | спінер | без тексту | | немає |
| Empty | ілюстрація | за екраном | підказка створити перший елемент | немає |
| Error | попередження `error` | «Something went wrong» | «Please try again.» | «Retry» |
| Offline | wifi-off | «No internet connection» | «Internet connection is required to load this.» | «Retry» |

## Екрани
- **Головний екран (gallery)**: loading (плитки-плейсхолдери під заголовком), content, empty («There are no sessions here!» + «Press the + button and create your new session»; для Scans «There are no scans here!», як у макетах), empty пошуку («There are no sessions here! Please enter another search query»), error читання сховища зі «Retry» без заміни вже показаного вмісту: тоді toast/Snackbar з дією повтору. Offline не застосовується (локальні дані).
- **Каталог**: loading (плитки «Loading» зі спінерами, є в макеті), content, empty («There are no items here!» + «Remove selected filters to view all items in the category» для фільтрів; валідний порожній каталог: «No models yet»), offline зі «Retry» (і авто-повтор після відновлення), error зі «Retry», «coming soon» для недоступних кімнат (є в макеті). Збережений каталог показується офлайн як content.
- **Картка моделі**: стани не завантажена (іконка download), завантажується (прогрес), готова, помилка з повтором (іконка retry на картці), нестача місця. Офлайн вибір не завантаженої моделі: Snackbar «Internet connection is required to download this model».
- **Деталі моделі** (шторка Aurora 2D/3D у макеті): loading прев’ю, error прев’ю («Retry»), кнопка «Place in AR» неактивна, доки файл не готовий; офлайн без файлу: той самий Snackbar.
- **Запуск**: loading (брендований спінер, без кнопок), error («Retry» і «Continue»), offline («Retry» і «Continue», авто-повтор після відновлення). Повноекранні, прокрутка на великому шрифті. Повний опис: [`launch.md`](launch.md).
- **План скану**: loading; помилка відкриття: повернення на Scans і Snackbar «The scan could not be opened».

## Токени й компоненти
State, Button Primary, Snackbar (`surfaceElevated`, `textPrimary`, радіус `md`, дія `textAccent`), спінер (`primary`), Gallery card. Відступи `xl`/`lg`; радіус `lg`.

## Аналог у Figma
Empty Main List `783:24135` (Dark), `783:24147` (Light); no results `1239:20918`, `1447:14437` (за позицією); каталог: loading `924:17309`, «coming soon» `1070:72241`, empty `1207:24690`; Scans empty `3759:28806`. Error і offline в макетах відсутні.

## Відкриті питання
1. Затвердити тексти error/offline (пропозиції вище; у специфікаціях зафіксовані лише «Retry», «Continue»).
2. Чи потрібен окремий вигляд «Retry» на картці моделі (іконка) чи тап по всій картці (рекомендація: тап по картці + іконка).
3. Skeleton чи спінер для галереї (рекомендація: skeleton, як у макеті каталогу).
