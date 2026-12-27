# Runbook: каталог моделей

Формат і правила — [contracts/catalog/README.md](../../contracts/catalog/README.md), причини — [ADR-012](../adr/ADR-012-catalog-import-and-model-files.md). Встановлення конвертера — [infra/catalog/converter/README.md](../../infra/catalog/converter/README.md).

Три каталоги поза репозиторієм:

- `$ORIGINALS` — оригінали (`Models/…`, `Images/…`), конвертер їх лише читає;
- `$FILES` — готові файли `<sha256>.<ext>`, усі версії разом. Не видаляйте з нього нічого й тримайте копію в приватному архіві: повторна конвертація на іншій ОС чи з іншими версіями може дати інші байти;
- каталог готових файлів на сервері (`ASSETS_DIR` бекенду).

Моделі й зображення не комітяться: репозиторій публічний. Команди нижче — з кореня репозиторію:

```
alias catalog='infra/catalog/converter/.venv/bin/python infra/catalog/converter/cli.py'
```

## Додати модель

1. Покладіть оригінал (`.usdz`, за потреби превʼю PNG чи JPEG) у `$ORIGINALS`. Імена файлів і папок — лише ASCII.
2. Додайте запис у `infra/catalog/source/models.json`: новий `id` (`uuidgen | tr A-Z a-z`), унікальний `key`, `version: 1`.
3. `catalog convert --originals "$ORIGINALS" --out "$FILES"`
4. `catalog render`
5. `catalog verify --files "$FILES"`
6. Закомітьте `source/`, `files.lock.json` і `backend/src/main/resources/catalog/`, відкрийте PR.
7. Перед merge чи деплоєм скопіюйте файли на сервер (нижче).

## Змінити файл моделі

Новий оригінал, `rotateY` чи `surface`:

1. Змініть оригінал чи опис і **збільште `version`**.
2. Кроки 3–7 з попереднього розділу.
3. Перевірка правил: `git fetch origin && catalog check --base origin/main`.

Назва, теги й превʼю нової версії не потребують: `convert` (лише для нового превʼю чи іконки), `render`, PR.

Прибрати модель: `published: false`, `render`, PR. Запис з опису не видаляйте.

## Скопіювати файли на сервер (техлід)

Спершу файли, потім деплой каталогу: доки каталог на них не посилається, бекенд їх не віддає.

1. Копіювати без перезапису наявних:
   ```
   rsync -av --ignore-existing --exclude '.*' "$FILES"/ <user>@<host>:<ASSETS_DIR>/
   ```
2. Перевірити копію на сервері. Потрібні лише Python 3.11+ і репозиторій на коміті, який деплоїться:
   ```
   python3 infra/catalog/converter/cli.py verify --files <ASSETS_DIR>
   ```
   `verify: ok` — можна деплоїти. `E_ASSET_INVALID <файл>` — файлу немає або він пошкоджений: видаліть на сервері саме цей пошкоджений файл і повторіть крок 1.
3. Після деплою: у логах бекенду немає ERROR з `assetId`, а файл завантажується за URL з `GET /api/v1/catalog/models`.

Читання каталогу бекендом (KAN-27, задачі 2.1–2.2) і `ASSETS_DIR` у `compose.dev.yml` (9.3) ще не зроблені; до них крок 3 не виконується.

## Rollback

| Ситуація | Дія |
| --- | --- |
| Погана модель | `published: false`, `catalog render`, PR |
| Повернути попередній файл моделі | повернути старий оригінал (`rotateY`, `surface`), поставити **новий, більший** `version`, `convert`, `render`, PR, скопіювати файли |
| Помилка в назві чи тегах | revert PR |
| Поганий реліз бекенду | задеплоїти попередній образ: каталог повертається разом з ним, його файли досі на сервері |

Файли на сервері під час rollback не видаляйте.

## Типові помилки

| Повідомлення | Що робити |
| --- | --- |
| `E_LOCK_STALE` | запустити `convert`, потім `render` |
| `E_GENERATED_STALE` | запустити `render` і закомітити результат |
| `E_VERSION` | збільшити `version` моделі |
| `error: … --out усередині робочої копії git` | вибрати `$FILES` поза репозиторієм |
| `verify` не знаходить файли на новому компʼютері | `convert` пропускає незмінені моделі: візьміть файли з архіву, а не `--force` |

Диск сервера втрачено: повторіть копіювання з `$FILES` або архіву.
