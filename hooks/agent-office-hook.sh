#!/usr/bin/env bash
# Sends a trimmed copy of a Claude Code hook event (JSON on stdin) to agent-office.
# It must never disturb Claude Code: no output, short timeouts, and always exit 0. See README.md.
# Compatible with the bash 3.2 of macOS.

exec 2>/dev/null
trap 'exit 0' EXIT

command -v jq >/dev/null || exit 0
[ -n "${AGENT_OFFICE_URL:-}" ] && [ -n "${AGENT_OFFICE_API_KEY:-}" ] || exit 0

# jq gives the milliseconds because the date command of macOS cannot.
occurred_at=$(jq -nr 'now | (. * 1000 | floor % 1000 + 1000 | tostring[1:]) as $ms
  | floor | strftime("%Y-%m-%dT%H:%M:%S") + "." + $ms + "Z"')
event_id=$(uuidgen || cat /proc/sys/kernel/random/uuid)
[ -n "$event_id" ] || exit 0

input=$(cat)

# The repository name of the git remote or, without one, the folder name.
dir=${CLAUDE_PROJECT_DIR:-$(printf '%s' "$input" | jq -r '.cwd // empty')}
project=$(git -C "$dir" config --get remote.origin.url)
project=${project##*@} # a URL can carry credentials
project=${project:-$dir}
project=${project%/}
project=${project##*[/:]}
project=${project%.git}

# Only the fields listed here leave the machine, so a new Claude Code field is never sent by accident.
body=$(printf '%s' "$input" | jq -c --arg event_id "$event_id" --arg occurred_at "$occurred_at" --arg project "$project" \
  --arg excluded "${AGENT_OFFICE_EXCLUDED_PROJECTS:-}" '
  # Every pattern is bounded or anchored: an open prefix like [\w-]* makes jq take seconds on a long command.
  def secret_name: "(?:passw(?:or)?d|passphrase|[_-]pass\\b|pwd|secret|token|(?:api|access)[_-]?key|credential)[\\w-]{0,40}";
  def value: "(?:\"(?:\\\\.|[^\"\\\\])*\"?|\u0027[^\u0027]*\u0027?|\\\\.|[^\\s\"\u0027;&|\\\\])+";
  def redact:
    gsub("(?<k>(?:authorization|cookie|api-?key|token|secret)[\\w-]{0,40}\\s*:\\s*)[^\"\u0027\\n]+"; "\(.k)[REDACTED]"; "i")
    | gsub("(?<k>\\b[A-Z_][A-Z0-9_]*=)" + value; "\(.k)[REDACTED]")
    | gsub("(?<k>" + secret_name + "\\\\?[\"\u0027]?\\s*[:=]\\s*)" + value; "\(.k)[REDACTED]"; "i")
    | gsub("(?<k>(?:(?:^|[\\s\"\u0027=(,])--?[\\w-]{0,30}|\\baws_)" + secret_name + "\\s+)" + value; "\(.k)[REDACTED]"; "i")
    | gsub("(?<k>[?&](?:key|sig|signature|auth|code)=)" + value; "\(.k)[REDACTED]"; "i")
    | gsub("(?<k>\\b(?:sshpass|login|mysql\\w{0,10})\\b[^\\n;&|]{0,80}?\\s-p\\s*)" + value; "\(.k)[REDACTED]")
    | gsub("(?<k>\\s(?:-u\\s*|--user[\\s=]+))(?=[\"\u0027]?[^\\s:\"\u0027]{1,100}:)" + value; "\(.k)[REDACTED]")
    | gsub("://[^/\\s@]+@"; "://[REDACTED]@")
    | gsub("\\b(?:bearer|basic)\\s+[\\w.~+/=-]{8,}"; "[REDACTED]"; "i")
    | gsub("\\b(?:(?:sk|pk|rk)[-_][\\w-]{16,}|gh[pousr]_\\w{16,}|github_pat_\\w+|glpat-[\\w-]+|xox[a-z]-[\\w-]+|A[KS]IA[A-Z0-9]{16}|AIza[\\w-]{30,}|npm_\\w{20,}|eyJ[\\w-]+\\.[\\w.-]+)"; "[REDACTED]")
    | gsub("-----BEGIN [\\s\\S]*"; "[REDACTED]");
  # Heredocs usually hold file contents. Redact before the final cut, so that no secret is cut in half and missed.
  # If a pattern fails, the event is still sent, without that text.
  def clean:
    if type == "string" then
      try (.[:2000] | sub("<<-?\\s*[\"\u0027\\\\]?\\w[\\s\\S]*"; "<<[heredoc removed]") | redact | .[:200]) catch "[not filtered, removed]"
    elif type == "number" or type == "boolean" then .
    else null end;
  # Not written with |= because in jq 1.6 it breaks the try inside clean.
  def only($names): with_entries(select(.key as $k | $names | index($k)) | {key, value: (.value | clean)} | select(.value != null));

  if ($excluded | ascii_downcase | split(",") | map(gsub("^\\s+|\\s+$"; "") | select(. != "")) | index($project | ascii_downcase)) then empty
  else
    ((.tool_name | strings) // "") as $tool
    | (if $tool | startswith("mcp__") then {}
       else (.tool_input | objects) // {} | only(["file_path", "notebook_path", "path", "command", "subagent_type"]
         + if $tool == "Bash" or $tool == "Agent" then ["description"] else [] end) end) as $tool_input
    | only(["session_id", "hook_event_name", "agent_id", "agent_type", "tool_name", "tool_use_id", "duration_ms",
        "is_interrupt", "source", "model", "reason", "trigger", "notification_type"])
    | {event_id: ($event_id | ascii_downcase), $occurred_at, $project} + .
      + if $tool == "" then {} else {tool_input: $tool_input} end
  end')
[ -n "$body" ] || exit 0

# The key goes through a file descriptor because command arguments are visible to other processes.
printf '%s' "$body" | curl -q --silent --output /dev/null --connect-timeout 2 --max-time 5 \
  --header 'Content-Type: application/json' --header @<(printf 'X-API-Key: %s\n' "$AGENT_OFFICE_API_KEY") \
  --data-binary @- --url "$AGENT_OFFICE_URL"
