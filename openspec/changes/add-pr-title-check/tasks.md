# Tasks: add-pr-title-check

Тікет: KAN-15. Гілка: `ci/KAN-15-add-pr-title-check`. API-контракт не змінюється, тому групи `architect` (контракт) і `qa` (паритет клієнтів) відсутні.

## 1. devops — workflow у `.github/workflows/`

- [ ] 1.1 Додати workflow перевірки назви PR `.github/workflows/pr-title.yml` з job `pr-title` (стабільна назва статусу) для кожного PR у `main`, зокрема чернеток (draft), на події відкриття, повторного відкриття, зміни назви і нових комітів; перевірка: workflow запускається на PR цієї зміни, статус `pr-title` видно в PR.
- [x] 1.2 Реалізувати правило формату з вимоги «PR title follows Conventional Commits with a ticket key»; перевірка: усі назви зі сценаріїв `specs/dev-workflow/spec.md` дають очікуваний результат (локальний прогін таблиці назв, результат в описі PR).
- [ ] 1.3 Повідомлення про провал показує формат, дозволені type і приклад `ci: KAN-9 add AI review workflow for pull requests`; перевірка: лог або скриншот провального запуску на тимчасовій назві PR, наприклад `fix: typo`.
- [ ] 1.4 Виняток для Dependabot за автором PR, а не за назвою; перевірка: PR Dependabot проходить, а PR людини з назвою `chore(deps): Bump ...` без ключа падає.
- [ ] 1.5 Безпека workflow: мінімальні права (лише читання, без секретів), без checkout і виконання коду з PR; назва PR — недовірені дані, вона не підставляється напряму в shell-команди (лише через змінну середовища); перевірка: ревʼю `security-reviewer` без blocker/major.
- [x] 1.6 `openspec validate add-pr-title-check --strict` проходить; перевірка: вивід команди в описі PR.

## 2. docs-writer — документація

- [x] 2.1 Додати рядок про новий workflow у таблицю пайплайнів `docs/PROJECT.md`, розділ 14: тригер (кожен PR у `main`: відкриття, зміна назви, нові коміти), кроки (перевірка формату, виняток Dependabot), статус (дорадчий, доки техлід не зробить обовʼязковим); перевірка: таблиця рендериться, рядок відповідає фактичному workflow.
- [x] 2.2 Додати запис `KAN-15` у `CHANGELOG.md`, `[Unreleased]` → `Added`; перевірка: запис є в diff PR.

## 3. Техлід — після merge

- [ ] 3.1 Вирішити, чи робити перевірку назви обовʼязковою, і за потреби додати її в required status checks branch protection `main`; перевірка: тестовий PR з назвою `fix: typo` не можна змерджити.

## Workflow follow-up

- Після merge `docs-writer` архівує зміну (`/openspec-archive-change add-pr-title-check`), і `dev-workflow` зʼявляється в `openspec/specs/`.
