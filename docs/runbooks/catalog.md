# Runbook: каталог моделей і гайд

Формат і правила — [contracts/catalog/README.md](../../contracts/catalog/README.md), причини — [ADR-012](../adr/ADR-012-catalog-import-and-model-files.md). Встановлення конвертера — [infra/catalog/converter/README.md](../../infra/catalog/converter/README.md).

Три каталоги поза репозиторієм:

- `$ORIGINALS` — оригінали (`Models/…`, `Images/…`, `VideosForUserGuide/…`), конвертер їх лише читає;
- `$FILES` — готові файли `<sha256>.<ext>`, усі версії разом. Не видаляйте з нього нічого й тримайте копію в приватному архіві: повторна конвертація на іншій ОС чи з іншими версіями може дати інші байти;
- каталог готових файлів на сервері (`ASSETS_DIR` бекенду).

Моделі, зображення й відео не комітяться: репозиторій публічний. Команди нижче — з кореня репозиторію:

```
alias catalog='infra/catalog/converter/.venv/bin/python infra/catalog/converter/cli.py'
```

## Додати модель

1. Покладіть оригінал (`.usdz`, за потреби превʼю PNG чи JPEG) у `$ORIGINALS`. Імена файлів і папок — лише ASCII.
2. Додайте запис у `infra/catalog/source/models.json`: новий `id` (`uuidgen | tr A-Z a-z`), унікальний `key`, `version: 1`.
3. `catalog convert --originals "$ORIGINALS" --out "$FILES"`
4. `catalog render`
5. `catalog verify --files "$FILES"`
6. Перевірте на Mac усі готові `.usdz`, разом з новими (`usdchecker` входить у macOS):
   ```
   for f in "$FILES"/*.usdz; do out=$(usdchecker --arkit "$f" 2>&1) || printf 'НЕ ПРОЙШОВ %s\n%s\n' "$f" "$out"; done
   ```
   Немає рядків `НЕ ПРОЙШОВ` — усе гаразд. Попередження про стале `occlusion = 1` (видно під час запуску на одному файлі) очікуване: у RealityKit вигляду воно не міняє (перевірено рендером).
   `usdrecord` і подібні переглядачі можуть показувати матеріали інакше, ніж iPhone, тож вигляд порівнюйте в RealityKit або на пристрої.
7. Закомітьте `source/`, `files.lock.json` і `backend/src/main/resources/catalog/`, відкрийте PR.
8. Перед merge чи деплоєм скопіюйте файли на сервер (нижче).

## Змінити файл моделі

Новий оригінал, `rotateY` чи `surface`:

1. Змініть оригінал чи опис і **збільште `version`**.
2. Кроки 3–8 з попереднього розділу.
3. Перевірка правил: `git fetch origin && catalog check --base origin/main`.

Назва, теги й превʼю нової версії не потребують: `convert` (лише для нового превʼю чи іконки), `render`, PR.

Прибрати модель: `published: false`, `render`, PR. Запис з опису не видаляйте.

## Гайд: додати, замінити чи прибрати тему

Опис — `infra/catalog/source/guide.json`, поля й правила — у [форматі](../../contracts/catalog/README.md). Порядок у списку — порядок показу. Перша опублікована тема `designs` — вступне відео онбордингу, вона не може мати `platforms`.

**Додати.** Покладіть відео (і за потреби іконку PNG чи JPEG) в `$ORIGINALS`, додайте тему з новим `id` (`uuidgen | tr A-Z a-z`), `key`, `title`, `section`, `published`, `video`.

**Замінити відео.** Покладіть новий файл під новим іменем (старий лишіть в архіві) і змініть `video` тієї самої теми. `id` не міняйте: інший вміст сам дає новий URL.

**Прибрати.** `published: false`. Тему з `guide.json` і сам файл `guide.json` не видаляйте.

Після будь-якої з цих змін:

1. `catalog convert --originals "$ORIGINALS" --out "$FILES"`
2. `catalog render && catalog verify --files "$FILES"`
3. Кожне нове відео на Mac: `avmediainfo "$FILES/<sha256>.mp4"` має закінчуватися `Movie analyzed with 0 error.` (`<sha256>` — у `files.lock.json`, розділ `videos`). Подивіться відео повністю: воно стане публічним.
4. PR з `source/guide.json`, `files.lock.json` і згенерованими JSON; перед деплоєм скопіюйте файли на сервер (нижче).

### Підготувати відео

Конвертер не перекодовує. Потрібні MP4 з H.264 (до рівня 4.1), звук AAC-LC або без звуку, без повороту в метаданих і геоданих, до 20 МБ. Якщо `convert` відповідає `E_VIDEO_UNSUPPORTED` чи `E_FILE_TOO_LARGE`, підготуйте копію на Mac:

```
avconvert -s original.mov -o ready.mp4 -p Preset1280x720
```

`avconvert` не зменшує частоту кадрів: запис понад 60 к/с може перевищити рівень 4.1. Повторний запуск дає інші байти, тому покладіть `ready.mp4` в архів оригіналів і вкажіть у `video` саме його.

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
3. Після деплою: у логах бекенду немає ERROR з `assetId`, а файл завантажується за URL з `GET /api/v1/catalog/models`; відео — за URL з `GET /api/v1/guide`.

`ASSETS_DIR` у `compose.dev.yml` (9.3) ще не зроблено.

## Rollback

| Ситуація | Дія |
| --- | --- |
| Погана модель | `published: false`, `catalog render`, PR |
| Повернути попередній файл моделі | повернути старий оригінал (`rotateY`, `surface`), поставити **новий, більший** `version`, `convert`, `render`, PR, скопіювати файли |
| Помилка в назві чи тегах | revert PR |
| Погане відео чи тема гайду | `published: false` або попередній `video` тієї самої теми, `convert`, `render`, PR |
| Поганий реліз бекенду | задеплоїти попередній образ: каталог повертається разом з ним, його файли досі на сервері |

Файли на сервері під час rollback не видаляйте.

## Типові помилки

| Повідомлення | Що робити |
| --- | --- |
| `E_LOCK_STALE` | запустити `convert`, потім `render` |
| `E_GENERATED_STALE` | запустити `render` і закомітити результат |
| `E_VERSION` | збільшити `version` моделі |
| `E_VIDEO_UNSUPPORTED`, `E_FILE_TOO_LARGE` для відео | «Підготувати відео» |
| `E_ID_REMOVED` | повернути запис в опис і поставити йому `published: false` |
| `error: … --out усередині робочої копії git` | вибрати `$FILES` поза репозиторієм |
| `verify` не знаходить файли на новому компʼютері | `convert` пропускає незмінені моделі: візьміть файли з архіву, а не `--force` |

Диск сервера втрачено: повторіть копіювання з `$FILES` або архіву.
