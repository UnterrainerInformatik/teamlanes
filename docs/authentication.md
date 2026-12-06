# Authentication

cms-kanban runs in one of two access modes, chosen at start with `KANBAN_AUTH_MODE` (one image for both):

| Mode | `KANBAN_AUTH_MODE` | Who may do what | Needs |
| --- | --- | --- | --- |
| Keycloak (default) | `keycloak` | every signed-in user of the realm may do everything | a Keycloak realm, the clients below |
| Open | `open` | everybody who can reach the server may do everything, without sign-in | nothing but MariaDB |

Any other value fails the start with Quarkus's message naming the allowed values. A production installation
should set `keycloak` explicitly, so a later change of the default cannot open its board. Clients learn the
mode from [`GET /api/access`](#get-apiaccess-what-a-client-needs-first).

Most of this document is about Keycloak mode. Open mode is described in [Open mode](#open-mode).

## Keycloak mode

cms-kanban signs people in through a Keycloak realm (tested with Keycloak 25; the original installation's realm
federates LDAP and brokers the login to Entra ID). The backend keeps no sessions; it only checks
bearer tokens.

```mermaid
flowchart LR
    subgraph Clients
        web["Web client / wall screen<br/>(cms-kanban, public, PKCE)"]
        llm["LLM tools, httpyac<br/>(cms-kanban, public, PKCE)"]
    end
    kc["Keycloak realm elite"]
    entra["Entra ID"]
    be["cms-kanban backend"]
    web -- "login (browser)" --> kc
    llm -- "login (browser)" --> kc
    kc -- "redirect" --> entra
    web -- "Bearer access token" --> be
    llm -- "Bearer access token" --> be
    be -- "JWKS: check signature" --> kc
    be -- "client credentials<br/>(cms-kanban-backend)<br/>list users" --> kc
```

### What the backend checks

- Every path under `/api` (including the event stream) and the MCP endpoint `/mcp` need
  `Authorization: Bearer <access token>`. MCP clients are token consumers like the web client; see [mcp.md](mcp.md).
- The token is checked locally against the realm's keys: signature, issuer, expiry, and audience `cms-kanban`.
  Anything else is `401`.
- `/api/access`, `/q/health/live`, `/q/health/ready`, `/q/openapi` and the OAuth protected resource metadata
  (`/.well-known/oauth-protected-resource`, also with the suffix `/mcp`) are open. A `401` on `/mcp` carries
  `WWW-Authenticate: Bearer resource_metadata="…"`, which points MCP clients to Keycloak.
- Every signed-in user may do everything: read the board, create, edit, move, finish, reopen and delete any card.
  No role is needed, except for the administration tasks (setting season extra dates, sending a test mail), which
  need the client role `admin` of `cms-kanban`; see [Administrators](#administrators-the-client-role-admin). A board
  protected by a role is the other exception: only holders of the role see it; see
  [Protected boards](#protected-boards-client-roles-per-board).
- The caller's `preferred_username`, `name` and `email` become `createdBy`, `createdByName`, `updatedBy` and `doneBy`.
  `GET /api/me` shows what the server read from the token.
- The header `X-Kanban-Person` is ignored; only the token names the caller.
- Tokens in the query string are not accepted, so they never land in access logs.

User names in realm `elite` are e-mail addresses (`georg.huber@cms-building.at`). They are used as they are.

### Keycloak clients: the partial import

A partial import file with the clients below is applied once in the realm under `Realm settings` → `Action` →
`Partial import` (existing resources are skipped); [examples/keycloak-clients.json](examples/keycloak-clients.json) is
a copy for any installation (step by step: [install-keycloak.md](install-keycloak.md)). Realm `elite` got it on
2026-11-18.

| Client | Type | Used by | Notes |
| --- | --- | --- | --- |
| `cms-kanban` | public, standard flow, PKCE `S256` | web client, wall screen, MCP clients, httpyac | audience mapper (`aud: cms-kanban`), `offline_access` default scope, access tokens 5 min |
| `cms-kanban-backend` | confidential, service account only | the backend's lane sync | `realm-management` roles `view-users`, `query-users`, `view-clients`, `query-clients`; full scope allowed |
| `cms-kanban-m365` | confidential, standard flow, PKCE `S256` | Microsoft 365 Copilot agents (Teams Developer Portal) | like `cms-kanban` (audience mapper, `offline_access`, 5 min), but with a secret, which the portal requires; only redirect URI `https://teams.microsoft.com/api/platform/v1.0/oAuthRedirect`; see [mcp.md](mcp.md#setup-microsoft-365-copilot-teams-developer-portal) |

Redirect URIs of `cms-kanban`: `http://localhost:8080/*` (Compose web dev server), `http://localhost:3000/callback/*`
(httpyac), `https://kanban.example.com/*`, and for MCP clients (see [mcp.md](mcp.md)) `http://localhost:33418/*`
(Claude Code with `--callback-port 33418`), `http://127.0.0.1:33418/*` and `https://vscode.dev/redirect` (VS Code),
and for the hosted chat apps, which run the OAuth flow from the vendor's servers,
`https://claude.ai/api/mcp/auth_callback` and `https://claude.com/api/mcp/auth_callback` (Claude app, custom
connector) and `https://chatgpt.com/connector_platform_oauth_redirect` (ChatGPT connector), each exact without
wildcard. The live realm got the MCP redirect URIs, including the three
hosted-app URIs, by hand on 2026-11-19 (`Clients` → `cms-kanban` → `Settings` → `Valid redirect URIs`; the import
skips existing clients).

`cms-kanban-m365` was added to the file on 2026-11-24. The live realm gets it by a new partial import of the
file (existing clients are skipped) or by hand. Its secret is not stored in the repository: Keycloak generates it,
and it is copied from `Clients` → `cms-kanban-m365` → `Credentials` straight into the Teams Developer Portal.

The client role `kanban-lane` of `cms-kanban` is imported but not read; see below.

#### Administrators: the client role `admin`

Administrators hold the client role `admin` of `cms-kanban`. The server reads it from the access token claim
`resource_access.cms-kanban.roles` (the client is set by `kanban.role-client`, default `cms-kanban`). A realm role
named `admin` does not count, nor does a role `admin` of another client: the realm `elite` is shared with other
companies and applications. Only administrators may set season extra dates (`PUT /api/seasons/{id}/extra-dates`,
MCP `set_season_extra_dates`), send a test mail (`POST /api/admin/test-mail`) and reload people and role holders
from Keycloak at once (`POST /api/lanes/sync`); everyone else gets `403`
`Only administrators may do this.`. `GET /api/me` answers `admin` `true` or `false`; the web client shows the menu
section `Verwaltung` only for `true`. In open mode there are no roles and every caller counts as administrator.

The role is in the partial import (added on 2026-12-04). The live realm gets it by hand, because the import skips
existing clients:

1. `Clients` → `cms-kanban` → `Roles` → `Create role`, name `admin`, save.
2. Give it to a person: `Users` → the user → `Role mapping` → `Assign role` → filter by clients →
   `cms-kanban` `admin`. For a group: `Groups` → the group → `Role mapping` → the same; every member gets it.

Tokens carry the role from the next sign-in or token refresh on (access tokens live 5 minutes). Tokens of
`cms-kanban-m365` carry the `cms-kanban` client roles too, because that client has `Full scope allowed`. Check a
token:

```bash
echo "$TOKEN" | cut -d. -f2 | tr '_-' '/+' | base64 -d 2>/dev/null | jq .resource_access   # cms-kanban.roles lists admin
```

Until somebody holds the role, nobody can change season dates in Keycloak mode.

#### Protected boards: client roles per board

A board can be protected by one client role of `cms-kanban` (the client of `kanban.role-client`). Only people whose
token lists the role see the board and its cards; for everybody else it does not exist (`404`, left out of every
list, count and stream). The server stores only the board name and the role name (table `board_access`); who holds
the role is decided in Keycloak. Role names: 1 to 64 characters of `a-z`, `0-9`, `-`, `_`, `.`. Details of the
behaviour: [rest-api.md](rest-api.md#protected-boards).

```mermaid
sequenceDiagram
    actor Admin as Keycloak administrator
    actor User as Holder of the role
    participant KC as Keycloak (realm elite)
    participant API as cms-kanban
    Admin->>KC: cms-kanban → Roles → Create role "accounting"
    Admin->>KC: assign the role to users or to a group
    User->>KC: sign in / refresh token
    KC-->>User: access token, resource_access.cms-kanban.roles = [accounting]
    User->>API: GET /api/me
    API-->>User: boardRoles ["accounting"]
    User->>API: PUT /api/boards/accounting/access {"role": "accounting"}
    API->>KC: holders of the role (admin API, service account)
    API-->>User: 200 {role, members}
```

Steps for a new protected board:

1. Create the role: `Clients` → `cms-kanban` → `Roles` → `Create role`, name e.g. `accounting`, save.
2. Give it to people: `Users` → the user → `Role mapping` → `Assign role` → filter by clients → `cms-kanban`
   `accounting`. Or to a group: `Groups` → the group → `Role mapping` → the same; members of the group and of its
   subgroups hold it. Composite roles are not expanded by the server's member list (they still count in tokens).
3. The holder signs in again (or waits for the next token refresh; access tokens live 5 minutes) and checks
   `GET /api/me`: `boardRoles` must list the role.
4. The holder opens the board in the web client (`Board öffnen` on `/`, any new name starts an empty board), clicks
   the open lock right after the board name in the header and chooses the role (or `PUT /api/boards/{name}/access`,
   MCP `set_board_access`). The dialog offers only roles the caller holds, so nobody can lock themselves out; the
   server refuses any other role. Locking stores a board that was not stored yet.
5. A board that already has cards can be locked too. Its cards keep their assignees; a card assigned to someone
   without the role disappears for that person (board, own lane, personal board, MCP) until a holder reassigns it in
   that person's lane, which holders still see. The dialog warns about this when the board has open cards. A holder
   changes the role or unlocks the board (`Alle`) with the closed lock in the same place.

The server reads the holders of each protected board's role through the admin API (users of the role, members of
groups that have it with their subgroups, a secondary account counting for its person), refreshed with every lane
sync (every 10 minutes) and when a role is set. An administrator who has just changed a role or group in Keycloak
reloads at once with `Personen und Rollen neu laden` in the user menu (`POST /api/lanes/sync`). The server uses the holders only to restrict assignees and the person picker; what a caller may see
always comes from the caller's own token. The service account needs `view-clients` (listing the holders of a client
role) and `query-groups` (subgroups of a group with the role) next to `view-users` and `query-users`; all are in the
partial import. Checked against Keycloak 25 on 2026-12-05.

Hosted chat apps: tokens of `cms-kanban-m365` carry the `cms-kanban` client roles only while that client has
`Full scope allowed`. Check with `GET /api/me` from the chat app (`boardRoles`) when a protected board seems missing
there.

In open mode nobody holds a role: protection cannot be set (`409`), and boards protected in Keycloak mode are hidden
from everybody until Keycloak mode is back.

#### Backend secret

Keycloak generates the secret of `cms-kanban-backend` on import. Copy it from `Clients` → `cms-kanban-backend` →
`Credentials` → `Client secret` into:

- `.env` as `KANBAN_KEYCLOAK_CLIENT_SECRET` for local runs,
- the server's environment (`.env` of the Docker Compose stack, see [operation.md](operation.md)).

#### Service account roles: check after the import

The lane sync needs the service account to read users. If `POST /api/lanes/sync` answers `503` and the log shows
`403` from `/admin/realms/elite/users`, check both of these in realm `elite`:

1. `Clients` → `cms-kanban-backend` → `Service account roles` → `Assign role` → filter by clients →
   `realm-management`: `view-users`, `query-users`, `view-clients`, `query-clients`, `query-groups` (`view-clients`
   and `query-groups` read the holders of the roles that protect boards).
2. `Clients` → `cms-kanban-backend` → `Client scopes` → `cms-kanban-backend-dedicated` → `Scope` →
   `Full scope allowed` on. The admin API looks only at the roles inside the token; with full scope off and no scope
   mapping the token carries none. (The first import had this off; the file is fixed since.)

Check from a shell:

```bash
set -a; . ./.env; set +a
TOKEN=$(curl -s "$KANBAN_KEYCLOAK_URL/realms/$KANBAN_KEYCLOAK_REALM/protocol/openid-connect/token" \
  -d grant_type=client_credentials -d client_id="$KANBAN_KEYCLOAK_CLIENT_ID" \
  --data-urlencode client_secret="$KANBAN_KEYCLOAK_CLIENT_SECRET" | jq -r .access_token)
echo "$TOKEN" | cut -d. -f2 | tr '_-' '/+' | base64 -d 2>/dev/null | jq .resource_access   # must list realm-management
curl -s -o /dev/null -w '%{http_code}\n' -H "Authorization: Bearer $TOKEN" \
  "$KANBAN_KEYCLOAK_URL/admin/realms/$KANBAN_KEYCLOAK_REALM/users?max=1"                    # must be 200
```

### Every realm user is a lane

The backend reads all users of the realm (service accounts excluded) at start-up, every 10 minutes and on
`POST /api/lanes/sync` (administrators only; the web client's `Personen und Rollen neu laden`), and keeps one lane per user, matched by Keycloak user id, so a renamed user keeps their cards.
A disabled or deleted user's lane becomes inactive. The board shows only lanes that hold open cards, so nobody has to
maintain a role. The people endpoints of open mode (`/api/people`, MCP `add_person` …) answer `409` in this mode:
people are added, renamed and removed in the realm. A static filter (stored in the database, managed over REST) is a possible later change should the
realm grow too large for name mapping.

### Logging in: Entra ID and the authorization code flow

The realm's browser flow forwards straight to Entra ID. Users who sign in that way have no Keycloak password, so the
password grant does not work for them. Every client uses the authorization code flow with PKCE:

- the web client in the browser,
- httpyac (`httpyac.config-template.cjs`, `oauth2_usePkce`), which opens the browser once and caches the token,
- MCP clients (Claude Code, VS Code Copilot), which open the browser once with a loopback redirect on port 33418
  and keep the offline token (see [mcp.md](mcp.md)).
- the hosted chat apps (Claude app, ChatGPT), which open the sign-in in the user's browser, receive the code on the
  vendor's callback and keep the offline token in the vendor's cloud (see [mcp.md](mcp.md)).

After the Entra ID login Keycloak issues its own tokens; refreshing them never involves Entra ID again.

### Offline tokens: the wall screen runs for weeks

A normal refresh token dies with the SSO session (`SSO Session Idle`, default 30 minutes; `SSO Session Max`, default
10 hours), which a wall screen would hit every night. `cms-kanban` has `offline_access` as a default scope, so the
refresh token it gets is an **offline token**, bound to an offline session instead:

- It expires only after `Offline Session Idle` without use: 365 days on the client
  (`client.offline.session.idle.timeout=31536000`, `Clients` → `cms-kanban` → `Advanced` → `Client Offline Session
  Idle`), but **capped by the realm's** `Realm settings` → `Sessions` → `Offline Session Idle` (Keycloak default
  30 days). On the live realm `elite` both are set to 365 days since 2026-11-19, so web client, wall screen and MCP
  clients need a new sign-in only after a year without use. The realm value applies to every client of the realm
  that requests `offline_access`.
- It has no maximum lifetime (`client.offline.session.max.lifespan=0`) as long as the realm's
  `Offline Session Max Limited` stays off (default). If it is switched on, `Offline Session Max` caps the lifetime.
- Two weeks with the screen off are covered by either cap.
- Access tokens stay at 5 minutes; the client refreshes them and reconnects the event stream
  (see [live-updates.md](live-updates.md)).

The trade-off: an offline token in browser storage is a long-lived credential.

#### Revoking an offline token

- **The user:** `https://auth.example.com/realms/myrealm/account` → `Applications` → `cms-kanban` →
  `Remove access`.
- **An admin:** `Users` → the user → `Sessions` (offline sessions are listed there) → `Sign out`, or
  `Clients` → `cms-kanban` → `Sessions` for all of them. `Revocation` → `Not before` → `Set to now` on the client
  invalidates every token issued before.

A revoked offline token fails on the next refresh; the wall screen then needs a new login.

## Open mode

`KANBAN_AUTH_MODE=open` is for a small team in a trusted network that wants a wall board without an identity server.

> **Warning:** in open mode the server checks nothing. Everybody who can reach it may read and change every board,
> add and remove people, and act in anybody's name. Never expose an open installation to the internet. If it must be
> reachable from outside, put a reverse proxy with its own protection (basic auth, VPN) in front of it, or use
> Keycloak mode. The server logs this warning at every start, and the OpenAPI text of `GET /api/access` repeats it.

What changes against Keycloak mode:

- **No token:** `/api` and `/mcp` accept every request; an `Authorization` header is ignored. The event stream is
  never closed for token reasons.
- **No Keycloak:** at start-up `OpenModeConfigSourceFactory` switches quarkus-oidc off (`tenant-enabled=false`), turns
  the HTTP permission of `/api` and `/mcp` into `permit`, disables proactive authentication and the OAuth protected
  resource metadata (both `/.well-known/oauth-protected-resource` documents answer `404`). The lane sync, the
  start-up sync and the merging of accounts across mail domains do not run; `POST /api/lanes/sync` answers `409`. No
  `KANBAN_OIDC_*` or `KANBAN_KEYCLOAK_*` variable is read, and the admin client never connects.
- **People are managed in the app:** `POST /api/people`, `PATCH /api/people/{username}` and
  `DELETE /api/people/{username}` (see [rest-api.md](rest-api.md#people-in-open-mode)), the MCP tools `add_person`,
  `rename_person`, `remove_person` (see [mcp.md](mcp.md)) and the web client's `Personen verwalten …` dialog. Each
  person is a person lane like a realm user's; the user name is derived once from the display name (`anna-berger`).

### The caller: `X-Kanban-Person`

A request may name the person it acts for in the header `X-Kanban-Person: <username>` (a `username` from
`GET /api/lanes`). Nothing is verified; the header only personalises:

| Header | Caller | `createdBy` / `updatedBy` / `doneBy` | Own lane in the view | Read marks |
| --- | --- | --- | --- | --- |
| an active person (a merged lane counts as its main lane) | that person | the person | yes | the person's |
| absent, unknown or a removed person | anonymous | empty (`null`) | no | none: `unread` always `false`, `POST …/read` records nothing |

`GET /api/me` shows the result: the person's `username`, `displayName` and `email` with empty `roles`, or all fields
`null` for an anonymous caller. A change by an anonymous caller counts as a change by somebody else for every person,
so it makes the card unread for them. The web client sends the header for the person chosen with `Ich bin …`
([web-client.md](web-client.md#open-mode)); LLM tools send none and act anonymously.

### Switching modes on an existing database

Lanes stay in both directions. Realm users' lanes from Keycloak mode become ordinary people in open mode and can be
renamed and removed there (their user names stay e-mail addresses). Back in Keycloak mode, the first sync makes every lane
without a realm user inactive, app-managed people included: their open cards stay in the lane until they are done or
moved, as with a disabled realm user.

## `GET /api/access`: what a client needs first

Open in both modes. The web client reads it before anything else, instead of the former static `config.json`, so the
mode is configured in one place (the backend):

```jsonc
{ "mode": "keycloak", "oidcUrl": "https://auth.example.com/realms/myrealm", "clientId": "cms-kanban", "defaultLanguage": "de", "defaultBoard": "cms" }
{ "mode": "open", "oidcUrl": null, "clientId": null, "defaultLanguage": "de", "defaultBoard": "cms" }
```

In Keycloak mode `oidcUrl` is `quarkus.oidc.auth-server-url` (`KANBAN_OIDC_URL`), `clientId` the public client to
sign in with (authorization code with PKCE). `defaultLanguage` is the installation's default language
(`KANBAN_DEFAULT_LANGUAGE`, default `de`; an unknown value is logged at start and counts as `de`), which the web
client shows when the browser names none of its languages (see [web-client.md](web-client.md#languages)).
`defaultBoard` is the installation's default board (`KANBAN_DEFAULT_BOARD`, default `cms`, see
[configuration.md](configuration.md#board)); the web client sends the old wall address `/?kiosk=1` there. A client
that gets no `defaultBoard` (an older backend) uses `cms`.

## Environment variables

| Variable | Default | Meaning |
| --- | --- | --- |
| `KANBAN_AUTH_MODE` | `keycloak` | `keycloak` or `open`; in open mode the variables below are not read |
| `KANBAN_OIDC_URL` | the original installation's address (always set it) | Realm whose tokens the API accepts |
| `KANBAN_KEYCLOAK_URL` | the original installation's address (always set it) | Keycloak base URL for the admin API |
| `KANBAN_KEYCLOAK_REALM` | `elite` | Realm whose users become lanes |
| `KANBAN_KEYCLOAK_CLIENT_ID` | `cms-kanban-backend` | Confidential client of the lane sync |
| `KANBAN_KEYCLOAK_CLIENT_SECRET` | none | Its secret; never committed |
| `KANBAN_MCP_RESOURCE_URL` | the original installation's address (always set it); `http://localhost:8081/mcp` in dev mode | Public MCP URL, the `resource` of the protected resource metadata |

The web container has two settings of its own: `KANBAN_PUBLIC_URL`, the address its help pages name (see
[configuration.md](configuration.md#web-client-web-service)), and `KANBAN_AUTH_ORIGIN`: the origin of the sign-in server (such as
`https://auth.example.com`) that its Content-Security-Policy lets the client talk to. Empty, the image default and
right for open mode, allows only the own origin (see [web-client.md](web-client.md#delivery)).

Dev mode does not bypass authentication: `./mvnw quarkus:dev` checks real tokens of realm `elite`;
`KANBAN_AUTH_MODE=open ./mvnw quarkus:dev` runs without any sign-in. Tests sign
their own tokens with a test key and replace the Keycloak user list with a test double, so they need no Keycloak;
open-mode tests run in the test profile `OpenModeProfile`.
