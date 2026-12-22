# backend

Модульний моноліт: Kotlin 2.0, Spring Boot 3.5, PostgreSQL 16 + Flyway, Testcontainers. Стандарти: [docs/PROJECT.md](../docs/PROJECT.md), розділ 9; правила для агентів: [CLAUDE.md](CLAUDE.md).

## Вимоги
JDK 21, Docker (для тестів і Testcontainers). Gradle ставити не треба: `./gradlew` (wrapper 9.8.2 з перевіркою контрольної суми).

## Команди (з каталогу `backend/`)
```
./gradlew build                  # компіляція, detekt, тести, ktlint, перевірка покриття
./gradlew test                   # тести (PostgreSQL у Testcontainers)
./gradlew ktlintCheck detekt     # лінт
./gradlew ktlintFormat           # автоформат
./gradlew test jacocoTestReport  # покриття: build/reports/jacoco/test/html
./gradlew bootRun                # потрібна БД і змінні DB_URL, DB_USER, DB_PASSWORD (без значень за замовчуванням, див. .env.example)
```
Збірка Docker-образу (з кореня репозиторію, потрібен BuildKit: файл `Dockerfile.dockerignore` читає лише він): `docker build -f backend/Dockerfile -t roomplanner-backend .`

## Структура
```
src/main/kotlin/com/roomplannerar/backend/
├── BackendApplication.kt
├── common/error/        # ApiException, ProblemDetailsHandler (RFC 9457 + code з контракту v1; винятки логуються без повідомлень)
├── common/http/         # If-None-Match (RFC 9110) і фільтр, що прибирає невалідне значення
├── common/ratelimit/    # ліміт частоти за IP (429 + Retry-After), визначення адреси клієнта
└── feature/launch/{api,domain,data}/   # app-launch: client-config, catalog/*, guide (getAsset додає наступний зріз)
src/main/resources/      # application.yml, db/migration (Flyway, лише нові міграції)
src/test/kotlin/         # IntegrationTestBase (Testcontainers), *IT, contract/
config/detekt/detekt.yml
```

## Не входить у скелет
Spring Security, Redis, S3/MinIO і заголовки безпеки додаються окремими тікетами (ADR-003). Ліміт частоти зараз у памʼяті одного екземпляра (див. «Ліміт частоти»). Локально з PostgreSQL: `docker compose --env-file backend/.env -f infra/docker/compose.dev.yml up --build -d` (див. `docs/runbooks/backend-dev.md`). Контрактні тести чекають валідатора відповідей (заглушка в `contract/`).

## Конфігурація
Лише через змінні середовища (шаблон: `.env.example`; `DB_*` обовʼязкові, без них застосунок не стартує): `DB_URL`, `DB_USER`, `DB_PASSWORD`, `SERVER_PORT`, `SPRING_PROFILES_ACTIVE`; стартові дані й ліміт частоти — див. нижче. Секрети в репозиторій не комітяться. Логи структуровані JSON (формат ECS); тіла запитів, токени й персональні дані не логуються.

Health: `GET /actuator/health` (також `/actuator/health/liveness`, `/readiness`); інші actuator-ендпоінти вимкнено.

## Стартові дані (`app-launch`)
Публічні операції без автентифікації: `GET /api/v1/client-config`, `/api/v1/catalog/menu`, `/catalog/tags`, `/catalog/models`, `/guide` (`getAsset` додає наступний зріз). Кожен документ має власний `ETag` за вмістом (SHA-256 канонічного JSON), `Cache-Control: public, no-cache` і відповідає 304 на `If-None-Match` (список, слабкі теги й `*` за RFC 9110; невалідне або довше за 256 символів значення ігнорується). Каталог і гайд мають `Content-Language: en`; `Accept-Language` ігнорується. `HEAD` працює як `GET` без тіла.

**Публікація.** Документ потрапляє до видачі лише після перевірки «Правил імпорту» з `contracts/openapi.yaml` і ліміту 4 MiB. Невалідний документ не публікується (лишається попередня валідна версія, а якщо її немає, операція відповідає 503 з `Retry-After`), решта документів не залежить від нього. Порожній каталог (`models: []`) валідний. Джерело перечитується кожні `LAUNCH_REFRESH_INTERVAL`. У журнал потрапляють лише шляхи й назви порушених правил, без значень.

**Джерело вмісту.** Інтерфейс `LaunchContentSource` (`domain/`); зараз його реалізує `ConfiguredLaunchContentSource`: конфігурація клієнтів береться зі змінних середовища нижче, каталог і гайд за замовчуванням порожні й валідні. Повний імпорт каталогу з файлів репозиторію (KAN-52, KAN-71) замінить лише цю реалізацію. Для dev і демонстрації `LAUNCH_SEED_ENABLED=true` вмикає невеликий набір з `src/main/resources/launch/dev-seed/` (6 моделей, 3 кімнати, 7 тегів, 4 теми гайду; взято з прикладів контракту). Файли моделей у цьому наборі вигадані (контрольні суми не збігаються з реальними файлами), а `getAsset` ще немає: це лише дані для перевірки каталогу, не для релізу.

**Версії й посилання для кожного клієнта** (ADR-009) задаються змінними середовища; порожнє значення означає «не задано». Нове значення діє після перезапуску бекенду, нова збірка застосунку не потрібна. Невалідне значення (не версія, `storeUrl` поза дозволеними формами) робить невалідною всю конфігурацію (503), тому перевіряйте значення перед викаткою.

| Клієнт | Мінімальна версія | Рекомендована версія | Посилання на магазин |
| --- | --- | --- | --- |
| `androidNative` (`com.roomplannerar.native`) | `LAUNCH_ANDROID_NATIVE_MIN_VERSION` | `LAUNCH_ANDROID_NATIVE_RECOMMENDED_VERSION` | `LAUNCH_ANDROID_NATIVE_STORE_URL` |
| `flutterIos` (`com.roomplannerar.flutter`, iOS) | `LAUNCH_FLUTTER_IOS_MIN_VERSION` | `LAUNCH_FLUTTER_IOS_RECOMMENDED_VERSION` | `LAUNCH_FLUTTER_IOS_STORE_URL` |
| `flutterAndroid` (`com.roomplannerar.flutter`, Android) | `LAUNCH_FLUTTER_ANDROID_MIN_VERSION` | `LAUNCH_FLUTTER_ANDROID_RECOMMENDED_VERSION` | не задається (сторінки в магазині немає) |

Версія: `MAJOR.MINOR.PATCH` (компоненти можуть бути відсутні, суфікс після `-` чи `+` ігнорується), до 32 символів. `storeUrl`: до 2048 символів, починається з `https://play.google.com/store/apps/details?`, `market://details?`, `https://apps.apple.com/` або `itms-apps://apps.apple.com/`. Без жодної змінної запис клієнта відсутній і клієнт пропускає перевірку версії. Мінімальна вища за рекомендовану дозволена.

| Змінна | За замовчуванням | Призначення |
| --- | --- | --- |
| `PUBLIC_BASE_URL` | порожньо | публічний HTTPS-хост API (без шляху); URL файлів у документах мають вказувати на `<хост>/api/v1/assets/<uuid>`; обовʼязкова з `LAUNCH_SEED_ENABLED` |
| `LAUNCH_SEED_ENABLED` | `false` | dev-набір каталогу й гайду замість порожніх документів |
| `LAUNCH_REFRESH_INTERVAL` | `PT1M` | як часто перечитувати джерело (ISO-8601) |
| `LAUNCH_UNAVAILABLE_RETRY_AFTER` | `PT1M` | `Retry-After` у 503, коли документ не опубліковано |

## Ліміт частоти
Для `/api/v1/` ліміт за адресою клієнта: понад `RATE_LIMIT_MAX_REQUESTS` (120) запитів за `RATE_LIMIT_WINDOW` (`PT1M`, фіксоване вікно) відповідь 429 `rate_limited` з `Retry-After`. Лічильників не більше `RATE_LIMIT_MAX_TRACKED_CLIENTS` (10000), найдавніші витісняються. Перевищення логується раз на вікно для ключа, без адрес. Ліміт діє на весь `/api/v1/`, зокрема на майбутній `getAsset`; значення за замовчуванням треба уточнити для зрізу 2.

`X-Forwarded-For` береться лише від зʼєднання з довіреного проксі зі списку `TRUSTED_PROXIES` (CIDR через кому). За замовчуванням список порожній: заголовок ігнорується, на старті в лог іде попередження. За балансувальником список **обовʼязково** задати, інакше всі клієнти матимуть адресу балансувальника й спільний ліміт. Розбираються до 10 останніх елементів ланцюжка; адреси розбираються як літерали (без DNS).

Відомі обмеження: лічильники в памʼяті одного екземпляра (за N екземплярами ліміт кратний N; розподілений лімітер на Redis, ADR-003, окремий тікет). IPv6 рахується за /64: власник /48 має 65 536 ключів, а витіснення LRU скидає лічильник, тож великий пул адрес частково обходить ліміт; це теж закриє Redis-лімітер (можливо, з грубішим рівнем за /48).

## Помилки
Problem Details (RFC 9457, `application/problem+json`, `X-Content-Type-Options: nosniff`), `type` — `urn:roomplannerar:problem:<code>`. Коди з контракту: `rate_limited` (429), `internal_error` (500), `service_unavailable` (503), `method_not_allowed` (405), `not_acceptable` (406), `not_found` (404). Інші 4xx (400, 415) отримують `bad_request`: контракт їх для цих операцій не описує.

## Генерація інтерфейсів з контракту
Плагін `org.openapi.generator`, генератор `kotlin-spring`, `interfaceOnly=true`, вихід у `build/generated/openapi` (пакети `com.roomplannerar.backend.generated.{api,model}`).

- Поки немає `../contracts/openapi.yaml`, генерацію пропущено автоматично (повідомлення під час конфігурації).
- Коли файл існує, задача `generateApi` вмикається сама і підключається до `compileKotlin`; окремих кроків не потрібно.
- `-PskipApiGeneration` вимикає генерацію; `-PcontractFile=<шлях>` бере інший файл контракту.
- Контролери в `feature/<name>/api` реалізують згенеровані інтерфейси й лише мапляться на `domain/`.

## Тести й покриття
Назва тесту: `` `<можливість> - <вимога>` ``; для тестів скелета без вимоги OpenSpec — `` `skeleton - <що> <сценарій>` ``. Інтеграційні тести (`*IT`) наслідують `IntegrationTestBase`. Контрактні тести (`contract/`): `OpenApiContract` перевіряє статус, обовʼязкові заголовки, `Content-Type` і схему тіла (JSON Schema 2020-12) кожної відповіді за `contracts/openapi.yaml`. 405 і 406 контракт не описує для операцій, тому їхнє тіло звіряється зі схемою `Problem`. Покриття `feature/*/domain` ≥ 80% рядків перевіряє `jacocoTestCoverageVerification` у `check`.
