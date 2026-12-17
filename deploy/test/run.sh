#!/usr/bin/env bash
# Tests the deployment: runs the image given as argument with deploy/compose.yaml and deploy/Caddyfile,
# in a throwaway project that touches nothing else on the machine. Needs docker with compose, curl, jq and uuidgen.
set -u

deploy=$(cd "$(dirname "$0")/.." && pwd)
image=${1:-${IMAGE:-}}
[ -n "$image" ] || { echo "usage: $0 <image>" >&2; exit 2; }
tmp=$(mktemp -d)
failures=0
stream=
proxy_network=agent-office-test-proxy
host=office.perecollet.dev
uuid() { uuidgen | tr "[:upper:]" "[:lower:]"; }
session=$(uuid)

export TEST_IMAGE=$image TEST_CADDYFILE=$tmp/Caddyfile
export AGENT_OFFICE_DB_PASSWORD=test-db-password AGENT_OFFICE_API_KEY=test-api-key

# --env-file /dev/null: a .env next to the compose file never reaches the test.
compose() { docker compose -p agent-office-test --env-file /dev/null -f "$deploy/compose.yaml" -f "$deploy/test/compose.override.yaml" "$@"; }
trap '[ -n "$stream" ] && kill "$stream" 2>/dev/null; compose down -v --remove-orphans >/dev/null 2>&1; rm -rf "$tmp"' EXIT

check() { # description, command...
  local description=$1
  shift
  if "$@" >/dev/null 2>&1; then echo "ok    $description"; else echo "FAIL  $description"; failures=$((failures + 1)); fi
}

# Starts the app, then a Caddy with the real Caddyfile. Its only change is the gateway of the proxy network,
# which stands for 172.19.0.1 of the real proxy-nw: the address the host's own clients come from.
start() {
  compose up -d --wait agent-office || return 1
  local gateway
  gateway=$(docker network inspect "$proxy_network" --format '{{(index .IPAM.Config 0).Gateway}}') || return 1
  { printf '{\n\tlocal_certs\n\tskip_install_trust\n}\n'; sed "s/172\.19\.0\.1/$gateway/g" "$deploy/Caddyfile"; } >"$tmp/Caddyfile"
  grep -q "remote_ip.* $gateway" "$tmp/Caddyfile" || { echo "the remote_ip matcher of the Caddyfile has no 172.19.0.1 to replace" >&2; return 1; }
  compose up -d caddy || return 1
  url=https://$host:$(compose port caddy 443 | sed 's/.*://')
  for _ in $(seq 50); do [ "$(office -o /dev/null -w '%{http_code}' "$url/api/version")" = 200 ] && return 0; sleep 0.2; done
  return 1
}

office() { curl -sk --max-time 10 --resolve "$host:${url##*:}:127.0.0.1" "$@"; }

post_event() { # event_id, event name, optional API key
  jq -n --arg id "$1" --arg name "$2" --arg session "$session" \
    '{event_id: $id, occurred_at: (now | floor | todate | sub("Z$"; ".000Z")), project: "deploy-test", session_id: $session, hook_event_name: $name}' |
    office -o /dev/null -w '%{http_code}' -H 'Content-Type: application/json' ${3:+-H "X-API-Key: $3"} --data @- "$url/api/ingest"
}

status_is() { [ "$("${@:2}")" = "$1" ]; }
requires() { local out; out=$(unset "$1"; compose config 2>&1) && return 1; grep -q "$1" <<<"$out"; }
# Docker ignores ports on an internal network, so the compose file is checked as well as the container.
has_no_ports() { compose config --format json | jq -e --arg s "$1" '.services[$s].ports == null'; }
db_inspect() { docker inspect "$(compose ps -q agent-office-db)"; }
db_has_no_ports() { has_no_ports agent-office-db && db_inspect | jq -e '[.[0].NetworkSettings.Ports[]] | all(. == null)'; }
db_is_internal() {
  db_inspect | jq -e '.[0].NetworkSettings.Networks | keys == ["agent-office-test_agent-office-db"]' &&
    [ "$(docker network inspect agent-office-test_agent-office-db --format '{{.Internal}}')" = true ]
}
no_settings() {
  local env
  env=$(docker image inspect "$image" --format '{{range .Config.Env}}{{println .}}{{end}}') || return 1
  ! grep -qE '^(AGENT_OFFICE_API_KEY|SPRING_DATASOURCE)' <<<"$env"
}
no_env_file() {
  local files
  files=$(docker run --rm --user 0 --entrypoint find "$image" / -xdev -name '.env*') || return 1
  [ -z "$files" ]
}
events() { office "$url/api/sessions/$session/events" | jq length; }

echo "# Image"
check "runs as a user that is not root" test "$(docker run --rm --entrypoint id "$image" -u)" -gt 0
check "has no secrets or database settings of its own" no_settings
check "has no .env file" no_env_file

echo "# Compose"
check "needs the API key" requires AGENT_OFFICE_API_KEY
check "needs the database password" requires AGENT_OFFICE_DB_PASSWORD
check "the app publishes no ports" has_no_ports agent-office

echo "# Start"
if ! start; then
  compose logs --tail 40 >&2
  echo "FAIL  the stack starts"
  exit 1
fi
echo "ok    the stack starts and is healthy"
check "the app runs as a user that is not root" test "$(compose exec -T agent-office id -u)" -gt 0
check "Postgres publishes no ports" db_has_no_ports
check "Postgres is only on an internal network" db_is_internal

echo "# Through Caddy"
check "the page is served" test "$(office "$url/" | grep -c '<div id="app">')" -ge 1
check "/api/version answers 200" status_is 200 office -o /dev/null -w '%{http_code}' "$url/api/version"
check "an address that is not allowed gets 403" bash -c "docker run --rm --network $proxy_network --entrypoint wget caddy:2-alpine \
  --no-check-certificate -S -O /dev/null https://$host/ 2>&1 | grep -q 'HTTP/1.1 403'"
check "ingest without a key answers 401" status_is 401 post_event "$(uuid)" SessionStart
check "ingest with the key answers 202" status_is 202 post_event "$(uuid)" SessionStart test-api-key

echo "# Live stream"
last=$(office "$url/api/sessions/$session/events" | jq '.[-1].sequence')
office -N --max-time 30 "$url/api/sessions/$session/stream?after=$last" >"$tmp/stream.out" &
stream=$!
sleep 2
second=$(uuid)
post_event "$second" UserPromptSubmit test-api-key >/dev/null
# Arriving in 5 seconds rules out a buffer that the 15 second keep-alive would hide.
for _ in $(seq 50); do grep -q "$second" "$tmp/stream.out" && break; sleep 0.1; done
check "an event reaches an open stream in a few seconds" grep -q "$second" "$tmp/stream.out"
kill "$stream" 2>/dev/null
stream=

echo "# Data"
before=$(events)
compose down >/dev/null 2>&1
check "the stack starts again after down" start
check "the events are still there after down and up" test "$(events)" = "$before" -a "$before" -ge 2

echo
if [ "$failures" -gt 0 ]; then echo "$failures checks failed"; exit 1; fi
echo "All checks passed"
