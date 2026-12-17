#!/usr/bin/env bash
# Tests for agent-office-hook.sh. Needs bash, jq, curl, git and python3 (only for the fake server).
set -u

hooks=$(cd "$(dirname "$0")/.." && pwd)
fixtures=$hooks/fixtures
events="SessionStart UserPromptSubmit PreToolUse PostToolUse PostToolUseFailure Notification SubagentStart SubagentStop PreCompact Stop SessionEnd"
tmp=$(mktemp -d)
failures=0

mkdir "$tmp/requests"
python3 "$hooks/test/fake_server.py" "$tmp/requests" &
server=$!
trap 'kill $server; rm -rf "$tmp"' EXIT
for _ in $(seq 50); do [ -s "$tmp/requests/port" ] && break; sleep 0.1; done
base=http://127.0.0.1:$(cat "$tmp/requests/port")

unset CLAUDE_PROJECT_DIR AGENT_OFFICE_EXCLUDED_PROJECTS
export AGENT_OFFICE_URL=$base/api/ingest AGENT_OFFICE_API_KEY=test-key

check() { # description, command...
  local description=$1
  shift
  if "$@" >/dev/null 2>&1; then echo "ok    $description"; else echo "FAIL  $description"; failures=$((failures + 1)); fi
}

# Runs the hook with the JSON on stdin. Leaves its exit code in $code and the request, if any, in $tmp/request.
run_hook() {
  rm -f "$tmp"/requests/*.json "$tmp/request"
  "${BASH:-bash}" "$hooks/agent-office-hook.sh" >"$tmp/output" 2>&1
  code=$?
  [ -f "$tmp/requests/0.json" ] && cp "$tmp/requests/0.json" "$tmp/request"
}

sent() { jq -e "$1" "$tmp/request"; }
sent_text() { grep -qF -- "$1" "$tmp/request"; }
not_sent_text() { [ -f "$tmp/request" ] && ! sent_text "$1"; }
nothing_sent() { [ ! -f "$tmp/request" ]; }

echo "# Fixtures and settings snippet"
for file in "$fixtures"/*.json "$hooks/settings.snippet.json"; do
  check "$(basename "$file") is valid JSON" jq -e . "$file"
done
for event in $events; do
  check "$event has a fixture" jq -e --arg e "$event" '.hook_event_name == $e' "$fixtures/$event.json"
  check "$event is registered as an async hook" jq -e --arg e "$event" \
    '.hooks[$e][0].hooks[0] | .async == true and (.command | endswith("agent-office-hook.sh"))' "$hooks/settings.snippet.json"
done
check "the snippet registers no other event" jq -e --arg e "$events" '(.hooks | keys) == ($e | split(" ") | sort)' "$hooks/settings.snippet.json"
check "the subagent fixture carries agent_id" jq -e '.agent_id | length > 0' "$fixtures/PreToolUse.subagent.json"

echo "# Request"
for event in $events; do
  run_hook <"$fixtures/$event.json"
  check "$event is sent" sent ".body.hook_event_name == \"$event\" and (.body.session_id | length == 36)"
  check "$event sends no contents, prompts or messages" not_sent_text "removed>"
  check "$event sends only known fields" sent '.body | keys - ["event_id","occurred_at","project","session_id","hook_event_name","agent_id","agent_type","tool_name","tool_use_id","tool_input","duration_ms","is_interrupt","source","model","reason","trigger","notification_type"] == []'
  check "$event prints nothing and exits 0" test "$code" -eq 0 -a ! -s "$tmp/output"
done
run_hook <"$fixtures/PreToolUse.subagent.json"
check "posts to the configured URL with the API key" sent '.path == "/api/ingest" and .headers["x-api-key"] == "test-key"'
check "sends the subagent id" sent '.body.agent_id == "a3c9d73a97e20cb15"'
check "occurred_at is the current UTC time with milliseconds" sent \
  '.body.occurred_at | test("^[0-9-]{10}T[0-9:]{8}\\.[0-9]{3}Z$") and ((sub("\\.[0-9]+"; "") | fromdate) - now | fabs < 10)'
first=$(jq -r .body.event_id "$tmp/request" 2>/dev/null)
check "event_id is a UUID" sent '.body.event_id | test("^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$")'
run_hook <"$fixtures/PreToolUse.subagent.json"
check "each send has a different event_id" sent ".body.event_id != \"$first\""
run_hook < <(sleep 2; cat "$fixtures/Stop.json")
check "occurred_at is taken when the script starts" sent 'now - (.body.occurred_at | sub("\\.[0-9]+"; "") | fromdate) >= 2'

echo "# Truncation and secrets"
long=$(printf 'x%.0s' $(seq 500))
jq --arg p "/home/user/$long" '.tool_input.file_path = $p' "$fixtures/PreToolUse.json" >"$tmp/input"
run_hook <"$tmp/input"
check "truncates long paths" sent '.body.tool_input.file_path | startswith("/home/user/x") and length == 200'

command_input() { jq --arg c "$1" '.tool_input.command = $c' "$fixtures/PreToolUse.subagent.json" >"$tmp/input"; }
command_input "echo $long"
run_hook <"$tmp/input"
check "truncates long commands" sent '.body.tool_input.command | startswith("echo x") and length == 200'

while IFS= read -r command; do
  command_input "$command"
  run_hook <"$tmp/input"
  check "filters: $command" not_sent_text S3cr3t
  check "  and keeps the rest of the command" sent_text visible
done <<'COMMANDS'
visible; curl -H "Authorization: Bearer S3cr3t" https://example.com
visible; curl -H 'X-API-Key: S3cr3t' https://example.com
visible; API_KEY=S3cr3t ./run.sh
visible; export DB_PASSWORD="two words S3cr3t"
visible; MY_VAR=S3cr3t ./run.sh
visible; mytool --token S3cr3t
visible; mytool --password='S3cr3t'
visible; curl -u admin:S3cr3t https://example.com
visible; git clone https://user:S3cr3t@example.com/repo.git
visible; curl https://example.com?access_token=S3cr3t
visible; curl -d '{"password": "S3cr3t"}' https://example.com
visible; gpg --passphrase S3cr3t -d file
visible; sshpass -p S3cr3t ssh example.com
visible; docker login -u me -p S3cr3t
visible; aws configure set aws_secret_access_key S3cr3t
visible; curl "https://example.com?a=1&key=S3cr3t"
visible; echo ghp_S3cr3tS3cr3tS3cr3tS3cr3tS3cr3t
visible; echo sk-ant-S3cr3tS3cr3tS3cr3tS3cr3t
COMMANDS
command_input "$(printf 'visible %0185d API_KEY=S3cr3tS3cr3t' 0)"
run_hook <"$tmp/input"
check "filters a secret cut by the truncation" not_sent_text S3c
command_input "$(printf 'cat > visible.txt <<EOT\nheredoc body\nEOT')"
run_hook <"$tmp/input"
check "does not send heredoc bodies" not_sent_text "heredoc body"
check "  and keeps the command before them" sent_text visible.txt
for text in a password password- password-- - '"' "://" "KEY=" "token: " "curl -u "; do
  command_input "$(for _ in $(seq 4000); do printf '%s' "$text"; done)"
  SECONDS=0
  run_hook <"$tmp/input"
  check "filters 4000 times '$text' in a short time" test -f "$tmp/request" -a "$SECONDS" -le 2
done
command_input "git push -u origin main"
run_hook <"$tmp/input"
check "keeps harmless commands as they are" sent '.body.tool_input.command == "git push -u origin main"'
jq '.prompt = "S3cr3t" | .message = "S3cr3t" | .tool_response = "S3cr3t" | .new_field = "S3cr3t" | .model = ["S3cr3t"]
  | .tool_input = {command: ["S3cr3t"], file_path: {a: "S3cr3t"}, content: "S3cr3t"}' "$fixtures/PostToolUse.json" >"$tmp/input"
run_hook <"$tmp/input"
check "does not send unknown fields or unexpected types" not_sent_text S3cr3t
jq '.tool_name = "mcp__notes__create" | .tool_input = {description: "private note"}' "$fixtures/PreToolUse.json" >"$tmp/input"
run_hook <"$tmp/input"
check "does not send the input of MCP tools" not_sent_text "private note"

echo "# Project name and exclusion"
git init -q "$tmp/folder-name"
jq --arg d "$tmp/folder-name" '.cwd = $d' "$fixtures/Stop.json" >"$tmp/input"
run_hook <"$tmp/input"
check "uses the folder name without a git remote" sent '.body.project == "folder-name"'
for url in https://user:S3cr3t@example.com/owner/repo-name.git git@example.com:owner/repo-name.git https://example.com/owner/repo-name/; do
  git -C "$tmp/folder-name" config remote.origin.url "$url"
  run_hook <"$tmp/input"
  check "uses the repository name of $url" sent '.body.project == "repo-name"'
done
git -C "$tmp/folder-name" config remote.origin.url https://user:S3cr3t@example.com
run_hook <"$tmp/input"
check "does not send credentials of a remote URL without a path" sent '.body.project == "example.com"'
git -C "$tmp/folder-name" config remote.origin.url https://example.com/owner/repo-name
CLAUDE_PROJECT_DIR=$tmp/folder-name run_hook <"$fixtures/Stop.json"
check "prefers the session's project folder over cwd" sent '.body.project == "repo-name"'
AGENT_OFFICE_EXCLUDED_PROJECTS="other, Repo-Name" run_hook <"$tmp/input"
check "skips an excluded project" nothing_sent
AGENT_OFFICE_EXCLUDED_PROJECTS="other, repo" run_hook <"$tmp/input"
check "sends a project that is not excluded" sent '.body.project == "repo-name"'

echo "# Never blocks Claude Code"
AGENT_OFFICE_URL=http://127.0.0.1:1 run_hook <"$tmp/input"
check "exits 0 when the server is down" test "$code" -eq 0 -a ! -s "$tmp/output"
SECONDS=0
AGENT_OFFICE_URL=$base/hang run_hook <"$tmp/input"
check "gives up on a server that does not answer" test "$code" -eq 0 -a "$SECONDS" -ge 1 -a "$SECONDS" -le 8
AGENT_OFFICE_API_KEY='' run_hook <"$tmp/input"
check "sends nothing without an API key" nothing_sent
check "  and exits 0" test "$code" -eq 0
run_hook <<<'not json'
check "sends nothing for invalid input" nothing_sent
check "  and exits 0" test "$code" -eq 0
mkdir "$tmp/bin"
for tool in bash cat curl git uuidgen; do ln -s "$(command -v "$tool")" "$tmp/bin/$tool"; done
rm -f "$tmp"/requests/*.json
(PATH=$tmp/bin; "$BASH" "$hooks/agent-office-hook.sh" <"$tmp/input" >"$tmp/output" 2>&1; echo $? >"$tmp/code")
check "exits 0 and sends nothing without jq" test "$(cat "$tmp/code")" = 0 -a ! -s "$tmp/output" -a ! -f "$tmp/requests/0.json"

echo
if [ "$failures" -gt 0 ]; then echo "$failures checks failed"; exit 1; fi
echo "All checks passed"
