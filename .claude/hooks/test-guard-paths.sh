#!/usr/bin/env bash
# Перевірка hook guard-paths.sh: подає йому JSON викликів Write/Edit і звіряє код виходу
# (0 — дозволено, 2 — заборонено). Працює на тимчасових git-репозиторіях, нічого не пише.
# Запуск: .claude/hooks/test-guard-paths.sh  (потрібні bash, git, jq).
set -uo pipefail

hook="$(cd "$(dirname "$0")" && pwd -P)/guard-paths.sh"
tmp="$(mktemp -d)"; tmp="$(cd "$tmp" && pwd -P)"
trap 'rm -rf "$tmp"' EXIT

repo="$tmp/repo"; other="$tmp/other-repo"; home="$tmp/home"
mkdir -p "$repo/docs/design" "$repo/backend" "$other" "$home/.claude"
git -C "$repo" init -q; git -C "$other" init -q
for r in "$repo" "$other"; do git -C "$r" -c user.name=t -c user.email=t@t commit -q --allow-empty -m init; done
# Worktree субагентів (як у Claude Code: .claude/worktrees/agent-…) і worktree іншого репозиторію.
wta="$repo/.claude/worktrees/agent-a"; wtb="$repo/.claude/worktrees/agent-b"; wto="$tmp/other-wt"
git -C "$repo" worktree add -q "$wta" -b wt-a; git -C "$repo" worktree add -q "$wtb" -b wt-b
git -C "$other" worktree add -q "$wto" -b wt-o
rogue="$tmp/rogue-wt"; git -C "$repo" worktree add -q "$rogue" -b wt-rogue   # той самий репо, поза .claude/worktrees/
ln -s "$home/.claude/settings.json" "$repo/docs/design/link.json"

export CLAUDE_PROJECT_DIR="$repo"
pass=0; fail=0

# check <очікуваний код> <агент або ""> <шлях> [інструмент]; cwd агента — $CWD або корінь репо.
check() {
  local want="$1" agent="$2" path="$3" tool="${4:-Write}" got input
  input="$(jq -n --arg a "$agent" --arg p "$path" --arg c "${CWD:-$repo}" --arg t "$tool" \
    '{tool_name: $t, tool_input: {file_path: $p}, cwd: $c} + (if $a == "" then {} else {agent_type: $a} end)')"
  "$hook" <<<"$input" >/dev/null 2>&1; got=$?
  if [[ "$got" == "$want" ]]; then pass=$((pass + 1))
  else fail=$((fail + 1)); echo "FAIL: agent='${agent:-<main>}' $tool $path: очікувано $want, отримано $got"; fi
}

# Усередині репозиторію — за роллю.
check 0 ui-designer  "$repo/docs/design/tokens.json"
check 0 ui-designer  "docs/design/screens/new.md"            # відносний шлях від cwd
check 2 ui-designer  "$repo/backend/App.kt"
check 0 backend-dev  "$repo/backend/src/App.kt" Edit
check 2 backend-dev  "$repo/android/app/Main.kt"
check 2 reviewer     "$repo/docs/design/tokens.json"
check 0 Explore      "$repo/README.md"                      # вбудований агент у межах репо
check 2 ui-designer  "$repo/flutter_app/packages/api_client/x.dart"
check 2 ""           "$repo/flutter_app/lib/a.g.dart"       # згенерований код — нікому

# Конфігурація Claude Code і git у репозиторії — не для субагентів.
check 2 general-purpose "$repo/.claude/settings.json"
check 2 qa              "$repo/.claude/hooks/test/x.sh"
check 2 backend-dev     "$repo/backend/.claude/settings.json"
check 2 docs-writer     "$repo/.mcp.json"
check 2 qa              "$repo/.git/hooks/test/pre-commit"
check 0 ""              "$repo/.claude/settings.json"       # основна сесія — як і раніше

# Поза репозиторієм — субагентам заборонено, основній сесії дозволено.
check 2 ui-designer     "$home/.claude/settings.json"
check 2 ui-designer     "$home/.claude.json"
check 2 general-purpose "$home/.claude/agents/evil.md"
check 2 Explore         "$tmp/scratch/notes.md"
check 2 backend-dev     "$other/backend/App.kt"              # інший репозиторій
check 0 ""              "$home/.claude/settings.json"
check 0 ""              "$tmp/scratch/notes.md"

# Обхід через ".." і символьні посилання.
check 2 ui-designer "$repo/docs/design/new/../../../../home/.claude/settings.json"
check 2 ui-designer "docs/design/a/b/../../../../../home/.claude/settings.json"
check 0 ui-designer "$repo/docs/design/new/../tokens.json"
check 2 ui-designer "$repo/docs/design/link.json"

# KAN-16, розділ 6 docs/PROJECT.md: субагент з ізоляцією worktree пише лише у свій worktree
# (.claude/worktrees/ того самого репозиторію), за правилами ролі.
CWD="$wta" check 0 ui-designer     "$wta/docs/design/tokens.json"
CWD="$wta" check 0 architect       "$wta/openspec/changes/c/proposal.md"
CWD="$wta" check 0 architect       "openspec/changes/c/tasks.md"          # відносний шлях від cwd
CWD="$wta" check 2 ui-designer     "$wta/backend/App.kt"                  # не його каталог
CWD="$wta" check 2 general-purpose "$wta/.claude/settings.json"           # конфігурація у worktree
CWD="$wta" check 2 qa              "$wta/.git"
CWD="$wta" check 2 ui-designer     "$wtb/docs/design/tokens.json"         # чужий worktree
CWD="$wta" check 2 ui-designer     "$repo/docs/design/tokens.json"        # основний checkout
CWD="$wta" check 2 ui-designer     "$home/.claude/settings.json"
CWD="$wto" check 2 ui-designer     "$wto/docs/design/tokens.json"         # worktree іншого репозиторію
CWD="$rogue" check 2 ui-designer   "$rogue/docs/design/tokens.json"       # worktree поза .claude/worktrees/
CWD="$wtb" check 0 ui-designer     "$wtb/docs/design/tokens.json"         # межу задає cwd агента (прийнятий ризик, див. hook)
check 2 ui-designer "$wta/docs/design/tokens.json"                        # з основного checkout у worktree

# Без кореня проєкту субагенту відмовляємо.
CLAUDE_PROJECT_DIR="$tmp/missing" check 2 ui-designer "$tmp/missing/docs/design/x.md"

echo "guard-paths: $pass пройдено, $fail провалено"
[[ "$fail" -eq 0 ]]
