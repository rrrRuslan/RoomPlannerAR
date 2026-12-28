# Architecture Decision Records

Кожне архітектурне рішення — окремий файл `ADR-xxx-<slug>.md`. Пише `architect`, апрувить техлід. Змінювати стек можна лише новим ADR.

| ADR | Рішення | Статус |
| --- | --- | --- |
| ADR-001 | [Монорепозиторій для всіх компонентів](ADR-001-monorepo.md) | Прийнято |
| ADR-002 | [Contract-first: OpenAPI як єдине джерело правди, клієнти генеруються](ADR-002-contract-first-openapi.md) | Прийнято |
| ADR-003 | [Бекенд на Kotlin + Spring Boot](ADR-003-backend-kotlin-spring.md) | Прийнято |
| ADR-004 | [Два мобільні клієнти: нативний Android і Flutter від одного контракту](ADR-004-two-mobile-clients.md) | Прийнято |
| ADR-005 | [Агентна розробка в Claude Code, людина апрувить кожен merge](ADR-005-agentic-development.md) | Прийнято |
| ADR-006 | Стратегія сканування кімнати і відновлення дизайну на Android | Після технічного spike |
| ADR-007 | [Новий незалежний продукт; старий iOS-додаток — лише референс](ADR-007-independent-product.md) | Прийнято |
| ADR-008 | [Специфікації й зміни ведуться в OpenSpec](ADR-008-openspec.md) | Прийнято |
| ADR-009 | [Цільові платформи, форм-фактор і мова інтерфейсу першого релізу](ADR-009-platforms-and-ui-language.md) | Прийнято |
| ADR-010 | [Без certificate pinning у першому релізі](ADR-010-no-certificate-pinning.md) | Прийнято |
| ADR-011 | [Зрізи фази 3 і правило їх закриття](ADR-011-phase-3-slices.md) | Прийнято |
| ADR-012 | [Імпорт каталогу і зберігання файлів моделей](ADR-012-catalog-import-and-model-files.md) | Прийнято |
| ADR-013 | [Аналітика, звіти про збої і згода користувача](ADR-013-analytics-and-consent.md) | Запропоновано |

## Шаблон

```markdown
# ADR-xxx: <рішення>
Статус: Запропоновано | Прийнято | Замінено ADR-yyy
Дата: YYYY-MM-DD

## Контекст
## Рішення
## Наслідки
## Розглянуті альтернативи
```
