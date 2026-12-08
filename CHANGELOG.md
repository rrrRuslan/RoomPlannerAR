# Changelog

Формат — [Keep a Changelog](https://keepachangelog.com/uk/1.1.0/), коміти — Conventional Commits з ключем тікета KAN-xxx. Веде `docs-writer`.

## [Unreleased]

### Added
- Фаза 0: структура монорепозиторію, `CLAUDE.md`, 12 агентів, hooks і permissions, OpenSpec, скелет CI.
- KAN-6: старий iOS-додаток підключено як read-only submodule `reference/ios-app` на тегу `AppStore-2.0(9)`; hook блокує запис у нього, читання `GoogleService-Info.plist` заборонено.
- KAN-9: workflow `ai-review.yml`: на кожен PR агенти `reviewer` і `security-reviewer` (промпти з базової гілки, лише інструменти читання) публікують один коментар із вердиктами; доступ — токен підписки Claude у секреті `CLAUDE_CODE_OAUTH_TOKEN` (`claude setup-token`).
- KAN-7: інструкція з підключення MCP і плагінів (Atlassian, adb-mcp, Figma; GitHub через `gh`) у `docs/PROJECT.md`, розділ 4, і посилання в `CLAUDE.md`; `ui-designer` обмежено інструментами файлів і сервера `figma`, skill `figma-use` йому передає основна сесія; MCP-сервери підключаються з `-s user`; adb-mcp закріплено на перевіреному коміті 0.25.0; дзеркало в Confluence відкладене до його підключення.

### Changed
- KAN-12: план уточнено за аналізом iOS-референсу: старий додаток не використовує Firestore (каталог — Remote Config і Storage, дані — на пристрої); акаунти й синхронізація — після першого релізу; push і варіанти матеріалів — поза обсягом; дизайн привʼязується до плану кімнати, відновлення AR на Android — за привʼязкою до плану (ADR-007, розділи 2, 3, 7, 11.1).
