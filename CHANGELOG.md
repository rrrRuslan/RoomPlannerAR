# Changelog

Формат — [Keep a Changelog](https://keepachangelog.com/uk/1.1.0/), коміти — Conventional Commits з ключем тікета KAN-xxx. Веде `docs-writer`.

## [Unreleased]

### Added
- KAN-15: workflow `pr-title.yml` перевіряє назву кожного PR у `main` на формат Conventional Commits з ключем KAN (`<type>[(scope)][!]: KAN-<n> <опис>`); статус `pr-title` дорадчий, доки техлід не додасть його в required checks.
- Фаза 0: структура монорепозиторію, `CLAUDE.md`, 12 агентів, hooks і permissions, OpenSpec, скелет CI.
- KAN-6: старий iOS-додаток підключено як read-only submodule `reference/ios-app` на тегу `AppStore-2.0(9)`; hook блокує запис у нього, читання `GoogleService-Info.plist` заборонено.
- KAN-9: workflow `ai-review.yml`: на кожен PR агенти `reviewer` і `security-reviewer` (промпти з базової гілки, лише інструменти читання) публікують один коментар із вердиктами; доступ — токен підписки Claude у секреті `CLAUDE_CODE_OAUTH_TOKEN` (`claude setup-token`).
- KAN-7: інструкція з підключення MCP і плагінів (`docs/PROJECT.md`, розділ 4). `ui-designer` обмежено файлами й сервером `figma`, adb-mcp закріплено на перевіреному коміті, дзеркало в Confluence відкладено.

### Changed
- KAN-12: план уточнено за аналізом iOS-референсу: старий додаток не використовує Firestore (каталог — Remote Config і Storage, дані — на пристрої); акаунти й синхронізація — після першого релізу; push і варіанти матеріалів — поза обсягом; дизайн привʼязується до плану кімнати, відновлення AR на Android — за привʼязкою до плану (ADR-007, розділи 2, 3, 7, 11.1).

### Security
- KAN-13: hook `guard-paths.sh` забороняє субагентам запис поза репозиторієм проєкту (`~/.claude/`, `~/.claude.json`, `/tmp`, інші репозиторії й worktree) і в `.claude/`, `.agents/`, `.mcp.json`, `.git`; шлях нормалізується (`..`, символьні посилання), помилка hook для субагента — відмова. Основна сесія без змін. Перевірка — `.claude/hooks/test-guard-paths.sh`.
- KAN-16: hook `guard-paths.sh` дозволяє субагенту з ізоляцією worktree писати у свій worktree того самого репозиторію (за `cwd` і спільним git common dir); чужий worktree, основний checkout і конфігурація в worktree заборонені. Знайдено на воротах G1.
