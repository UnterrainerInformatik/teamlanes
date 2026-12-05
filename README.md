# teamlanes

**A wall board that shows who in your team works on what, and whom to ask: one lane per person, live on every
screen, and your AI assistant can hand out the work.**

![A teamlanes board with demo data: lane Open and one lane per person](docs/images/board-light.png)

> [!NOTE]
> **This is not a traditional Kanban board.** There are no free-form columns and no workflow stages such as
> "To do / Doing / Review". There is one lane **Open** for work nobody has taken yet, and **exactly one lane per
> person**. Work is distributed between colleagues by moving a card into someone's lane, and the board answers two
> questions at a glance: *who works on what*, and *whom do I ask*. When a card is done it leaves the board.

[Install (open)](docs/install-open.md) · [Install (Keycloak)](docs/install-keycloak.md) ·
[Configuration](docs/configuration.md) · [AI tools](docs/ai-tools.md) · [Operation](docs/operation.md)

## Features

- **One lane per person**, plus lane *Open*. Cards are sorted by urgency: high priority first, then by due date;
  overdue cards are marked, and the board header counts them.
- **Few fields, good defaults:** a card is a text (first line is the title; bold, italics, lists, links and
  checkboxes allowed), a person, a due date (a default is set when you name none) and a priority: *normal*, *high*
  or *parked* (lies around without a date, at the bottom of the lane). Checkboxes show their progress on the card.
- **Live everywhere:** every change appears on every open board within a second (server-sent events).
- **Wall screens:** `?kiosk=1` turns any board into a read-only display that fits all lanes on one screen, shrinks
  cards instead of scrolling, and reloads itself after an update.
- **Boards are addresses:** `/cms`, `/workshop`, `/projects` – each board has its own cards; a person's lane shows
  their cards from every board.
- **Personal board:** *My cards* shows your own cards with columns you name yourself (*Inbox*, *Today*,
  *Waiting* …), without changing the team board.
- **Done cards** can be searched by board, person, text and date, and reopened.
- **Unread marks** show which cards someone else changed since you last opened them.
- **E-mail notifications** (optional): a person is told when someone else assigns or changes one of their cards,
  batched so a burst of edits is one mail.
- **AI tools:** an [MCP](https://modelcontextprotocol.io) server lets Claude, ChatGPT, GitHub Copilot, Gemini CLI and
  others read the board and create, assign and finish cards: "Give Sina a task to call the supplier back by Friday."
- **Six languages** (English, German, French, Italian, Spanish, Ukrainian), light and dark theme, phones, tablets and
  desktops with touch and mouse drag and drop.

| Dark theme | Wall screen (kiosk) | Personal board |
| --- | --- | --- |
| ![Dark theme](docs/images/board-dark.png) | ![Kiosk mode on a wall screen](docs/images/kiosk.png) | ![My cards with own columns](docs/images/personal-board.png) |

## Two access levels

| | Open mode | Keycloak mode |
| --- | --- | --- |
| Sign-in | none | every person signs in (OAuth / OpenID Connect) |
| People | kept in the app (*Manage people …*); everybody picks *I am …* | every user of the realm is a person, nothing to maintain |
| Who may do what | everybody who reaches the server may do everything | every signed-in person; administrators by client role |
| Needs | Docker | Docker and a [Keycloak](https://www.keycloak.org) realm |
| For | a small team in a trusted network | everything else |

## Quick start (open mode)

With Docker and the Compose plugin:

```bash
mkdir teamlanes && cd teamlanes
curl -fsSLO https://raw.githubusercontent.com/UnterrainerInformatik/teamlanes/master/docs/examples/docker-compose.yml
printf 'KANBAN_DB_PASSWORD=%s\nKANBAN_DB_ROOT_PASSWORD=%s\n' "$(openssl rand -hex 16)" "$(openssl rand -hex 16)" > .env
docker compose up -d
```

Open <http://localhost:8080>, add your team under *Manage people …* in the user menu, and create the first card.
Open mode has no sign-in at all: run it only in a trusted network. Next steps:
[installation without sign-in](docs/install-open.md), [with Keycloak](docs/install-keycloak.md).

## Documentation

| Guide | |
| --- | --- |
| [Installation without sign-in](docs/install-open.md) | Docker Compose in open mode, basic auth in front |
| [Installation with Keycloak](docs/install-keycloak.md) | realm import, clients, environment, switching modes |
| [Configuration](docs/configuration.md) | every `KANBAN_*` setting with its default |
| [AI tools](docs/ai-tools.md) | connecting Claude, ChatGPT, Copilot and others over MCP |
| [Operation](docs/operation.md) | reverse proxy, backup and restore, upgrade and rollback |

Technical reference: [REST API](docs/rest-api.md) · [Live updates](docs/live-updates.md) ·
[Authentication](docs/authentication.md) · [MCP server](docs/mcp.md) · [Web client](docs/web-client.md) ·
[E-mail notifications](docs/email-notifications.md)

## Architecture

```mermaid
flowchart LR
    browser["Web client<br/>(Compose Multiplatform, Wasm)"] --> proxy["Reverse proxy"]
    ai["AI tools<br/>(MCP clients)"] --> proxy
    proxy -->|"/api, /q, /mcp"| backend["Backend<br/>(Quarkus, Java 25)"]
    proxy -->|"everything else"| web["nginx<br/>(static web client)"]
    backend --> db[("MariaDB")]
    backend -.->|"Keycloak mode"| kc["Keycloak"]
```

The backend is fully drivable over REST; the web client and the MCP server are two consumers of the same services.

## Contributing and licence

Issues are welcome; pull requests are adopted by hand, see [CONTRIBUTING.md](CONTRIBUTING.md). Security problems:
[SECURITY.md](SECURITY.md).

MIT licence, see [LICENSE](LICENSE). Bundled fonts and icons: [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).
