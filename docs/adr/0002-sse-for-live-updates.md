# 0002. Server-Sent Events for live updates

Date: 2026-12-15 · Status: accepted

## Context

The browser must show changes as they happen. Data only flows from the server to the browser: approving permissions from the panel is out of scope for v1. Connections will drop, for example when a laptop sleeps, and updates must not be lost.

## Decision

Use Server-Sent Events, behind the `LiveUpdates` port. The browser loads a snapshot first and then subscribes to the stream of one session.

Alternatives considered:

- **WebSockets**: bidirectional, which is not needed, and reconnection and resuming would have to be written by hand.
- **Polling**: simpler, but it is either slow to show changes or wasteful.

## Consequences

- It is plain HTTP, so it uses the same authentication and reverse proxy as the rest of the API.
- `EventSource` reconnects by itself and sends `Last-Event-ID`. The server must give each event an id and be able to replay the ones missed.
- The server keeps a registry of open connections, separated by user and session.
- If the panel ever needs to send frequent messages to the server, this decision should be reviewed. Occasional actions can use normal requests.
