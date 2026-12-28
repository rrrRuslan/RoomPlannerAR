# Конвертер каталогу й гайду

Специфікація: [contracts/catalog/README.md](../../../contracts/catalog/README.md). Як ним користуватися: [runbook](../../../docs/runbooks/catalog.md).

`render`, `check` і `verify` потребують лише Python 3.11+. Для `convert` і тестів потрібні ще Node 26 і залежності.

## Встановлення

З кореня репозиторію (macOS arm64 або Linux x86_64):

```
cd infra/catalog/converter
python3.14 -m venv .venv          # будь-який Python 3.11–3.14
.venv/bin/pip install --require-hashes -r requirements.txt
npm ci --ignore-scripts
```

## Запуск

```
.venv/bin/python cli.py convert --originals <dir> --out <dir поза git> [--only <key>] [--force]
.venv/bin/python cli.py render [--check]
.venv/bin/python cli.py check --base origin/main
.venv/bin/python cli.py verify --files <dir>
.venv/bin/python -m unittest discover -s tests
```

`--root <dir>` (перед командою) бере опис, lock і згенеровані файли з іншого кореня: для тестів і пробних прогонів.

Коди завершення: `0` — успіх, `1` — помилки перевірок, `2` — неправильні аргументи або немає потрібної програми.
