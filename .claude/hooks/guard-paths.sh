#!/usr/bin/env bash
# PreToolUse hook для Edit|Write|NotebookEdit.
# Блокує (exit 2) запис у згенерований код і запис субагента поза каталогами його ролі
# (docs/PROJECT.md, розділ 6). Роль береться з поля agent_type вхідного JSON:
# воно є, лише коли виклик робить субагент. Основна сесія (техлід) обмежується лише
# забороною згенерованого коду. Будь-який субагент, зокрема вбудований (Explore, Plan,
# general-purpose), не пише поза коренем репозиторію проєкту ($CLAUDE_PROJECT_DIR, а для
# субагента з ізоляцією worktree — поза своїм worktree того самого репозиторію) і
# в конфігурацію Claude Code та git усередині нього (.claude/, .mcp.json, .git): інакше
# підкинутий у задачу текст міг би змусити агента дописати hooks у ~/.claude/settings.json,
# тобто виконати довільні команди.
#
# Обмеження: hook бачить тільки інструменти Edit/Write/NotebookEdit. Запис через Bash
# він не ловить — тому dev-агентам Bash дається лише для збірок і тестів (див. файли агентів).
# Перевірка: .claude/hooks/test-guard-paths.sh.
set -euo pipefail

input="$(cat)"
agent="$(jq -r '.agent_type // ""' <<<"$input")"
path="$(jq -r '.tool_input.file_path // .tool_input.notebook_path // ""' <<<"$input")"
cwd="$(jq -r '.cwd // ""' <<<"$input")"
# Код виходу, відмінний від 2, Claude Code вважає неблокуючою помилкою і дозволяє запис.
# Для субагента внутрішня помилка hook означає відмову.
trap '[[ -n "${agent:-}" ]] && { echo "guard-paths: внутрішня помилка, запис для агента $agent відхилено." >&2; exit 2; }' ERR

[[ -z "$path" ]] && exit 0
[[ "$path" != /* ]] && path="${cwd:-$PWD}/$path"

# Лексично прибираємо "." і ".." так само, як це зробить інструмент запису. Інакше
# "docs/design/new/../../../../x" через неіснуючий каталог виглядав би як шлях у репо.
normalize() {
  local rest="$1" part out=""
  while [[ -n "$rest" ]]; do
    part="${rest%%/*}"
    if [[ "$rest" == */* ]]; then rest="${rest#*/}"; else rest=""; fi
    case "$part" in
      ''|.) ;;
      ..) out="${out%/*}" ;;
      *) out="$out/$part" ;;
    esac
  done
  printf '%s\n' "${out:-/}"
}
path="$(normalize "$path")"

# Корінь git-репозиторію (або worktree), до якого належить каталог; для файлу в
# submodule (reference/ios-app) — корінь основного репозиторію. Без символьних посилань.
repo_root() {
  local d="$1" r super
  r="$(git -C "$d" rev-parse --show-toplevel 2>/dev/null || true)"
  super="$(git -C "$d" rev-parse --show-superproject-working-tree 2>/dev/null || true)"
  [[ -n "$super" ]] && r="$super"
  [[ -n "$r" ]] && (cd "$r" 2>/dev/null && pwd -P) || true
}

# Чи належать два корені (основний checkout і worktree) одному репозиторію: спільний git common dir.
# --path-format=absolute потребує git 2.31+; на старішому git запис у worktree буде відхилено.
same_repo() {
  local a b
  a="$(git -C "$1" rev-parse --path-format=absolute --git-common-dir 2>/dev/null || true)"
  b="$(git -C "$2" rev-parse --path-format=absolute --git-common-dir 2>/dev/null || true)"
  [[ -n "$a" && -n "$b" ]] || return 1
  a="$(cd "$a" 2>/dev/null && pwd -P)" || return 1
  b="$(cd "$b" 2>/dev/null && pwd -P)" || return 1
  [[ "$a" == "$b" ]]
}

# Для нового файлу піднімаємось до першого наявного каталогу.
dir="$(dirname "$path")"
while [[ ! -d "$dir" && "$dir" != "/" ]]; do dir="$(dirname "$dir")"; done
root="$(repo_root "$dir")"
dir_real="$(cd "$dir" && pwd -P)"
path="${dir_real%/}/${path#"${dir%/}"/}"

deny() {
  echo "guard-paths: запис у '${rel:-$path}' заборонено${agent:+ для агента '$agent'}. $1" >&2
  exit 2
}

if [[ -n "$agent" ]]; then
  # Корінь проєкту, у якому працює сесія. Без нього вирішити не можемо — відмовляємо.
  project="$(repo_root "${CLAUDE_PROJECT_DIR:-${cwd:-$PWD}}")"
  [[ -z "$project" ]] && deny "Не вдалося визначити корінь проєкту (CLAUDE_PROJECT_DIR)."
  # Субагент з ізоляцією worktree працює у власному worktree того самого репозиторію
  # (.claude/worktrees/agent-…), а CLAUDE_PROJECT_DIR вказує на основний checkout.
  # Тоді межа запису — корінь його worktree (за cwd), а не основний checkout і не чужий worktree.
  # Приймаємо лише worktree у .claude/worktrees/ проєкту: інакше агент через Bash міг би
  # створити worktree, напр., у ~/.claude/skills і писати туди. Обмеження: cwd задає сам
  # агент, тож cd у чужий worktree у .claude/worktrees/ hook не відрізнить — як і запис через Bash.
  own="$(repo_root "${cwd:-$PWD}")"
  if [[ -n "$own" && "$own" == "$project"/.claude/worktrees/* ]] && same_repo "$own" "$project"; then
    project="$own"
  fi
  # Поза репозиторієм проєкту (~/.claude, scratchpad, /tmp, інший репозиторій чи worktree).
  [[ "$root" != "$project" || "$path" != "$project"/* ]] \
    && deny "Субагентам заборонено писати поза репозиторієм проєкту ($project)."
  # Сам файл — символьне посилання: запис пішов би туди, куди воно вказує.
  [[ -L "$path" ]] && { rel="${path#"$project"/}"; deny "Файл є символьним посиланням."; }
fi

# Поза репозиторієм (scratchpad, /tmp, пам'ять) — для основної сесії не обмежуємо.
[[ -z "$root" || "$path" != "$root"/* ]] && exit 0
rel="${path#"$root"/}"

# 1. Згенерований код — нікому.
case "$rel" in
  flutter_app/packages/api_client/*|*.g.dart|*.freezed.dart|*/build/generated/*|build/generated/*)
    deny "Це згенерований код: змініть contracts/ або генератор і перегенеруйте." ;;
  reference/ios-app/*)
    deny "Старий iOS-додаток — read-only референс (docs/PROJECT.md, розділ 2.1)." ;;
esac

# 2. Основна сесія — без обмежень за ролями.
[[ -z "$agent" ]] && exit 0

# 3. Конфігурація Claude Code і git — лише основна сесія (техлід): hooks, permissions,
# MCP-сервери, skills і git hooks виконують команди або керують агентами.
case "$rel" in
  .claude|.claude/*|*/.claude|*/.claude/*|.agents|.agents/*|.mcp.json|*/.mcp.json|.git|.git/*|*/.git|*/.git/*)
    deny "Конфігурацію Claude Code і git змінює лише основна сесія (docs/PROJECT.md, розділ 16)." ;;
esac

# Відмітка виконаних задач у tasks.md активної зміни дозволена всім виконавцям.
tasks_md() { [[ "$rel" == openspec/changes/*/tasks.md ]]; }
# Тестові каталоги (для qa).
test_path() {
  case "$rel" in
    */test/*|*/tests/*|*/testing/*|*/androidTest/*|*/testDebug/*|*/integration_test/*|*/patrol_test/*|*/test_driver/*|.maestro/*|*/.maestro/*|docs/qa/*) return 0 ;;
  esac
  return 1
}
ar_path() {
  case "$rel" in
    android/core/ar/*|android/feature/room-scan/*|flutter_app/packages/ar_bridge/*) return 0 ;;
  esac
  return 1
}

case "$agent" in
  spec-analyst)
    case "$rel" in openspec/changes/*|docs/qa/parity-matrix.md|docs/qa/parity/*) exit 0 ;; esac ;;
  architect)
    case "$rel" in contracts/*|docs/adr/*|openspec/changes/*|docs/qa/parity-matrix.md|CLAUDE.md|*/CLAUDE.md) exit 0 ;; esac ;;
  backend-dev)
    tasks_md && exit 0
    case "$rel" in backend/*) exit 0 ;; esac ;;
  android-dev)
    tasks_md && exit 0
    ar_path && deny "AR-модулі належать ar-dev."
    case "$rel" in android/*) exit 0 ;; esac ;;
  flutter-dev)
    tasks_md && exit 0
    ar_path && deny "AR-плагін належить ar-dev."
    case "$rel" in flutter_app/*) exit 0 ;; esac ;;
  ar-dev)
    tasks_md && exit 0
    ar_path && exit 0 ;;
  ui-designer)
    case "$rel" in docs/design/*) exit 0 ;; esac ;;
  qa)
    tasks_md && exit 0
    test_path && exit 0 ;;
  docs-writer)
    case "$rel" in docs/adr/*) deny "ADR пише architect." ;; esac
    case "$rel" in docs/*|openspec/*|README.md|*/README.md|CHANGELOG.md) exit 0 ;; esac ;;
  devops)
    case "$rel" in infra/*|.github/*|docs/runbooks/*) exit 0 ;; esac ;;
  reviewer|security-reviewer)
    deny "Рецензенти лише звітують і не змінюють файли." ;;
  *)
    # Невідомий або вбудований агент (Explore, Plan, general-purpose) — у межах репозиторію
    # як основна сесія.
    exit 0 ;;
esac

deny "Дозволені каталоги ролі — docs/PROJECT.md, розділ 6. Якщо зміна потрібна, поверни запит основній сесії або відповідному агенту."
