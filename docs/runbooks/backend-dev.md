# Runbook: локальне оточення бекенду

Файл: `infra/docker/compose.dev.yml`. Сервіси: `postgres` (PostgreSQL 16, volume `postgres-data`, healthcheck `pg_isready`), `backend` (образ з `backend/Dockerfile`, healthcheck `/actuator/health` у самому образі) і `proxy` (Caddy, TLS на порту 8443, `infra/docker/Caddyfile`). Без `PROXY_LAN_ADDRESS` усі порти привʼязані лише до `127.0.0.1`. Redis і MinIO додаються окремими тікетами разом із першим кодом, що їх використовує.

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

## HTTPS і файли каталогу
Застосунки ходять через `proxy` (`https://…:8443`): URL файлів у каталозі завжди HTTPS і мають той самий хост, що й API. Порт 8080 лишається для `curl` з Mac. Сертифікати видає локальний CA Caddy; довіряють йому лише збірки, що не release.

Змінні (у `backend/.env` або в оточенні shell, яке має перевагу):

| Змінна | За замовчуванням | Призначення |
| --- | --- | --- |
| `ASSETS_DIR` | порожньо | абсолютний шлях на Mac до готових файлів (`<sha256>.<ext>`, вихід конвертера); монтується лише для читання. Порожньо = порожній каталог. Неіснуючий шлях = помилка запуску |
| `PROXY_LAN_ADDRESS` | порожньо | IP Mac у Wi-Fi: вмикає режим Wi-Fi |
| `PROXY_PORT` | `8443` | порт proxy на Mac |
| `PUBLIC_BASE_URL` | `https://<PROXY_LAN_ADDRESS або localhost>:<PROXY_PORT>` | лиши порожньою, інакше вона не зміниться разом із режимом |
| `CADDY_DATA_DIR` | `~/.roomplanner-dev/caddy` | CA і сертифікати, поза репозиторієм; права 700 |
| `PROXY_NET` | `172.31.84` | перші три октети мережі `proxy` - `backend`; змінити, якщо мережа зайнята |

`TRUSTED_PROXIES` за замовчуванням дорівнює адресі `proxy` (`<PROXY_NET>.2/32`); лиши порожньою.

Файли каталогу потрапляють у видачу, лише коли в образі є `backend/src/main/resources/catalog/*.json` (після нових JSON потрібен `--build`).

### Режим localhost (за замовчуванням)
Для iOS-симулятора, Android-емулятора й Android-телефона по USB.
```
docker compose --env-file backend/.env -f infra/docker/compose.dev.yml up --build -d
adb reverse tcp:8443 tcp:8443     # Android; повторити після перепідключення пристрою чи перезапуску емулятора
```
API: `https://localhost:8443`. Адреса `10.0.2.2` не підходить: для неї немає сертифіката.

### Режим Wi-Fi (iPhone)
**Увага:** API без автентифікації, і в цьому режимі його бачить кожен у мережі. Лише довірена домашня чи офісна мережа, не публічна; після роботи поверни режим localhost.
```
export PROXY_LAN_ADDRESS=$(ipconfig getifaddr en0)
docker compose --env-file backend/.env -f infra/docker/compose.dev.yml up -d
```
API: `https://<IP>:8443`. `localhost:8443` у цьому режимі не слухається, тож `adb reverse` не потрібен і не працює: Android теж ходить за IP. Телефон і Mac мають бути в одній мережі; firewall macOS може запитати дозвіл для Docker.

**IP змінився:** задай нове значення, повтори `up -d` і перезбери застосунки з новим URL. CA той самий, на пристроях нічого переставляти не треба.

**Назад у localhost:** `unset PROXY_LAN_ADDRESS` (або прибери рядок з `.env`) і повтори `up -d`.

### Експорт `root.crt`
Зʼявляється після першого запуску `proxy`:
```
cp ~/.roomplanner-dev/caddy/caddy/pki/authorities/local/root.crt ~/Desktop/roomplanner-dev-root.crt
curl --cacert ~/Desktop/roomplanner-dev-root.crt https://localhost:8443/actuator/health
```
Копіюй лише `root.crt`. `root.key` поруч — приватний ключ CA: хто його має, той може підробити будь-який сайт для пристрою, що довіряє цьому CA. Не копіюй, не надсилай і не коміть його.

### Збірка застосунків
З кореня репозиторію; у режимі Wi-Fi замість `localhost` — IP Mac.
```
# нативний Android
(cd android && ./gradlew installDebug -PapiBaseUrl=https://localhost:8443)
# Flutter
(cd flutter_app && flutter run \
  --dart-define=API_BASE_URL=https://localhost:8443 \
  --dart-define=DEV_CA_BASE64=$(base64 -i ~/Desktop/roomplanner-dev-root.crt | tr -d '\n'))
```
Flutter отримує CA з `DEV_CA_BASE64` (base64 файлу PEM). Підтримку `-PapiBaseUrl` і `DEV_CA_BASE64` додають окремі зміни в `android/` і `flutter_app/`.

### CA на Android (для нативної debug-збірки)
Встановлення:
1. `adb push ~/Desktop/roomplanner-dev-root.crt /sdcard/Download/`
2. На пристрої: Settings > Security > Encryption & credentials > Install a certificate > CA certificate > Install anyway, вибрати файл. Назви пунктів залежать від версії й виробника; пошук у Settings: `CA certificate`.

Видалення (коли не потрібен): Settings > Security > Encryption & credentials > User credentials (або Trusted credentials > вкладка User) > Caddy Local Authority > Remove. Потім видали файл із Download.

### Новий CA
Потрібен, лише якщо ключ міг потрапити до чужих рук: зупини оточення, видали `~/.roomplanner-dev/caddy`, запусти знову, заново експортуй `root.crt`, прибери старий CA з пристроїв і перезбери Flutter.

## Перевірка стану
```
docker compose -f infra/docker/compose.dev.yml ps      # postgres, backend і proxy: healthy
docker compose -f infra/docker/compose.dev.yml logs -f backend
```
Для `ps` і `logs` потрібен той самий `--env-file`, якщо `.env` не в каталозі compose-файлу.

## Зупинка
```
docker compose --env-file backend/.env -f infra/docker/compose.dev.yml down
```
Дані БД зберігаються у volume. CA лежить у `CADDY_DATA_DIR` і не зникає.

## Скидання БД
Видаляє всі локальні дані; Flyway накотить міграції наново під час наступного запуску:
```
docker compose --env-file backend/.env -f infra/docker/compose.dev.yml down -v
```

## Типові проблеми
- Порт 5432 або 8080 зайнятий: зупини локальний PostgreSQL або задай `SERVER_PORT` у `.env` (порт Postgres змінюється в compose).
- Змінився пароль у `.env`, а БД стара: пароль зберігається у volume; зроби скидання БД.
- Зміни коду не підхопились: додай `--build`.
- `curl: (60)` на 8443: не передано `--cacert` або `root.crt` з іншого `CADDY_DATA_DIR`.
- Помилка TLS `internal error`: звернення за адресою, для якої немає сертифіката (працюють лише `localhost` і `PROXY_LAN_ADDRESS`; без нього ще `127.0.0.1`).
- `bind source path does not exist`: перевір `ASSETS_DIR`.
- Каталог порожній або 503: `ASSETS_DIR` не задано, в образі немає JSON каталогу чи бракує файлів (`logs backend`, ERROR з `assetId`).
- `Pool overlaps` під час створення мережі: задай інший `PROXY_NET`.
- 429 під час масового завантаження: ліміти в `backend/README.md`. Docker Desktop може показувати proxy одну адресу для всіх пристроїв, тоді ліміт у них спільний.
