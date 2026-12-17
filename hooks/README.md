# Claude Code hook

`agent-office-hook.sh` sends a trimmed copy of each Claude Code event to agent-office. It runs in the background and never blocks Claude Code: the request takes 5 seconds at most, and the script always exits 0.

## Installation

Needs `bash`, `curl`, `git` and [`jq`](https://jqlang.org) 1.6 or later. **Without `jq` the hook exits 0 and sends nothing.**

1. Copy the script:

   ```bash
   mkdir -p ~/.claude/hooks
   cp hooks/agent-office-hook.sh ~/.claude/hooks/
   ```

2. Merge `settings.snippet.json` into `~/.claude/settings.json`. If you already have `env` or `hooks`, add these entries to yours.
3. Set the variables in the `env` block:

| Variable | Value |
| --- | --- |
| `AGENT_OFFICE_URL` | Full URL of the ingest endpoint. Use `https`, because the key travels in a header. Without it nothing is sent |
| `AGENT_OFFICE_API_KEY` | Sent in the `X-API-Key` header. Without it nothing is sent |
| `AGENT_OFFICE_EXCLUDED_PROJECTS` | Optional. Comma-separated project names that are never sent, ignoring case |

Claude Code passes the `env` block to every command it runs, so Claude can read the API key. Use a key that only serves to send events.

The project name is the repository name of the git `origin` remote, or the folder name without one.

## What is sent

One flat JSON object per event, with the field names of Claude Code plus three added by the script:

- `event_id`: a new UUID per event. Claude Code has no id of its own for this: `tool_use_id` is the same in `PreToolUse` and `PostToolUse`.
- `occurred_at`: UTC time with milliseconds, taken when the script starts. Events can arrive out of order.
- `project`.

Only the fields listed in the script are sent, with every text cut to 200 characters. Prompts, file contents, tool output, error messages, Claude's replies and the input of MCP tools are not on that list.

In commands, the script replaces known secret patterns with `[REDACTED]` and drops heredoc bodies. If a pattern fails, the text is replaced with `[not filtered, removed]`. This reduces the risk but does not remove it: a secret in an unknown format, such as `openssl enc -k MyPassword`, is sent. Exclude the projects where that matters.

## Fixtures

`fixtures/` holds one real payload per event, as Claude Code passes it to the hook (so without the three added fields). They were captured on 2026-12-17 with **Claude Code 2.1.351** on Linux (`m7-homelab`). Prompts, contents, replies, command output, personal paths and the model name were replaced.

- **Tools used inside a subagent carry `agent_id` and `agent_type`**: see `PreToolUse.subagent.json`. The main agent's events have neither.
- `SubagentStop` also fires, with an empty `agent_type` and no `SubagentStart`, for agents that Claude Code runs internally.

Run the tests with `hooks/test/run.sh`. They also need `python3`, for the fake server.

## Remote Control

The hooks fire in a Remote Control session. Checked on `m7-homelab` with Claude Code 2.1.351, in a session started by `claude remote-control`: `UserPromptSubmit`, `PreToolUse`, `PostToolUse`, `PostToolUseFailure`, `SubagentStart`, `SubagentStop` and `Stop` all fired as in a local session. `SessionStart`, `SessionEnd`, `Notification` and `PreCompact` did not occur during the test, so they are not confirmed. It is not confirmed that the messages came from the phone and not from another client.

## Known limitations

- Events are lost while the server is unreachable, for example when the laptop is away from home without WireGuard. They are not queued or sent again.
- `claude -p` stops background hooks when it finishes, so its last `Stop` event can be lost. Interactive sessions are not affected.
- Not tested on macOS itself, only with its bash version (3.2) on Linux.
