# Runbook: локальне оточення бекенду

Файл: `infra/docker/compose.dev.yml`. Сервіси: `postgres` (PostgreSQL 16, volume `postgres-data`, healthcheck `pg_isready`) і `backend` (образ з `backend/Dockerfile`, healthcheck `/actuator/health` у самому образі). Порти привʼязані лише до `127.0.0.1`. Redis і MinIO додаються окремими тікетами разом із першим кодом, що їх використовує.

## Запуск
З кореня репозиторію (потрібні Docker з BuildKit і Compose v2):
```
cp backend/.env.example backend/.env     # один раз; .env у .gitignore, не комітити
# у backend/.env задай DB_PASSWORD (будь-яке локальне значення)
docker compose --env-file backend/.env -f infra/docker/compose.dev.yml up --build -d
curl -s http://127.0.0.1:8080/actuator/health     # {"status":"UP"}
```
`DB_URL` у compose перевизначено на `jdbc:postgresql://postgres:5432/roomplanner` (хост — імʼя сервісу). `DB_URL` з `.env` потрібен лише для `./gradlew bootRun` на хості (`localhost:5432`).
Без `DB_USER` і `DB_PASSWORD` compose завершується з помилкою (значень за замовчуванням немає).

## Перевірка стану
```
docker compose -f infra/docker/compose.dev.yml ps      # postgres і backend: healthy
docker compose -f infra/docker/compose.dev.yml logs -f backend
```
Для `ps` і `logs` потрібен той самий `--env-file`, якщо `.env` не в каталозі compose-файлу.

## Зупинка
```
docker compose --env-file backend/.env -f infra/docker/compose.dev.yml down
```
Дані БД зберігаються у volume.

## Скидання БД
Видаляє всі локальні дані; Flyway накотить міграції наново під час наступного запуску:
```
docker compose --env-file backend/.env -f infra/docker/compose.dev.yml down -v
```

## Типові проблеми
- Порт 5432 або 8080 зайнятий: зупини локальний PostgreSQL або задай `SERVER_PORT` у `.env` (порт Postgres змінюється в compose).
- Змінився пароль у `.env`, а БД стара: пароль зберігається у volume; зроби скидання БД.
- Зміни коду не підхопились: додай `--build`.
