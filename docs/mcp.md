# MCP server

The backend serves a [Model Context Protocol](https://modelcontextprotocol.io) server at
`https://kanban.example.com/mcp` (Streamable HTTP), the same address for every user and every board (see
[default board](#default-board)). LLM tools such as Claude Code and GitHub Copilot in VS Code
use it to read the board and to create, assign, edit and finish cards, signed in as the person who uses the tool.
A sentence like "Gib bitte Sina einen Task, dass sie sich um den Anruf bei Lidl (Gudrun) kümmern soll bis Freitag."
becomes a card in Sina's lane with Friday as its due date.

The MCP layer is a thin adapter (`at.elitezettl.kanban.mcp.KanbanTools`) over the same services the REST API uses:
same validation, same limits, same live updates on the wall, and `createdBy` / `updatedBy` / `doneBy` are the
caller. The REST API is unchanged.

Colleagues set up their tool with the step-by-step pages at `https://<host>/help/`, also in the user menu under the name in the
board's header (`KI-Tools verbinden …`) (see [Help pages for colleagues](#help-pages-for-colleagues)). The shortcut is to tell the LLM tool
`Lies kanban.example.com/ai und verbinde dich mit dem Kanban` (see
[Connection guide for LLM tools](#connection-guide-for-llm-tools-ai)). This document is the developer view.

## What the server offers

Tools only (no resources, no prompts). Every result is the JSON of the matching REST endpoint
(see [rest-api.md](rest-api.md)).

| Tool | Arguments | Like |
| --- | --- | --- |
| `list_lanes` | none | `GET /api/lanes`, active lanes only, plus `today`, `weekday` and `timeZone` of the board, and `boards` like `GET /api/boards` |
| `list_cards` | `assignee` (optional, a user name or `offen`), `board` (optional) | `GET /api/cards` |
| `list_done_cards` | optional `board`, `createdBy`, `assignee` (a user name or `offen`: who had the card when it was finished), `query` (full text), `from` / `to` (days finished, both included), `limit` (default 20, at most 200) | `GET /api/cards/done` |
| `get_card` | `id` | `GET /api/cards/{id}` |
| `create_card` | `text`, `board` (required), optional `assignee` (absent = `Offen`), `dueDate` (absent = default deadline), `priority` (`normal` / `high` / `parked`) | `POST /api/cards` |
| `update_card` | `id` and any of `text`, `assignee` (`""` or `offen` = `Offen`), `dueDate` (`""` resets it to today + 7), `priority`; the board cannot be changed | `PATCH /api/cards/{id}` |
| `finish_card` | `id` | `POST /api/cards/{id}/done` |
| `reopen_card` | `id` | `POST /api/cards/{id}/reopen` |
| `delete_card` | `id` | `DELETE /api/cards/{id}`, meant only for cards created by mistake |
| `get_my_board` | `board` (optional) | `GET /api/me/board`: the caller's personal lanes with their cards |
| `place_my_card` | `id`, `lane` (a personal lane name, any case), optional `position` (absent = the end) | `POST /api/me/cards/{id}/place`; the team board stays as it is |
| `list_seasons` | none | `GET /api/seasons`: today's season and every season with `nextWindow` and `extraDates` |
| `set_season_extra_dates` | `season` (id), `dates` (ISO dates) | `PUT /api/seasons/{id}/extra-dates`; replaces the whole list |
| `set_board_access` | `board`, `role` (`""` = public) | `PUT /api/boards/{name}/access`: protect a board (also one with cards) with a client role the user holds |
| `add_person` | `displayName`, optional `email` | `POST /api/people`; open mode only |
| `rename_person` | `username`, optional `displayName`, `email` | `PATCH /api/people/{username}`; open mode only |
| `remove_person` | `username` | `DELETE /api/people/{username}`; open mode only |

The three person tools exist in both modes, but in Keycloak mode they return a tool error saying that people come
from Keycloak (the REST `409`); see [rest-api.md](rest-api.md#people-in-open-mode) for the user name rule and the
reactivation of a removed person. Their descriptions tell the LLM to call `add_person` only after the user confirmed
that the person is missing from `list_lanes`, and to ask before `remove_person`.

The description of `set_season_extra_dates` tells the LLM that the call replaces the whole list, so it reads the
season's `extraDates` with `list_seasons` first and sends them along with the new ones ("fahr heute die
Weihnachtsdeko" on 2026-11-20 becomes `list_seasons`, then `set_season_extra_dates` with `christmas` and
`["2026-11-20"]`). A date of another season is a tool error naming that season (the REST `409`). Only
administrators (client role `admin` of `cms-kanban`, see
[authentication.md](authentication.md#administrators-the-client-role-admin); everyone in open mode) may call it:
for anyone else it returns the tool error `Only administrators may change season dates. Nothing was changed. Tell
the user to ask an administrator of the board.` and nothing changes. Its description and the server instructions
say so, so the LLM passes that on instead of retrying. `list_seasons` stays open to everyone.

On `initialize` the server sends instructions (`McpInstructions`) with the rules for LLM use: call `list_lanes` first, map a spoken name to an exact
`username` itself and ask the user when unsure, "IT" / "Helpdesk" / "EDV" / "offen" mean lane `Offen`, short card
texts with a plain title on the first line, deadlines as a concrete `dueDate` computed from `today` and left out when
the user names none (the server sets the default deadline), `priority` `high` only when the user calls the work
urgent or important ("dringend", "wichtig", "sofort"), `priority` `parked` without `dueDate`
for work that is not urgent, i.e. it just lies around or has no date ("liegt noch rum", "irgendwann", "ohne Termin"),
and the steps or items of a card written as checkboxes (`- [ ] step`), above all on a parked card, because the board
shows the card's progress from them ([web-client.md](web-client.md)), `list_done_cards` for questions about
finished work ("was hat Sina letzte Woche erledigt?") with `reopen_card` to bring a card back, and the board rules
of [default board](#default-board). The description of
`dueDate` says that it is the card's one deadline, computed from `list_lanes`' `today`, that the card counts as
overdue from the day after it, that leaving it out gives the default deadline, and that a parked card takes none; a
due date for a parked card is a tool error naming `dueDate` (rules in [rest-api.md](rest-api.md#due-date) and
[parked cards](rest-api.md#parked-cards)). There is no stale threshold any more (removed on 2026-12-03); the tools
have no `staleAfterDays` argument. The description of `priority` says that `parked` is for work that is not
urgent, lies around without a deadline and stands at the bottom of its lane; the descriptions of `text` in
`create_card` and `update_card` repeat the checkbox rule. The server has no
nickname list and no fuzzy matching.

Protected boards ([rest-api.md](rest-api.md#protected-boards)): every tool applies the same visibility as the REST
API, from the roles in the connection's token. `list_lanes` lists only the boards the user may see, each with `role`
(`null` for a public board), and counts only their cards; a board or card the user may not see is a tool error like
an unknown one (`There is no board 'x'.`, `Card 91 does not exist.`). The instructions say so and tell the LLM not to
guess another board then but to ask the user. `set_board_access` protects a board, also one with cards; its
description and the instructions say that the role is a client role created in Keycloak by an administrator, that the
user must hold the role, and that cards of people without the role stay assigned to them but become invisible to
them. No tool lists the user's roles; the LLM takes the name the user says.

`get_my_board` and `place_my_card` work on the caller's personal board (see
[rest-api.md](rest-api.md#personal-board)). The instructions add a paragraph: every person also has a personal board;
"meine Spalten", "My lanes" or "my board" mean it, and moving a card there never changes the team board. Called without
a person (anonymous in open mode) both return a tool error saying that the personal board needs a signed-in person.
`place_my_card` takes the lane by name so the LLM does not have to keep lane ids; an unknown name is a tool error
listing the lanes.

In open mode the instructions get one more paragraph: the board runs without sign-in and keeps its people itself;
when the user names a person who is not in `list_lanes`, the LLM asks whether to add them and after a yes calls
`add_person` with the full name and uses the returned `username` as assignee; `rename_person` and `remove_person`
(ask first) only on the user's request, never on its own.

## Default board

Every card belongs to one board ([rest-api.md](rest-api.md#boards)). The server does not know a user's default
board: it is the user's own setting in their LLM tool, like the board in the web client's address. The user tells
the tool once, for example `Merk dir: Mein Standard-Board im Kanban ist elektrik.`, and the tool keeps it where it
keeps lasting instructions (Claude Code: `~/.claude/CLAUDE.md` or memory; Claude app: memory or project
instructions; Copilot: an instructions file; ChatGPT: memory; Gemini CLI: `~/.gemini/GEMINI.md` or `/memory add`). The help pages give that sentence with a copy button.

```mermaid
sequenceDiagram
    participant U as User
    participant L as LLM tool (keeps the default board)
    participant K as Backend /mcp
    U->>L: Leg eine Karte für Sina an
    L->>K: list_lanes
    K-->>L: lanes, today, boards
    L->>K: create_card {text, assignee, board: <default board>}
    K-->>L: card on that board
    Note over L,U: default board unknown → the LLM asks and offers to save the answer
```

- `create_card` requires `board`. A call without it, or with a blank one, is answered by the input guardrail
  `BoardRequired` (it runs before the MCP server's own argument check, whose bare "Missing required argument" would
  not tell the LLM what to do) with a tool error `board: is required. Pass the user's default board …, or ask the
  user …`; nothing is created.
- The `initialize` instructions are the same for every connection and name no default board. They say: pass the
  board the user names, otherwise the user's default board from the tool's memory or instructions; ask when it is
  unknown or unclear and suggest saving the answer; "stell mein Standard-Board auf x" means changing that note; confirm
  a board that `list_lanes` does not list, because a new name starts a new, empty board.
- `list_lanes` returns `boards` (every stored board, also boards without open cards, with `name`, `openCardCount`,
  `myOpenCardCount` and `deletable`) so the LLM can check a name. There is no MCP tool to delete a board; that is done
  in the web client's board list or with `DELETE /api/boards/{name}`.
- An invalid name is a tool error naming `board`; nothing is created.
- `list_cards` without `board` lists every board's cards; every person can be assigned on every board.
- Installed with `?board=…` (from `boards-as-rooms`): the address keeps working and the parameter is ignored. The
  cards no longer land on the board of the address but on the board the LLM passes; tell the tool the default board
  once. The REST API keeps `cms` as default for a card posted without `board`.

A request the REST API answers with `400`, `404` or `409` comes back as a tool result with `isError: true`: the
error message, then one `field: message` line per invalid field. Nothing has changed and the session stays usable,
so the LLM can correct its arguments.

## Sign-in

### Open mode: no sign-in

With `KANBAN_AUTH_MODE=open` (see [authentication.md](authentication.md#open-mode)) `/mcp` needs no token and there
is no OAuth step: both `/.well-known/oauth-protected-resource` documents answer `404`, and a client connects with
only the URL, without client id, secret or callback port. For Claude Code:

```bash
claude mcp add --transport http --scope user kanban https://<board address>/mcp
```

MCP requests send no `X-Kanban-Person`, so they act as an anonymous caller: cards they create or change carry no
user (`createdBy` empty), they see no unread marks, and their changes count as somebody else's for every person.
`GET /api/access` tells a tool or a person which mode an installation runs in; `ai.txt` explains both
([connection guide](#connection-guide-for-llm-tools-ai)).

### Keycloak mode

`/mcp` needs the same bearer token as `/api` (realm `elite`, client `cms-kanban`, see
[authentication.md](authentication.md)). The MCP client finds everything else itself; it only needs the URL and the
client id `cms-kanban`.

```mermaid
sequenceDiagram
    participant C as MCP client (Claude Code, VS Code)
    participant B as Browser
    participant K as Backend /mcp
    participant KC as Keycloak realm elite
    participant E as Entra ID
    C->>K: POST /mcp initialize (no token)
    K-->>C: 401, WWW-Authenticate: Bearer resource_metadata=".../.well-known/oauth-protected-resource/mcp"
    C->>K: GET /.well-known/oauth-protected-resource/mcp
    K-->>C: resource .../mcp, authorization_servers [realm elite]
    C->>KC: GET /.well-known/openid-configuration (or oauth-authorization-server)
    KC-->>C: authorization and token endpoints
    C->>B: open authorization URL (client cms-kanban, PKCE, redirect to loopback port 33418)
    B->>KC: authorize
    KC->>E: forward to the Microsoft login
    E-->>KC: signed in
    KC-->>B: redirect to http://localhost:33418/callback?code=...
    B->>C: code (client shows "you can close this window")
    C->>KC: token request (code + PKCE verifier)
    KC-->>C: access token (5 min) + offline refresh token
    C->>K: POST /mcp initialize (Bearer access token)
    K-->>C: capabilities, instructions, Mcp-Session-Id
    C->>K: tools/list, tools/call ...
    Note over C,KC: later: the client refreshes the access token with the offline token, no browser
```

- The `401` and the metadata come from quarkus-oidc's resource metadata settings in `application.properties`;
  `ProtectedResourceMetadata` serves the same document at `/.well-known/oauth-protected-resource` and
  `/.well-known/oauth-protected-resource/mcp`, both open. `resource` is `KANBAN_MCP_RESOURCE_URL` (default
  `https://kanban.example.com/mcp`, `http://localhost:8081/mcp` in dev mode).
- Keycloak 25 ignores the `resource` parameter (RFC 8707) that MCP clients send; the token carries `aud: cms-kanban`
  through the client's audience mapper, which is what the backend checks.
- No dynamic client registration and no Client ID Metadata Document (neither is in Keycloak 25): every MCP client
  uses the pre-registered public client `cms-kanban`. Its redirect URIs for MCP clients are `http://localhost:33418/*`,
  `http://127.0.0.1:33418/*` and `https://vscode.dev/redirect` for the local clients, and
  `https://claude.ai/api/mcp/auth_callback`, `https://claude.com/api/mcp/auth_callback` and
  `https://chatgpt.com/connector_platform_oauth_redirect` for the hosted chat apps. Keycloak matches the port
  literally, so Claude Code must be told to use port 33418.
- The hosted chat apps (Claude app, ChatGPT) run the same flow, but from the vendor's servers: the browser lands on
  the vendor's callback, and the vendor's servers exchange the code and hold the tokens. Web origins of `cms-kanban`
  stay `+`, because the token request does not come from a browser.

#### How long the sign-in lasts

The refresh token is an offline token (`offline_access` is a default scope of `cms-kanban`) without maximum lifetime.
It expires only after 365 days without use (client and realm `Offline Session Idle`, see
[authentication.md](authentication.md#offline-tokens-the-wall-screen-runs-for-weeks)). Whoever uses the tool at
least once a year never signs in again.

#### Revoking it

- **The user:** `https://auth.example.com/realms/myrealm/account` → `Applications` → `cms-kanban` →
  `Remove access`. This also signs out the user's wall screens and browsers that hold an offline token.
- **An admin:** `Users` → the user → `Sessions` → sign out the offline session.
- **In the client:** Claude Code `/mcp` → `kanban` → `Clear authentication`; the Claude app and ChatGPT
  `Disconnect` in their connector settings. This only forgets the token on the client's side.

#### Tokens in the vendor's cloud

With the Claude app or ChatGPT, the offline refresh token of `cms-kanban` is kept by Anthropic or OpenAI, not on the
user's machine, for up to 365 days without use. Whoever holds it can act on the board as that user. This is accepted
for an internal board; a user who stops using the connector revokes it in the account console as above
(`Remove access` also signs out that user's wall screens and browsers).

## Setup: Claude Code (Linux, macOS, Windows)

```bash
claude mcp add --transport http --scope user kanban https://kanban.example.com/mcp \
  --client-id cms-kanban --callback-port 33418
```

Then in Claude Code run `/mcp`, pick `kanban` and `Authenticate`: the browser opens the Microsoft login, and after
it Claude Code holds the token. Try it with "Was liegt in der Lane Offen?" or "Gib bitte Sina einen Task …".

For the local backend (`./mvnw quarkus:dev`) use `http://localhost:8081/mcp` and another name, e.g. `kanban-dev`.

## Setup: GitHub Copilot in VS Code (Windows)

1. `Ctrl+Shift+P` → `MCP: Open User Configuration` (or `.vscode/mcp.json` for one workspace) and add:

   ```json
   {
     "servers": {
       "kanban": {
         "type": "http",
         "url": "https://kanban.example.com/mcp"
       }
     }
   }
   ```

2. Start the server (`Start` above the entry, or `MCP: List Servers`). VS Code finds Keycloak through the metadata,
   sees that dynamic client registration is not offered and asks for a client id: enter `cms-kanban`, leave the
   client secret empty.
3. Sign in in the browser window that opens. VS Code redirects to `http://127.0.0.1:33418/` or
   `https://vscode.dev/redirect`; both are registered.
4. In the Copilot chat switch to `Agent` mode; the kanban tools appear in the tool list.

The exact dialogs depend on the VS Code version; the redirect URIs are data in Keycloak and can be extended without a
code change should VS Code use another one. Copilot's stored credentials are under `Accounts` (bottom left) →
`kanban` → `Sign out`.

## Setup: Claude app (claude.ai, Claude Desktop)

Custom connectors need a paid plan. On Pro and Max the user adds the connector; on Team and Enterprise an owner adds
it once for the organization (`Admin settings` → `Connectors`) and every member then connects with their own sign-in.

1. `Settings` → `Connectors` → `Add custom connector`; name `Kanban`, URL `https://kanban.example.com/mcp`.
2. `Advanced settings`: use your own OAuth client, client id `cms-kanban`, client secret empty. Claude's published
   identity (Client ID Metadata Document) and automatic registration (DCR) do not work with Keycloak 25.
3. `Connect` → Microsoft sign-in → back in Claude. In a chat, switch the connector on in the tools menu.

Claude's servers receive the code at `https://claude.ai/api/mcp/auth_callback` (or the `claude.com` variant).
Checked end to end by the user on 2026-11-20 (connect, sign-in, tools in a chat).

## Setup: ChatGPT

Custom MCP connectors need developer mode (`Settings` → `Apps & Connectors` → `Advanced settings` →
`Developer mode`), available on Plus and Pro; on Business and Enterprise an admin must allow it first.

1. `Settings` → `Apps & Connectors` → `Create`; name `Kanban`, MCP server URL `https://kanban.example.com/mcp`,
   authentication `OAuth`.
2. In the OAuth settings: client id `cms-kanban`, client secret empty (a static client id takes precedence over
   registration). The dialog shows ChatGPT's callback; it must be the registered
   `https://chatgpt.com/connector_platform_oauth_redirect`. If it differs, register the shown value on `cms-kanban`
   (import file and live realm); it is data, no code change.
3. Tick `I trust this application`, `Create`, Microsoft sign-in. In a chat: `+` → `Developer mode` → `Kanban`.

ChatGPT asks for confirmation before every write tool in developer mode; that is expected.

## Setup: Gemini CLI

The Gemini CLI reads remote MCP servers from `~/.gemini/settings.json` (`httpUrl` is Streamable HTTP; `url` would be
SSE). `gemini mcp add` has no OAuth options, so the entry is written by hand:

```json
{
  "mcpServers": {
    "kanban": {
      "httpUrl": "https://kanban.example.com/mcp",
      "oauth": {
        "enabled": true,
        "clientId": "cms-kanban",
        "redirectUri": "http://localhost:33418/oauth/callback"
      }
    }
  }
}
```

`clientId` is needed because Keycloak offers no dynamic client registration; the client secret stays out (public
client). `redirectUri` pins the callback to port `33418`, which `cms-kanban` already allows
(`http://localhost:33418/*`); by default the CLI would pick a random port. Sign-in: `/mcp auth kanban` in the CLI;
tokens are kept in `~/.gemini/mcp-oauth-tokens.json`. Removal: `gemini mcp remove --scope user kanban`. The Gemini
web and mobile app cannot add custom MCP servers; the help page covers the CLI only.

## Setup: Microsoft 365 Copilot (Teams Developer Portal)

A Microsoft 365 Copilot agent (declarative agent, e.g. built with the Microsoft 365 Agents Toolkit) can use the MCP
server as a plug-in. Microsoft holds the tokens in its OAuth vault; the agent's plug-in manifest only points to an
OAuth client registration in the Teams Developer Portal. That registration requires a client secret, so it uses the
confidential client `cms-kanban-m365` instead of the public `cms-kanban` (see
[authentication.md](authentication.md#keycloak-clients-the-partial-import)). Its tokens carry `aud: cms-kanban` as
well, so the backend needs no change.

1. In Keycloak: `Clients` → `cms-kanban-m365` → `Credentials` → copy the `Client secret`.
2. In the Teams Developer Portal: `Tools` → `OAuth client registration` → `Register client`:

   | Field | Value |
   | --- | --- |
   | Registration name | `cms-kanban` |
   | Base URL | `https://kanban.example.com` |
   | Restrict usage by org | my organization only |
   | Client ID | `cms-kanban-m365` |
   | Client secret | the secret from step 1 |
   | Authorization endpoint | `https://auth.example.com/realms/myrealm/protocol/openid-connect/auth` |
   | Token endpoint, refresh endpoint | `https://auth.example.com/realms/myrealm/protocol/openid-connect/token` |
   | Scope | `openid,offline_access` |
   | PKCE | on |
   | Client secret authentication | request body parameters (default) |

3. Save, then put the shown `OAuth client registration ID` into the agent's plug-in manifest (`ai-plugin.json`):

   ```json
   "runtimes": [{
     "type": "RemoteMCPServer",
     "spec": { "url": "https://kanban.example.com/mcp" },
     "auth": { "type": "OAuthPluginVault", "reference_id": "<OAuth client registration ID>" }
   }]
   ```

Microsoft's servers receive the code at `https://teams.microsoft.com/api/platform/v1.0/oAuthRedirect`, the only
redirect URI of `cms-kanban-m365`. As with the Claude app and ChatGPT, the offline refresh token then lies in
Microsoft's cloud (see [Tokens in the vendor's cloud](#tokens-in-the-vendors-cloud)). Not yet checked end to end.

## Help pages for colleagues

The web client serves one page per tool under `/help/`, in the interface languages (files in
`client/composeApp/src/wasmJsMain/resources/help/`, details in [web-client.md](web-client.md#help-pages)). They name
the vendors' menu labels as of the date shown at the top of each page, and the installation's own address: the files
hold the placeholders `__KANBAN_URL__` and `__KANBAN_HOST__`, which nginx fills in from `KANBAN_PUBLIC_URL` of the web
container (or from the address the page was requested with); the link to the account console comes from `oidcUrl` of
`GET /api/access`. `ai.txt` works the same way. Never write a host name into these files.

When a vendor changes its dialogs:

1. Go through the setup in the tool and note the new labels and order.
2. Edit the page's numbered steps (labels in `<strong>`, values to enter as `<code data-copy>`), keep the section
   order (what you need, add, sign in, try, disconnect), and set the check date at the top.
3. If the tool now uses another redirect URI, add it to `cms-kanban` (import file, live realm,
   [authentication.md](authentication.md)) and to the sign-in notes above.
4. Update the matching section of `ai.txt` (see below) in the same change, so the guide for LLM tools and the
   help pages say the same, and set its check date.
5. Push; the pages go live with the next web client image.

## Connection guide for LLM tools (`/ai`)

`https://<host>/ai` (same content at `/llms.txt`, the address filled in like on the help pages) is the setup written for an LLM instead of a person:
plain text (`text/plain; charset=utf-8`, Markdown-formatted, English), open without sign-in and without the Wasm
client. Instead of following the steps, a colleague tells their tool
`Lies kanban.example.com/ai und verbinde dich mit dem Kanban`, or just `Installiere kanban.example.com`; the
help overview and the five setup pages show that sentence with a copy button.

- **Content:** what the page is, the rules for the model (ask before running a command or changing a configuration,
  leave the browser sign-in to the user, suggest a first sentence afterwards), the server data (address, Streamable
  HTTP, OAuth with PKCE, client id `cms-kanban`, no secret, no dynamic client registration, callback port `33418`),
  a section "Default board" that tells the model to ask the user for the default board (suggesting `cms`) and to
  keep it in the tool's memory or instruction file, or to give the user the sentence
  `Merk dir: Mein Standard-Board im Kanban ist <board>.` and where to put it; the server address has no `?board=`,
  then one section each for Claude Code (the exact `claude mcp add …` command and `/mcp` → `kanban` →
  `Authenticate`), GitHub Copilot in VS Code, the Claude app, ChatGPT (the model cannot add these connectors itself;
  it tells the user what to enter and links the help page), the Gemini CLI (the `kanban` entry for
  `~/.gemini/settings.json`, then `/mcp auth kanban`) and any other MCP client, and a section "Boards without
  sign-in": check `GET /api/access`, and in open mode connect with the same address but without any OAuth setting.
  No token, secret or name.
- **Start page:** `/` is only the Wasm shell, so `index.html` carries `<link rel="alternate" type="text/plain"
  href="/ai">`, a meta description and a short German line with the full `/ai` address, visible while the client
  loads and hidden like the loading message afterwards. A model that fetches the host name finds the guide from there.
- **Why no registry:** the public MCP registries would list an internal, Entra-only board for everyone, and Claude
  Code, the Claude app and ChatGPT do not install from a registry by name anyway. The short address works with every
  tool today.
- **Help pages:** each of the five setup pages has a step "3. Standard-Board festlegen" with a field
  `Standard-Board` (default `cms`); `help.js` writes the board into the sentence marked `data-board`, so its copy
  button copies the sentence for the tool's memory. The server address is the same on every page.
- **File and delivery:** `client/composeApp/src/wasmJsMain/resources/ai.txt`, served by the web client's nginx
  ([web-client.md](web-client.md#help-pages)). Update it together with the help pages when a vendor changes its
  dialogs.
- **Checked:** Claude Code headless (`claude -p`, no shell) proposes the guide's command and `/mcp` →
  `Authenticate`, both for the shortcut sentence and for `Installiere kanban.example.com` from a clean context.
  When it reads the page through WebFetch, the summarizing fetch may reorder the command's flags; the command still
  works.

## Testing

- `KanbanToolsTest` and `McpAuthTest` cover the tools, the error mapping, the live update and the `401` / metadata;
  `KanbanToolsTest` also the Keycloak-mode error of the person tools. `OpenModeToolsTest` runs in the open-mode
  profile: `initialize` without a token, the open-mode paragraph of the instructions, and the person tools from
  `add_person` to a card for the new person, rename, remove and a taken name; `OpenModeTest` checks the metadata
  `404`.
- By hand: `curl -i -X POST https://kanban.example.com/mcp` answers `401` with `resource_metadata`.
