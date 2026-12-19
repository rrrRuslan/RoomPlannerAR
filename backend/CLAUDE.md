# backend/ — правила для агентів

Модульний моноліт: Kotlin 2.x, Spring Boot 3, PostgreSQL 16 + Flyway, Redis, Testcontainers. Повні стандарти: [docs/PROJECT.md](../docs/PROJECT.md), розділ 9. Пише сюди лише `backend-dev`.

> Скелет створено в KAN-54. Backend — окремий Gradle-проєкт (власний wrapper 9.8.2 у `backend/`), команди виконуй із каталогу `backend/`. Деталі: [README.md](README.md).

## Структура
`src/main/kotlin/com/roomplannerar/backend/common/` — помилки (`common/error`: Problem Details з полем `code`), безпека, конфіг · `feature/<name>/{api,domain,data}/`. Міграції: `src/main/resources/db/migration/V<n>__<опис>.sql`.

## Правила
- Реалізуй згенеровані інтерфейси з `contracts/openapi.yaml` (openapi-generator `kotlin-spring`, `interfaceOnly=true`); контракт не змінюй.
- Контролер лише мапить DTO і викликає сервіс; бізнес-логіка в `domain/`.
- Міграції Flyway лише нові, не редагуються після merge.
- Помилки — Problem Details (RFC 9457) з контракту; валідація на вході й у домені.
- Секрети тільки через env; у репо лише `.env.example`. Логи JSON без персональних даних.
- Тести вимог OpenSpec: `` `<можливість> - <вимога>` ``. Інфраструктурні тікети (скелети, CI) без зміни OpenSpec (рішення техліда 2026-12-18): тести, що не перевіряють вимогу, називай `` `skeleton - <що> <сценарій>` `` (напр. `` `skeleton - health is UP without details` ``).
- Інтеграційні тести через Testcontainers (не H2); контрактні тести відповідей vs `openapi.yaml`.
- `RoomModel` валідується за `contracts/room-model.schema.json`.
- Покриття `domain/` ≥ 80%; кожен ендпоінт — інтеграційний тест на успіх і на кожну задокументовану помилку.

## Команди
Виконуй із `backend/` (з кореня репозиторію: `backend/gradlew -p backend <задача>`). Потрібен Docker (Testcontainers).

| Дія | Команда |
| --- | --- |
| Збірка | `./gradlew build` |
| Тести | `./gradlew test` |
| Лінт | `./gradlew ktlintCheck detekt` (автоформат: `./gradlew ktlintFormat`) |
| Покриття | `./gradlew test jacocoTestReport` (звіт у `build/reports/jacoco`) |
| Генерація API | автоматично, коли є `../contracts/openapi.yaml`; `-PskipApiGeneration` вимикає |
| Локальний запуск | `bootRun` з `.env` (див. README); `docker compose --env-file backend/.env -f infra/docker/compose.dev.yml up --build -d` (див. `docs/runbooks/backend-dev.md`) |

Префікс `:backend:` з PROJECT.md розділ 9 запрацює, лише якщо в корені репозиторію з'явиться спільний Gradle-проєкт (відкрите питання до техліда).
