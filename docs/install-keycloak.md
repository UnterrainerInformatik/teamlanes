[README](../README.md) · [Install (open)](install-open.md) · **Install (Keycloak)** · [Configuration](configuration.md) · [AI tools](ai-tools.md) · [Operation](operation.md)

# Installation with Keycloak

In Keycloak mode everybody signs in, the server knows who did what, and **every user of the realm is a person with a
lane**: there is no separate people list to maintain. Administrators hold a client role. LLM tools sign in with the
same accounts (OAuth with PKCE). The technical details are in [authentication.md](authentication.md).

You need a Keycloak (tested with version 25) with a realm whose users are your team, and the stack from
[install-open.md](install-open.md) running behind HTTPS (see [operation.md](operation.md#reverse-proxy)).

## 1. Import the clients

[examples/keycloak-clients.json](examples/keycloak-clients.json) defines everything the server needs. Replace
`https://kanban.example.com/*` in it with the address of your installation, then in the Keycloak admin console:
your realm → `Realm settings` → `Action` → `Partial import` → the file → `Import`. Existing resources are skipped.

| Client | Type | Used by |
| --- | --- | --- |
| `cms-kanban` | public, standard flow with PKCE, offline tokens | the web client, wall screens, MCP clients |
| `cms-kanban-backend` | confidential, service account only | the server's lane sync (reads the realm's users) |
| `cms-kanban-m365` | confidential, standard flow with PKCE | only for Microsoft 365 Copilot agents; delete it if you do not need it |

The import also creates the client role `admin` of `cms-kanban` and gives the service account of
`cms-kanban-backend` the `realm-management` roles `view-users`, `query-users`, `view-clients` and `query-clients`.
If the lane sync later fails with `403`, check these roles and that `Full scope allowed` is on for
`cms-kanban-backend` ([authentication.md](authentication.md#service-account-roles-check-after-the-import)).

The redirect URIs of `cms-kanban` include `http://localhost:8080/*` for development and the callback addresses of
Claude, VS Code and ChatGPT for the AI tools; remove what you do not use.

## 2. Copy the backend secret

`Clients` → `cms-kanban-backend` → `Credentials` → `Client secret`: put it into `.env` as
`KANBAN_KEYCLOAK_CLIENT_SECRET`.

## 3. Configure the stack

In the compose file from [install-open.md](install-open.md), set the backend's environment:

```yaml
  backend:
    environment:
      - KANBAN_AUTH_MODE=keycloak
      - KANBAN_DB_HOST=db
      - KANBAN_DB_PASSWORD=${KANBAN_DB_PASSWORD:?missing in .env}
      - KANBAN_OIDC_URL=https://auth.example.com/realms/myrealm
      - KANBAN_KEYCLOAK_URL=https://auth.example.com
      - KANBAN_KEYCLOAK_REALM=myrealm
      - KANBAN_KEYCLOAK_CLIENT_SECRET=${KANBAN_KEYCLOAK_CLIENT_SECRET:?missing in .env}
      - KANBAN_MCP_RESOURCE_URL=https://kanban.example.com/mcp
      - KANBAN_PUBLIC_URL=https://kanban.example.com
      - KANBAN_MERGE_DOMAINS=example.com
  web:
    environment:
      - KANBAN_AUTH_ORIGIN=https://auth.example.com
      - KANBAN_PUBLIC_URL=https://kanban.example.com
```

`KANBAN_AUTH_ORIGIN` lets the browser talk to Keycloak (Content-Security-Policy); `KANBAN_PUBLIC_URL` of `web` is the
address the help pages and the guide for AI tools name. Set `KANBAN_MERGE_DOMAINS` to your
own mail domains, or to a domain nobody uses to switch merging off: the default names the original installation's
domains. All settings: [configuration.md](configuration.md).

Then `docker compose up -d`. The backend reads the realm's users at start and every 10 minutes; the board shows a
person's lane as soon as it holds a card, and the person picker lists everybody.

## 4. Name administrators

Administrators may set the dates of the seasonal decoration and send a test mail. `Clients` → `cms-kanban` → `Roles` →
`admin` → `Users in role`, or per person: `Users` → the user → `Role mapping` → `Assign role` → filter by clients →
`cms-kanban` `admin`. Groups work the same way. The role counts from the next sign-in.

## 5. Check

- `https://kanban.example.com/api/access` answers `{"mode":"keycloak", "oidcUrl": …}`.
- Opening the board redirects to the Keycloak login and back.
- `GET /api/me` (in the browser's developer tools, or with a token) names you and says `"admin": true` for an
  administrator.

## Switching an existing installation

The database works in both modes; only `KANBAN_AUTH_MODE` and the Keycloak variables change.

- **Open → Keycloak:** the first lane sync creates a lane for every realm user. People that were kept in the app
  become inactive; their open cards stay in their lanes until they are done or moved to the realm user's lane.
- **Keycloak → open:** realm users' lanes become ordinary people, who can then be renamed and removed in the app.

Details: [authentication.md](authentication.md#switching-modes-on-an-existing-database).
