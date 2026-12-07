# reference/

`reference/ios-app` — старий iOS-додаток (Swift, ARKit, RoomPlan) як read-only git submodule. Він лише референс поведінки: агенти читають код, але не змінюють його і не переносять архітектуру ([docs/PROJECT.md](../docs/PROJECT.md), розділ 2.1).

Референсна версія — існуючий тег `AppStore-2.0(9)` (коміт `112e159`) у приватному репозиторії iOS-додатку на Bitbucket; submodule вказує на цей коміт і далі не оновлюється.

## Як отримати код

Потрібен SSH-доступ на читання до репозиторію iOS-додатку:

```bash
git submodule update --init reference/ios-app
```

Без доступу каталог лишається порожнім; решта монорепозиторію працює без нього.

## Обмеження

- **Лише читання.** Hook `.claude/hooks/guard-paths.sh` блокує запис у `reference/ios-app/` для всіх агентів і основної сесії. Оновлювати версію референсу може лише техлід окремим рішенням.
- **CI не завантажує submodule.** `actions/checkout` у workflow не має `submodules:`; не вмикайте його, бо репозиторій референсу приватний.
- **Секрети не переносяться.** Читання `GoogleService-Info.plist` заборонено в `.claude/settings.json`; конфігурацію Firebase, ключі й облікові дані старого додатку не копіюють у новий код ([ADR-007](../docs/adr/ADR-007-independent-product.md)).
