[README](../README.md) · [Install (open)](install-open.md) · [Install (Keycloak)](install-keycloak.md) · [Configuration](configuration.md) · [AI tools](ai-tools.md) · **Operation**

# Operation

How to run an installation: the stack, the reverse proxy, backups, upgrades and rollbacks. The example stack is
[examples/docker-compose.yml](examples/docker-compose.yml) (see [install-open.md](install-open.md)).

## The stack

| Service | Image | Port | Notes |
| --- | --- | --- | --- |
| `backend` | `gufalcon/cms-kanban:<version>` | 8081 | Quarkus, REST API, event stream, MCP; health at `/q/health/ready` |
| `web` | `gufalcon/cms-kanban-web:<version>` | 8080 | nginx with the static web client; setting `KANBAN_AUTH_ORIGIN` only |
| `db` | `mariadb:11.8` | 3306 | `utf8mb4`; only the backend needs to reach it |

Images are tagged `:latest` and with their version (`:1.2.3`); backend and web client of one release carry the same
version. To build them yourself: `./mvnw package && docker build -t cms-kanban .` in the repository root, and
`./gradlew :composeApp:wasmJsBrowserDistribution && docker build -t cms-kanban-web .` in `client/`.

The backend creates and extends the schema itself at start (Hibernate `update`): new tables and columns appear, but
existing columns are never changed or dropped. Should a release need a manual statement, its release notes say so.

## Reverse proxy

Browser, API and MCP share one origin, so there is no CORS. Route by path on one host name:

| Path | Target |
| --- | --- |
| `/api`, `/api/*`, `/q/*`, `/mcp`, `/mcp/*`, `/.well-known/oauth-protected-resource*` | `backend:8081` |
| everything else | `web:8080` |

- **Live updates** use server-sent events (`/api/board/events`, `text/event-stream`). The proxy must not buffer or
  compress them and must allow a connection to stay open for more than 100 seconds; the server sends a keepalive every
  25 seconds (see [live-updates.md](live-updates.md)). Caddy: `flush_interval -1`; nginx: `proxy_buffering off` and
  `proxy_read_timeout 300s`; Traefik streams by default.
- **HTTPS** is required for Keycloak mode (the sign-in redirects and offline tokens) and for hosted AI tools.
- With Traefik, give the backend router an explicit higher priority than the catch-all web router, for example
  ``Host(`kanban.example.com`) && (PathPrefix(`/api`) || PathPrefix(`/q`) || PathPrefix(`/mcp`) ||
  PathPrefix(`/.well-known/oauth-protected-resource`))`` with priority 100 and ``Host(`kanban.example.com`)`` with
  priority 1.

## Backup

Dump the database regularly and before every upgrade:

```bash
set -a; . ./.env; set +a
docker compose exec -T -e MYSQL_PWD="$KANBAN_DB_ROOT_PASSWORD" db \
  mariadb-dump -uroot --single-transaction --databases kanban | gzip > "kanban-$(date -u +%Y%m%dT%H%M%SZ).sql.gz"
```

Keep a few of them, and a copy off the host.

## Restore

```bash
set -a; . ./.env; set +a
docker compose stop backend
gunzip -c kanban-20261118T101500Z.sql.gz \
  | docker compose exec -T -e MYSQL_PWD="$KANBAN_DB_ROOT_PASSWORD" db mariadb -uroot
docker compose start backend
```

The dump contains `CREATE DATABASE` and `DROP TABLE` statements for database `kanban`, so it replaces the tables.

## Upgrade

1. Take a backup (above).
2. `docker compose pull && docker compose up -d`.
3. Check `https://<host>/q/health/ready` (`{"status":"UP",…}`) and `https://<host>/version.json`.

Wall screens in kiosk mode reload by themselves within a minute when the web client changed.

## Rollback to a version

1. In the compose file replace `:latest` of `backend` and `web` with the previous version tag, for example
   `gufalcon/cms-kanban:1.0.7` and `gufalcon/cms-kanban-web:1.0.7`.
2. If the bad version changed the schema, restore the dump taken right before it.
3. `docker compose up -d`.

## Checks

```bash
curl -s https://<host>/q/health/ready                         # {"status":"UP",...}
curl -s https://<host>/api/access                             # mode, realm, client id, default language
curl -s https://<host>/.well-known/oauth-protected-resource   # Keycloak mode: backend JSON, not the web client
curl -s https://<host>/version.json                           # {"version":"…"}, new after a client change
docker compose logs --tail 50 backend
```
