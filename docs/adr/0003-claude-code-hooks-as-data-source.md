# 0003. Claude Code hooks as the data source

Date: 2026-12-15 · Status: accepted

## Context

The panel needs to know what Claude Code is doing in any project, as it happens, without slowing it down. The events can contain sensitive data: file contents, prompts, or secrets inside a command.

## Decision

- Use global Claude Code hooks (`~/.claude/settings.json`) that run a script asynchronously and send each event to `POST /api/ingest`.
- The script trims the event before it leaves the machine: paths and commands are cut to about 200 characters and known secret patterns are filtered. File contents and full prompts are never sent.
- A list of excluded projects keeps some repositories out completely.
- Raw events are deleted after 30 days. Only aggregated metrics are kept.

## Consequences

- It works in every project without changing any of them.
- The event format belongs to Claude Code and may change between versions. The inbound adapter must ignore unknown fields, and its tests must use real captured payloads.
- Events sent while the server is unreachable are lost. v1 accepts this.
- Hooks do not include token usage. It will be read from the local transcript, and cost will be shown as an estimate.
- Secret filtering works by patterns, so it reduces the risk but does not remove it.
