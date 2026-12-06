[README](../README.md) · **Install (open)** · [Install (Keycloak)](install-keycloak.md) · [Configuration](configuration.md) · [AI tools](ai-tools.md) · [Operation](operation.md)

# Installation without sign-in (open mode)

Open mode needs nothing but Docker: no identity provider, no accounts. People are kept in the app itself (`Manage people …` in
the user menu), and everybody picks who they are with `I am …`; that name is written to the cards they create or
change.

> [!WARNING]
> In open mode **everybody who can reach the server may read and change everything**, including deleting cards and
> people. Run it only in a trusted network, or put a reverse proxy with basic auth or a VPN in front of it (see
> below).

## Start

You need Docker with the Compose plugin.

```bash
mkdir teamlanes && cd teamlanes
curl -fsSLO https://raw.githubusercontent.com/UnterrainerInformatik/teamlanes/master/docs/examples/docker-compose.yml
printf 'KANBAN_DB_PASSWORD=%s\nKANBAN_DB_ROOT_PASSWORD=%s\n' "$(openssl rand -hex 16)" "$(openssl rand -hex 16)" > .env
docker compose up -d
```

Open `http://localhost:8080`. The first start takes a minute while MariaDB initialises.

![A board with demo data: lane Open and one lane per person](images/board-light.png)

The stack in [examples/docker-compose.yml](examples/docker-compose.yml) has four services:

| Service | Image | Role |
| --- | --- | --- |
| `backend` | `gufalcon/cms-kanban` | REST API, live updates, MCP endpoint |
| `web` | `gufalcon/cms-kanban-web` | the web client (static files behind nginx) |
| `proxy` | `caddy` | one origin on port 8080: `/api`, `/q`, `/mcp` to the backend, everything else to `web` |
| `db` | `mariadb:11.8` | the data, in the volume `db` |

## First steps

1. User menu → `Manage people …` → add the people of your team. Each person gets a lane.
2. User menu → `I am …` → pick yourself (stored in the browser).
3. `+ Card` creates a card in lane `Open`; drag it to a person, or onto `Done` when it is done.
4. `My cards` shows your own cards on your personal board with columns of your choice.
5. A board is just an address: `http://localhost:8080/cms` is the default board (see `KANBAN_DEFAULT_BOARD` below), `http://localhost:8080/workshop`
   opens (and, with the first card, creates) another one.
6. A wall screen opens a board with `?kiosk=1`, for example `http://<host>:8080/cms?kiosk=1`.

![My cards: the personal board with own columns](images/personal-board.png)

## Settings

Change the values in `.env` (or in the compose file) and run `docker compose up -d` again. The most useful ones:

- `KANBAN_DEFAULT_LANGUAGE`: `en` in the example; `de`, `fr`, `it`, `es` or `uk`. Each browser can also pick its
  language in the user menu.
- `KANBAN_DEFAULT_BOARD`: the board that always exists and cannot be deleted, `cms` unless you name another (for
  example `home`); 1 to 32 of `a-z`, `0-9` and `-`.
- `KANBAN_TIME_ZONE`: the day that counts as "today" for due dates.
- `KANBAN_PUBLIC_URL`: the address people use, if not `http://localhost:8080`. The backend uses it for links in
  mails, the `web` service for the help pages and the guide for AI tools (empty there: the address in the browser).
- E-mail notifications: `KANBAN_SMTP_HOST` and friends; in open mode a person needs an e-mail address.

All settings: [configuration.md](configuration.md).

## Protecting it with basic auth

If the server is reachable from outside a trusted network, add a password in front. With the example's Caddy, generate
a hash with `docker compose exec proxy caddy hash-password` and extend the Caddyfile in the compose file:

```
:8080 {
  basic_auth {
    team <hash>
  }
  ...
}
```

Everybody shares that one password; the app still does not know who is who. For real accounts use Keycloak mode.
MCP clients cannot send basic auth, so the AI tools work only without it (or in Keycloak mode).

## Switching to Keycloak later

The same database works in both modes. See [install-keycloak.md](install-keycloak.md#switching-an-existing-installation).
