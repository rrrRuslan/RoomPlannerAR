# RoomPlannerAR: нативний Android

Compose + Material 3, Hilt, Room, Retrofit (клієнт з OpenAPI), Coroutines/Flow. Стандарти: [docs/PROJECT.md](../docs/PROJECT.md), розділ 10.

- `applicationId` `com.roomplannerar.native` (ADR-009); Kotlin-namespace `com.roomplannerar.nativeapp`, бо `native` — зарезервоване слово Java.
- `minSdk 29`, `compileSdk 37`, лише портрет, інтерфейс лише англійською.
- Потрібні JDK 21 і Android SDK (platform 37.0).

## Структура
| Каталог | Призначення |
| --- | --- |
| `app` | Application, `MainActivity`, навігація; стадії запуску (`AppStages`): splash, згода, онбординг, головний екран |
| `core/network` | Retrofit/OkHttp, генерація клієнта з `contracts/openapi.yaml`; транспорт стартових даних (`launch/`, OkHttp вручну: сире тіло, ETag/304, ліміт 4 MiB) |
| `core/data` | репозиторії й доменні моделі; стартові дані (`launch/`): завантажувач, кеш, рішення про версію, реєстр зайнятості, куди веде запуск (`PostLaunchRouter`, `StartFlow`); згода на збір даних (`consent/`); позначка завершення онбордингу (`onboarding/`) |
| `core/database` | Room |
| `core/designsystem` | тема Material 3 (заглушка до KAN-57) |
| `core/ui` | спільні стани завантаження й помилки; формати чисел і дат за налаштуваннями пристрою (`format/`), безпечні рядки з параметрами й множиною (`text/`); каркас одноразового екрана з логотипом і захист від подвійного дотику між кроками (`onetime/`); стан програми читання з екрана (`accessibility/`) |
| `core/testing` | `MainDispatcherRule`, фейкові репозиторії |
| `core/ar` | публічний AR API (заглушка: сесія, трекінг, доступність ARCore), тимчасова `RoomModel` (схема — KAN-51) |
| `feature/launch` | запуск застосунку: splash, завантаження, помилка, офлайн, примусове й мʼяке оновлення, оверлей примусового оновлення в сеансі (поки він блокує, життєвий цикл вмісту під ним не вище `CREATED`); куди далі — через `PostLaunchRouter` |
| `feature/consent` | запит згоди (`ConsentRoute`) і «Privacy» з меню гайду (`PrivacyRoute`) |
| `feature/onboarding` | інтро, вступне відео, екран порад; вхід `OnboardingRoute` (відео передає `:app`) |
| `feature/ar-session-setup` | AR-екран нового дизайну: підготовка сцени й редактор (панель, повідомлення, підказки) |
| `feature/catalog` | каталог моделей: кімнати й категорії, сітка категорії, фільтр за тегами, режим заміни; вхід `CatalogRoute` |
| `feature/guide` | гайд користувача: меню тем за розділами та відеоплеєр, вступне відео онбордингу; входи `GuideRoute` (екран «Privacy» передає `:app`), `IntroVideoRoute` |
| `feature/gallery` | приклад екрана: Route + Screen + UiState + ViewModel |
| `build-logic` | convention plugins |

## Команди (з каталогу `android/`)
```
./gradlew :app:assembleDebug
./gradlew testDebugUnitTest
./gradlew verifyRoborazziDebug      # recordRoborazziDebug оновлює знімки
./gradlew ktlintCheck detekt lintDebug
./gradlew jacocoTestReport          # звіти в <module>/build/reports/coverage
./gradlew :app:assembleRelease      # з R8; без підпису (ключі лише в CI)
```

## Локалізація
- Числа, дати й час — лише через `rememberDeviceFormats()` (регіон пристрою, 12/24 год, часовий пояс).
- Рядки з параметрами й множиною — через `safeStringResource` / `safePluralStringResource`; числа передаються вже відформатованим текстом (`%s`). Параметри перекладів перевіряє `TranslationResourcesTest`.

## Демо-дані галереї
Debug-збірка показує демо-дизайни й скани з памʼяті (`core/data/src/debug`), частину з превʼю у `cacheDir/demo-previews`; release читає справжнє сховище. `assembleRelease` перевіряє за R8 mapping, що демо-даних у ньому немає (`verifyReleaseHasNoDemoData`).

## Редактор і каталог
Редактор (`feature:ar-session-setup`, пакет `editor`) відкриває `CatalogRoute` поверх себе, а не окремим екраном навігації: `ArSessionView` має лишатися в композиції, інакше ARCore почне нову сесію і моделі зникнуть. Іконки «Catalog debug» більше немає.

## Клієнт API
`core:network` генерує клієнт (openapi-generator `kotlin`, `jvm-retrofit2`, `kotlinx_serialization`) у `core/network/build/generated/`, коли існує `contracts/openapi.yaml`; інакше генерацію пропущено. Інший файл: `-PcontractSpec=<шлях>`. Згенерований код не редагується.

## Firebase
Analytics і Crashlytics (ADR-009) додаються зміною `analytics`; потрібен `google-services.json` (секрет, не в репозиторії).

## Згода і запуск
- Згода має три стани (ADR-013): дозволено, заборонено, без відповіді; файл `noBackupFilesDir/consent/decision`, не в резервних копіях і не переноситься між пристроями. Немає читабельного рішення — запит показується знову, збір вимкнений. Стан запису і невдале, ще не показане збереження тримає `ConsentRepository.status`. Відкликання дозволу ставить позначку очищення, яка стоїть, доки `DataCollection` не підтвердить, що ненадісланого не лишилось.
- `DataCollection` (`core:data/consent`) — місце для SDK аналітики і звітів про збої (старт, зупинка, очищення). Поки це `NoDataCollection`: нічого не збирається.
- Позначка завершення онбордингу: `noBackupFilesDir/onboarding/completed`. Крок онбордингу тримає `StartFlow` у памʼяті: після смерті процесу чи нової activity без збереженого стану — знову інтро.
- Щоб пройти запуск заново на емуляторі: `adb shell pm clear <applicationId>`. Обходу згоди в жодній збірці немає.

## Мережа і резервні копії
- Локальний HTTPS (Caddy): `./gradlew installDebug -PapiBaseUrl=https://localhost:8443` після `adb reverse tcp:8443 tcp:8443`; без властивості debug ходить на `http://10.0.2.2:8080/`. Debug-збірка довіряє CA, встановленим користувачем (`<debug-overrides>`), release — ні. Запуск оточення, експорт і встановлення CA — [docs/runbooks/backend-dev.md](../docs/runbooks/backend-dev.md).
- Cleartext HTTP (`10.0.2.2`, `localhost`) дозволено лише в debug (`app/src/debug`, network security config); release лише HTTPS (ADR-010), `API_BASE_URL` для release у `core/network/build.gradle.kts` перевіряється на `https://`.
- Рішення техліда (design-persistence): хмарний Auto Backup вимкнено (`allowBackup="false"`, `dataExtractionRules`: cloud-backup нічого); перенесення між пристроями (Android 12+) дозволено (`device-transfer`).
- Каталог (`core:data/catalog`): перевірені файли моделей у `noBackupFilesDir/catalog-models` (`<id>-v<версія>.glb`), картинки в `noBackupFilesDir/catalog-images`; без ліміту, не в резервних копіях, система їх не чистить як кеш. Файл за URL з каталогу завантажує `AssetFetcher` (не згенерований клієнт: контракт забороняє будувати шлях `getAsset`). Чи відкривається файл як 3D-модель, перевіряє `ModelFileChecker` з `core:ar`; `:app` віддає його в `core:data` як `ModelFileInspector` (`ModelInspectionModule`). Пошкоджений файл і файл, який телефон не зміг перевірити (`NOT_CHECKED`), не зберігаються, але другий не вважається пошкодженим (`error_code=unknown`).
- Екран категорії отримує `ModelDownloads.openList`, викликає `ModelList.close()` в обробнику «Back» (а не лише в `onCleared`: екран зникає раніше, ніж очищується ViewModel) і бере готову модель через `insertWhenReady` на головному потоці.
- Картинки: не більше 6 запитів одночасно (ліміти бекенда на `/api/v1/assets/`), після 429/503 одна повторна спроба за `Retry-After`; після свіжих стартових даних копії, на які каталог не посилається, видаляються. Вибрана кімната: `noBackupFilesDir/catalog/selected-room`.
- Файли картинок за URL (превʼю й постери каталогу, іконки гайду) тримає один `PictureStore` (`core:data/images`), по екземпляру на каталог. Іконки гайду: `noBackupFilesDir/guide-icons`, лише `image/*`, до 512 КБ на файл і 4 МБ разом, понад ліміт витісняється найдавніше запитана.
- Зміст гайду (`core:data/guide`) читається зі стартових даних; власних запитів і власного автоповтору немає, «Retry» перезапускає операцію `app-launch`.
- Відео гайду (`feature:guide`): `PlayerViewModel` тримає таймери й стани, саме відео за інтерфейсом `VideoPlayer` (`Media3VideoPlayer`, ExoPlayer). Потрібні лише `media3-exoplayer`, `media3-ui`, `media3-datasource-okhttp`; читається тільки MP4 тим самим клієнтом без редиректів, що й інші файли за URL (`assetClient`), на диск не зберігається. Відповідь сервера з помилкою не повторюється (`getAsset`), обрив мережі повторює бібліотека. Гайд сам відступає від системних панелей: повноекранне відео їх накриває.
- Схема Room v1 (`designs`) тимчасова, її замінює `design-persistence`.
