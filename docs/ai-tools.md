[README](../README.md) · [Install (open)](install-open.md) · [Install (Keycloak)](install-keycloak.md) · [Configuration](configuration.md) · **AI tools** · [Operation](operation.md)

# Connecting AI tools

The backend is an [MCP](https://modelcontextprotocol.io) server at `https://<your host>/mcp` (Streamable HTTP). An
LLM tool connected to it reads the board and creates, assigns, edits and finishes cards, so a sentence like
"Give Sina a task to call the supplier back by Friday" becomes a card in Sina's lane, due on Friday. The server has no
LLM of its own: the tool maps spoken names to people itself (`list_lanes`) and asks when it is unsure. The tools,
their arguments and the rules the server hands to the model are described in [mcp.md](mcp.md).

## Open mode

No sign-in: a tool connects with only the URL. Its changes carry no author (it acts as an anonymous caller).

```bash
claude mcp add --transport http --scope user kanban http://<host>:8080/mcp     # Claude Code
```

In VS Code (`.vscode/mcp.json` or the user settings):

```json
{ "servers": { "kanban": { "type": "http", "url": "http://<host>:8080/mcp" } } }
```

Hosted chat apps (Claude app, ChatGPT) connect from the vendor's cloud, so they need an address reachable from the
internet; for an open installation that is rarely a good idea.

## Keycloak mode

The tool signs in with the person's own account through OAuth with PKCE: it needs the URL and the public client id
`cms-kanban`, no secret. The server announces Keycloak in its protected resource metadata, so the tool finds the login
by itself and opens the browser.

| Tool | Setup |
| --- | --- |
| Claude Code | `claude mcp add --transport http --scope user kanban https://<host>/mcp --client-id cms-kanban --callback-port 33418`, then `/mcp` → `kanban` → `Authenticate` |
| VS Code (GitHub Copilot) | add the server with the URL; VS Code asks for the client id (`cms-kanban`) and signs in through `https://vscode.dev/redirect` |
| Claude app (claude.ai, Desktop) | `Settings` → `Connectors` → `Add custom connector`, URL `https://<host>/mcp`, advanced: client id `cms-kanban` |
| ChatGPT | `Settings` → `Apps & Connectors` → `Create`, MCP server URL `https://<host>/mcp`, OAuth with client id `cms-kanban` |
| Gemini CLI | `httpUrl` with `oauth.clientId` `cms-kanban` in `settings.json` |
| Microsoft 365 Copilot | through the Teams Developer Portal with the confidential client `cms-kanban-m365` |

Every redirect URI a tool uses must be registered at client `cms-kanban` (the example import has them). Step by step,
including how long a sign-in lasts and how to revoke it: [mcp.md](mcp.md#sign-in) and the setup sections after it.

## Default board

Every card belongs to a board, and the MCP address is the same for all boards. The server deliberately keeps no
per-user default: the tool keeps it in its memory or instruction file (for example `CLAUDE.md`) and asks when it
does not know it. See [mcp.md](mcp.md#default-board).

## Help pages and the `/ai` guide

![Help page for Claude Code with the installation's address filled in](images/help-claude-code.png)

The web client serves step-by-step help pages at `/help/` and a guide written for LLMs at `/ai` (also `/llms.txt`), so
people can tell their tool "Read `<host>/ai` and connect to the Kanban". They name your installation's address: set
`KANBAN_PUBLIC_URL` of the `web` service (for example `https://kanban.example.com`); without it they use the address
they were requested with. The link to the account console comes from the backend's realm setting.
