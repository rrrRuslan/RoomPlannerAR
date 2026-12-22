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
└── feature/<name>/{api,domain,data}/   # поки порожньо; фічі додають зміни OpenSpec
src/main/resources/      # application.yml, db/migration (Flyway, лише нові міграції)
src/test/kotlin/         # IntegrationTestBase (Testcontainers), *IT, contract/
config/detekt/detekt.yml
```

## Не входить у скелет
Spring Security, Redis, S3/MinIO і заголовки безпеки додаються окремими тікетами (ADR-003). Ліміт частоти зараз у памʼяті одного екземпляра (див. «Ліміт частоти»). Локально з PostgreSQL: `docker compose --env-file backend/.env -f infra/docker/compose.dev.yml up --build -d` (див. `docs/runbooks/backend-dev.md`). Контрактні тести чекають валідатора відповідей (заглушка в `contract/`).

## Конфігурація
Лише через змінні середовища (шаблон: `.env.example`; `DB_*` обовʼязкові, без них застосунок не стартує): `DB_URL`, `DB_USER`, `DB_PASSWORD`, `SERVER_PORT`, `SPRING_PROFILES_ACTIVE`. Секрети в репозиторій не комітяться. Логи структуровані JSON (формат ECS); тіла запитів, токени й персональні дані не логуються.

Health: `GET /actuator/health` (також `/actuator/health/liveness`, `/readiness`); інші actuator-ендпоінти вимкнено.

## Ліміт частоти
Для `/api/v1/` ліміт за адресою клієнта: понад `RATE_LIMIT_MAX_REQUESTS` (120) запитів за `RATE_LIMIT_WINDOW` (`PT1M`, фіксоване вікно) відповідь 429 `rate_limited` з `Retry-After`. Лічильників не більше `RATE_LIMIT_MAX_TRACKED_CLIENTS` (10000), найдавніші витісняються. Перевищення логується раз на вікно для ключа, без адрес. Ліміт діє на весь `/api/v1/`, зокрема на майбутній `getAsset`; значення за замовчуванням треба уточнити для зрізу 2.

`X-Forwarded-For` береться лише від зʼєднання з довіреного проксі зі списку `TRUSTED_PROXIES` (CIDR через кому). За замовчуванням список порожній: заголовок ігнорується, на старті в лог іде попередження. За балансувальником список **обовʼязково** задати, інакше всі клієнти матимуть адресу балансувальника й спільний ліміт. Розбираються до 10 останніх елементів ланцюжка; адреси розбираються як літерали (без DNS).

Відомі обмеження: лічильники в памʼяті одного екземпляра (за N екземплярами ліміт кратний N; розподілений лімітер на Redis, ADR-003, окремий тікет). IPv6 рахується за /64: власник /48 має 65 536 ключів, а витіснення LRU скидає лічильник, тож великий пул адрес частково обходить ліміт; це теж закриє Redis-лімітер (можливо, з грубішим рівнем за /48).

## Генерація інтерфейсів з контракту
Плагін `org.openapi.generator`, генератор `kotlin-spring`, `interfaceOnly=true`, вихід у `build/generated/openapi` (пакети `com.roomplannerar.backend.generated.{api,model}`).

- Поки немає `../contracts/openapi.yaml`, генерацію пропущено автоматично (повідомлення під час конфігурації).
- Коли файл з'явиться (KAN-50), задача `generateApi` вмикається сама і підключається до `compileKotlin`; окремих кроків не потрібно.
- `-PskipApiGeneration` вимикає генерацію; `-PcontractFile=<шлях>` бере інший файл контракту.
- Контролери в `feature/<name>/api` реалізують згенеровані інтерфейси й лише мапляться на `domain/`.

## Тести й покриття
Назва тесту: `` `<можливість> - <вимога>` ``; для тестів скелета без вимоги OpenSpec — `` `skeleton - <що> <сценарій>` ``. Інтеграційні тести (`*IT`) наслідують `IntegrationTestBase`. Контрактні тести (`contract/`) — заготовка з TODO на KAN-50. Покриття `feature/*/domain` ≥ 80% рядків перевіряє `jacocoTestCoverageVerification` у `check`.
