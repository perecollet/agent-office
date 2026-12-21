# Deployment

agent-office runs as two containers (the app and Postgres) behind the Caddy of the homelab. CI publishes `ghcr.io/perecollet/agent-office`, a public package that needs no token to pull, with two tags: `latest` and the full commit sha. Nothing is published on the host: Caddy is the only way in, at `https://office.perecollet.dev`, and only from the LAN and WireGuard.

Run the `docker compose` commands from this directory, or `include` `deploy/compose.yaml` from the compose file of the homelab. Pick one and keep it: the project name is part of the volume name, so switching later starts with an empty database.

## First deployment

Needs Docker with Compose, the external network `proxy-nw` and a Caddy container called `caddy` on it. Always name the service (`agent-office`) in `docker compose` commands: with `include`, a bare `pull` or `up` would act on the whole homelab. The database starts through `depends_on`.

1. Create the OAuth app of GitHub for this deployment (see [Login with GitHub](#login-with-github)) and the settings:

   ```bash
   cp .env.example .env && chmod 600 .env
   openssl rand -hex 32   # once for the database password and once for the API key, then edit .env
   ```

   Also set the client id and the client secret of the OAuth app, and the allowlist: only the GitHub login of the owner of the data that exists now.

2. Start it: `docker compose up -d --wait agent-office`. It does not start without the password, the key, the client id and secret, and the allowlist.
3. Point `office.perecollet.dev` at the NucBox in the DNS of the LAN. Do not create a public record. WireGuard clients must resolve it too, so they have to use the DNS of the LAN.
4. Add the site block to the Caddyfile of the homelab and reload. Run this from the root of the homelab repository, with this repository cloned inside it as `agent-office/`. The file is mounted as a single file, so **append with `cat`**: an editor that replaces the file leaves the container with the old one, and then it must be restarted (`docker restart caddy`).

   ```bash
   cat agent-office/deploy/Caddyfile >> caddy/Caddyfile
   docker exec caddy caddy validate --config /etc/caddy/Caddyfile
   docker exec caddy caddy reload --config /etc/caddy/Caddyfile
   ```

Do not add `office.perecollet.dev` to the `:2080` listener of Caddy or to the hostnames of the Cloudflare Tunnel. The service is still not ready to be opened to the internet: it has no login page yet, and every allowed user sees the same sessions.

## Login with GitHub

The browser logs in with a GitHub OAuth app and keeps a normal server session. The hook keeps using its API key.

1. In GitHub, go to Settings, Developer settings, OAuth Apps, New OAuth App, and create one for the deployment:
   - Homepage URL: `https://office.perecollet.dev`
   - Authorization callback URL: `https://office.perecollet.dev/login/oauth2/code/github`
2. Generate a client secret, and put it and the client id in `.env` as `AGENT_OFFICE_GITHUB_CLIENT_ID` and `AGENT_OFFICE_GITHUB_CLIENT_SECRET`. GitHub shows the secret once.
3. Put the allowlist in `AGENT_OFFICE_ALLOWED_LOGINS`, GitHub logins separated by commas and compared ignoring case.
   - **For the first login, only the owner of the data that exists now.** The first user who logs in keeps everything recorded so far, and the events that arrive until then.
   - Keep a single login for now. Every allowed user sees the same sessions until each one sees only their own.
   - The list goes by name. If someone changes their login on GitHub, another person can register the old name and get in: update the list when that happens.
4. There is no login page yet. Open `https://office.perecollet.dev/oauth2/authorization/github` by hand. After the login the page opens, and `/?login=denied` or `/?login=failed` come back if the user is not on the allowlist or the login failed.
5. A login expires after 7 days without use, and restarting the server closes every session: log in again.

For local development create a second OAuth app with the callback `http://localhost:8080/login/oauth2/code/github`, and run the backend with its values:

```bash
AGENT_OFFICE_GITHUB_CLIENT_ID=... AGENT_OFFICE_GITHUB_CLIENT_SECRET=... AGENT_OFFICE_ALLOWED_LOGINS=<your login> ./mvnw spring-boot:run   # from backend/
```

Without them the backend starts anyway and the login fails.

## Check it

- Open `https://office.perecollet.dev` from a laptop on the LAN and again over WireGuard. Both show the page.
- From outside those networks it answers `403` (or does not resolve).
- If the host ever gets a public IPv6 address, repeat the `403` check over IPv6: Docker hands those connections over with the gateway address, which is allowed.
- If WireGuard gets `403`: its clients reach Caddy through the Docker proxy of the host and show up with the gateway of `proxy-nw`, which is `172.19.0.1` in the Caddyfile. If `proxy-nw` is recreated the address can change. See it with `docker network inspect proxy-nw --format '{{(index .IPAM.Config 0).Gateway}}'`, change it in the `@allowed` line and reload.

## Try a branch before merging

GHCR only has the images of `main`, so build one and name it with a tag of your own. It needs the `.env` of step 1 and, to see it in the browser, the DNS and Caddy steps:

```bash
docker build -t ghcr.io/perecollet/agent-office:pr-17 .          # from the root of the repository
AGENT_OFFICE_TAG=pr-17 docker compose up -d --wait agent-office  # from deploy/
```

## Update

The backup goes outside the repository, which is public.

```bash
docker inspect --format '{{index .Config.Labels "org.opencontainers.image.revision"}}' "$(docker compose ps -q agent-office)"  # note it, to roll back
(umask 077; docker compose exec -T agent-office-db pg_dump -U agentoffice -Fc agentoffice > ~/agent-office-$(date +%F).dump)
docker compose pull agent-office
docker compose up -d --wait agent-office
```

A browser that opened the page before the fix for issue #31 may keep showing the old version. It needs one hard reload (Ctrl+Shift+R, or Cmd+Shift+R on a Mac). After that it picks up every update by itself.

The first update with the login needs the three new settings in `.env` before `up`, or compose refuses to start: follow [Login with GitHub](#login-with-github). Everyone is logged out when the app restarts.

## Roll back

Set `AGENT_OFFICE_TAG=<full commit sha>` in `.env` and run `docker compose up -d --wait agent-office`. Flyway migrations are not undone, so the old version runs on the new schema. If it does not start, restore the backup taken before the update. The database is recreated, so that the schema and the Flyway history go back together:

```bash
docker compose stop agent-office
docker compose exec -T agent-office-db dropdb -U agentoffice --force agentoffice
docker compose exec -T agent-office-db createdb -U agentoffice agentoffice
docker compose exec -T agent-office-db pg_restore -U agentoffice -d agentoffice --no-owner < ~/agent-office-<date of the backup>.dump
docker compose up -d --wait agent-office
```

## Database

- Postgres reads `AGENT_OFFICE_DB_PASSWORD` only when it creates the volume. Changing it later does not change the database: use `ALTER USER` as well.
- The data lives in the volume `agent-office-db`. **`docker compose down -v` deletes it.** `docker compose down` does not. With `include`, both stop the whole homelab: use `docker compose rm -sf agent-office agent-office-db` to remove only these.

## Point the hook at it

In the `env` block of `~/.claude/settings.json`, as described in [hooks/README.md](../hooks/README.md):

```json
"AGENT_OFFICE_URL": "https://office.perecollet.dev/api/ingest",
"AGENT_OFFICE_API_KEY": "<the same key as in .env>"
```

## Tests

`deploy/test/run.sh <image>` runs the image with this compose file and Caddyfile in a throwaway project, with its own networks, a Caddy of its own and a second one that answers the two endpoints of GitHub that the login uses. Needs Docker, `curl`, `jq` and `uuidgen`. CI runs it on every pull request and before each publish.
