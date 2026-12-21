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
jar=$tmp/cookies

export TEST_IMAGE=$image TEST_CADDYFILE=$tmp/Caddyfile TEST_GITHUB_CADDYFILE=$deploy/test/fake-github.Caddyfile
export AGENT_OFFICE_DB_PASSWORD=test-db-password
export AGENT_OFFICE_GITHUB_CLIENT_ID=test-client-id AGENT_OFFICE_GITHUB_CLIENT_SECRET=test-client-secret
export AGENT_OFFICE_ALLOWED_LOGINS=tester # the user that the fake GitHub returns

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

# The Host header without the port is what Caddy gets in production, and what the callback url is built from.
office() { curl -sk --max-time 10 --resolve "$host:${url##*:}:127.0.0.1" -H "Host: $host" "$@"; }
# The same as office, with the cookie of the login.
member() { office -b "$jar" -c "$jar" "$@"; }

# Logs in through the fake GitHub like a browser: the state comes in the redirect, already encoded.
# The sessions live in memory, so this is needed again after the app restarts.
login() {
  local state
  rm -f "$jar"
  state=$(member -o /dev/null -D - "$url/oauth2/authorization/github" | tr -d '\r' | sed -n 's/^[Ll]ocation: .*[?&]state=\([^&]*\).*/\1/p')
  [ -n "$state" ] && [ "$(member -o /dev/null -D "$tmp/login.headers" -w '%{http_code}' "$url/login/oauth2/code/github?code=fake&state=$state")" = 302 ]
}

# The CSRF token that the page would send back: the XSRF-TOKEN cookie of the jar (Netscape format: name, then value).
# The cookie is not HttpOnly, so its line has no #HttpOnly_ prefix.
csrf_token() { awk '$6 == "XSRF-TOKEN" { print $7 }' "$jar"; }
session_cookie_is_safe() {
  local cookie
  cookie=$(tr -d '\r' <"$tmp/login.headers" | grep -i '^set-cookie: JSESSIONID=')
  [[ "$cookie" == *Secure* && "$cookie" == *HttpOnly* && "$cookie" == *SameSite=Lax* ]]
}

# The address that the app sends to GitHub as the callback.
callback_url() { office -o /dev/null -D - "$url/oauth2/authorization/github" | tr -d '\r' | sed -n 's/^[Ll]ocation: .*[?&]redirect_uri=\([^&]*\).*/\1/p'; }

post_event() { # event_id, event name, optional API key (an unknown one is sent as it is)
  jq -n --arg id "$1" --arg name "$2" --arg session "$session" \
    '{event_id: $id, occurred_at: (now | floor | todate | sub("Z$"; ".000Z")), project: "deploy-test", session_id: $session, hook_event_name: $name}' |
    office -o /dev/null -D "$tmp/ingest.headers" -w '%{http_code}' -H 'Content-Type: application/json' ${3:+-H "X-API-Key: $3"} --data @- "$url/api/ingest"
}

status_is() { [ "$("${@:2}")" = "$1" ]; }
# The keys belong to the users now: the compose file has no static key.
has_no_static_key() { ! compose config 2>&1 | grep -q AGENT_OFFICE_API_KEY; }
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
  ! grep -qE '^(AGENT_OFFICE_(API_KEY|GITHUB|ALLOWED)|SPRING_(DATASOURCE|SECURITY))' <<<"$env"
}
no_env_file() {
  local files
  files=$(docker run --rm --user 0 --entrypoint find "$image" / -xdev -name '.env*') || return 1
  [ -z "$files" ]
}
# Header names are lowercase over HTTP/2 and curl keeps the \r of each line.
header() { # name, curl arguments...
  local name=$1
  shift
  office -o /dev/null -D - "$@" | tr -d '\r' | grep -i "^$name:" | cut -d' ' -f2-
}
etag_of() { header etag "$url$1"; }
is_cached_forever() { [ "$(header cache-control "$url$1")" = "max-age=31536000, public, immutable" ]; }
# A page that is not revalidated by date and answers 304 to its own ETag only.
page_is_revalidated() { # path
  local etag
  etag=$(etag_of "$1")
  [ -n "$etag" ] &&
    [ "$(header cache-control "$url$1")" = no-cache ] &&
    [ -z "$(header last-modified "$url$1")" ] &&
    status_is 200 office -o /dev/null -w '%{http_code}' -H 'If-Modified-Since: Fri, 01 Feb 1980 00:00:00 GMT' "$url$1" &&
    status_is 304 office -o /dev/null -w '%{http_code}' -H "If-None-Match: $etag" "$url$1" &&
    status_is 200 office -o /dev/null -w '%{http_code}' -H 'If-None-Match: "another"' "$url$1"
}
is_missing_and_not_cached() { # path
  status_is 404 office -o /dev/null -w '%{http_code}' "$url$1" && [[ "$(header cache-control "$url$1")" == *no-store* ]]
}
events() { member "$url/api/sessions/$session/events" | jq length; }
# Ingest answers with the headers saved by post_event: a cookie there would mean a session per event.
ingest_sets_no_cookie() { ! grep -qi '^set-cookie' "$tmp/ingest.headers"; }
# Errors of the security of Spring in the log of the app, such as the one of a stream that closes after the logout.
no_security_errors() {
  local logs
  logs=$(compose logs --no-log-prefix agent-office 2>&1) && [ -n "$logs" ] || return 1
  ! grep -qE 'AuthorizationDeniedException|AccessDeniedException' <<<"$logs"
}

echo "# Image"
check "runs as a user that is not root" test "$(docker run --rm --entrypoint id "$image" -u)" -gt 0
check "has no secrets or database settings of its own" no_settings
check "has no .env file" no_env_file

echo "# Compose"
check "has no static API key" has_no_static_key
check "needs the database password" requires AGENT_OFFICE_DB_PASSWORD
check "needs the client id of GitHub" requires AGENT_OFFICE_GITHUB_CLIENT_ID
check "needs the client secret of GitHub" requires AGENT_OFFICE_GITHUB_CLIENT_SECRET
check "needs the allowlist of logins" requires AGENT_OFFICE_ALLOWED_LOGINS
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
asset=$(office "$url/" | grep -o '/assets/[^"]*\.js' | head -n1)
check "the page is revalidated by its content" page_is_revalidated /
check "index.html is revalidated by its content" page_is_revalidated /index.html
check "the page names an asset" bash -c '[ -n "$1" ]' _ "$asset"
check "an asset is kept for a year as immutable" is_cached_forever "$asset"
check "a missing asset answers 404 and is not cached" is_missing_and_not_cached /assets/missing-abc123.js
check "/api/version answers 200" status_is 200 office -o /dev/null -w '%{http_code}' "$url/api/version"
check "an address that is not allowed gets 403" bash -c "docker run --rm --network $proxy_network --entrypoint wget caddy:2-alpine \
  --no-check-certificate -S -O /dev/null https://$host/ 2>&1 | grep -q 'HTTP/1.1 403'"

echo "# Login"
check "the sessions need a login" status_is 401 office -o /dev/null -w '%{http_code}' "$url/api/sessions/$session/events"
check "the callback sent to GitHub is the public one" test "$(callback_url)" = "https://$host/login/oauth2/code/github"
check "the login with GitHub works" login
check "/api/me names the user" test "$(member "$url/api/me" | jq -r .login)" = tester
check "the session cookie is Secure, HttpOnly and SameSite=Lax" session_cookie_is_safe
check "the page has HSTS" test -n "$(header strict-transport-security "$url/")"
check "the API has HSTS" test -n "$(header strict-transport-security "$url/api/version")"
check "the logout without the CSRF token answers 403" status_is 403 member -o /dev/null -w '%{http_code}' -X POST "$url/logout"

echo "# API key"
created=$(member -X POST -H "X-XSRF-TOKEN: $(csrf_token)" "$url/api/keys")
key=$(jq -r .key <<<"$created")
key_id=$(jq -r .id <<<"$created")
check "a key is created through the API" bash -c '[[ "$1" == ao_* ]]' _ "$key"
check "ingest without a key answers 401" status_is 401 post_event "$(uuid)" SessionStart
check "ingest with an unknown key answers 401" status_is 401 post_event "$(uuid)" SessionStart ao_not-a-key-of-any-user-0123456789ABCDEFGHI
check "ingest with the key answers 202" status_is 202 post_event "$(uuid)" SessionStart "$key"
check "ingest with the key sets no cookie" ingest_sets_no_cookie
check "the sessions are served with the login" test "$(events)" -ge 1

echo "# Live stream"
last=$(member "$url/api/sessions/$session/events" | jq '.[-1].sequence')
member -N --max-time 30 "$url/api/sessions/$session/stream?after=$last" >"$tmp/stream.out" &
stream=$!
sleep 2
second=$(uuid)
post_event "$second" UserPromptSubmit "$key" >/dev/null
# Arriving in 5 seconds rules out a buffer that the 15 second keep-alive would hide.
for _ in $(seq 50); do grep -q "$second" "$tmp/stream.out" && break; sleep 0.1; done
check "an event reaches an open stream in a few seconds" grep -q "$second" "$tmp/stream.out"
# The logout before closing the stream is what failed without the async dispatch in the security rules.
check "the logout answers 204" status_is 204 member -o /dev/null -w '%{http_code}' -X POST -H "X-XSRF-TOKEN: $(csrf_token)" "$url/logout"
kill "$stream" 2>/dev/null
stream=
for _ in 1 2 3; do post_event "$(uuid)" UserPromptSubmit "$key" >/dev/null; sleep 0.3; done
check "closing the stream leaves no security errors in the log" no_security_errors

echo "# Data"
login
before=$(events)
compose down >/dev/null 2>&1
check "the stack starts again after down" start
login
check "the events are still there after down and up" test "$(events)" = "$before" -a "$before" -ge 2
check "the key still works after down and up" status_is 202 post_event "$(uuid)" UserPromptSubmit "$key"

echo "# Revoking"
check "revoking the key answers 204" status_is 204 member -o /dev/null -w '%{http_code}' -X DELETE -H "X-XSRF-TOKEN: $(csrf_token)" "$url/api/keys/$key_id"
check "a revoked key gets 401" status_is 401 post_event "$(uuid)" UserPromptSubmit "$key"

echo
if [ "$failures" -gt 0 ]; then echo "$failures checks failed"; exit 1; fi
echo "All checks passed"
