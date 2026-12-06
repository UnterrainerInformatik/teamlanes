[README](../README.md) · [Install (open)](install-open.md) · [Install (Keycloak)](install-keycloak.md) · **Configuration** · [AI tools](ai-tools.md) · [Operation](operation.md)

# Configuration

Everything that differs between installations is an environment variable. In a Docker Compose installation they go
into the `environment` of the service (values from `.env` next to the compose file); for local development into `.env`
in the repository root (template: `.env.template`). Unset variables take the default below.

## Backend (`backend` service)

### Access and sign-in

| Variable | Default | Meaning |
| --- | --- | --- |
| `KANBAN_AUTH_MODE` | `keycloak` | `keycloak`: every API call needs a token of the realm; `open`: no sign-in at all, for trusted networks. See [authentication.md](authentication.md). Any other value stops the start. |
| `KANBAN_OIDC_URL` | the original installation's address (always set it) | Realm whose tokens the API accepts (issuer URL). Keycloak mode only. |
| `KANBAN_KEYCLOAK_URL` | the original installation's address (always set it) | Keycloak base URL for the admin API that lists the people (lane sync). Keycloak mode only. |
| `KANBAN_KEYCLOAK_REALM` | `elite` | Realm of the people. Keycloak mode only. |
| `KANBAN_KEYCLOAK_CLIENT_ID` | `cms-kanban-backend` | Confidential client with a service account that may view and query users. Keycloak mode only. |
| `KANBAN_KEYCLOAK_CLIENT_SECRET` | (none) | Secret of that client. Required in Keycloak mode. |
| `KANBAN_ROLE_CLIENT` | `cms-kanban` | Client whose client roles the server reads; its role `admin` makes a person an administrator. |
| `KANBAN_MCP_RESOURCE_URL` | the original installation's address (always set it); `http://localhost:8081/mcp` in dev mode | Public address of the MCP endpoint, reported to MCP clients as the protected resource. Set it to `https://<your host>/mcp`. |

The defaults name the original installation; set every Keycloak value for your own realm (see
[install-keycloak.md](install-keycloak.md)).

### Database

| Variable | Default | Meaning |
| --- | --- | --- |
| `KANBAN_DB_HOST` | `localhost` | MariaDB host (`db` in the example compose file). |
| `KANBAN_DB_PORT` | `3306` | MariaDB port. |
| `KANBAN_DB_NAME` | `kanban` | Database name. |
| `KANBAN_DB_USER` | `kanban` | Database user. |
| `KANBAN_DB_PASSWORD` | (none) | Password of that user. Required. |
| `KANBAN_DB_ROOT_PASSWORD` | (none) | Only read by the compose files (MariaDB root password, used for backups). Fixed at the first start of MariaDB. |

The schema is created and extended by the backend itself at start (Hibernate `update`).

### Board

| Variable | Default | Meaning |
| --- | --- | --- |
| `KANBAN_HTTP_PORT` | `8081` | HTTP port of the backend. |
| `KANBAN_TIME_ZONE` | `Europe/Vienna` | Time zone of the board: which calendar day is "today" for due dates and overdue cards. |
| `KANBAN_DEFAULT_LANGUAGE` | `de` | `en`, `de`, `fr`, `it`, `es` or `uk`: the web client's language when the browser names none of them, and the language of mails to people whose language is not known yet. |
| `KANBAN_DEFAULT_BOARD` | `cms` | The installation's default board: always stored, cannot be deleted, the board of a card created without a board, and where the old wall address `/?kiosk=1` leads (`defaultBoard` of `GET /api/access`). Empty counts as `cms`. A name that breaks the board name rules (1 to 32 of `a-z`, `0-9`, `-`, not starting with `-`, not reserved) stops the backend at start. When the value changes, the former default board stays as an ordinary board and can be deleted once it has no open cards. |
| `KANBAN_MERGE_DOMAINS` | `elite-zettl.at,cms-building.at,unterrainer.info` | Keycloak mode: ordered, comma-separated mail domains; accounts with the same first and last name on these domains are one person with one lane, the first domain wins. Empty means the default; to switch merging off set a domain nobody uses. See [rest-api.md](rest-api.md#one-person-several-accounts). |

### E-mail notifications

Optional; without `KANBAN_SMTP_HOST` no mail is sent and nothing is recorded. Details in
[email-notifications.md](email-notifications.md).

| Variable | Default | Meaning |
| --- | --- | --- |
| `KANBAN_SMTP_HOST` | (none: off) | SMTP server. |
| `KANBAN_SMTP_PORT` | `587` | SMTP port. |
| `KANBAN_SMTP_START_TLS` | `OPTIONAL` | `DISABLED`, `OPTIONAL` or `REQUIRED`. |
| `KANBAN_SMTP_TLS` | `false` | `true` for TLS from the first byte (usually port 465). |
| `KANBAN_SMTP_USER` | (none) | SMTP user; unset for a relay without authentication. |
| `KANBAN_SMTP_PASSWORD` | (none) | SMTP password. |
| `KANBAN_MAIL_FROM` | (none) | Sender address, for example `TeamLanes <kanban@example.com>`. |
| `KANBAN_PUBLIC_URL` | the original installation's address (always set it); `http://localhost:8080` in dev mode | Address of the web client, used for the links in mails. |

In a compose file, list the SMTP variables without a value (`- KANBAN_SMTP_HOST`) when they may be missing from
`.env`: an empty SMTP host stops Quarkus at start, an unset one does not.

`KANBAN_MAIL_LANGUAGE` is no longer read; the backend logs a warning when it is set. Use `KANBAN_DEFAULT_LANGUAGE`.

## Web client (`web` service)

| Variable | Default | Meaning |
| --- | --- | --- |
| `KANBAN_AUTH_ORIGIN` | (empty) | Origin of the sign-in server, for example `https://auth.example.com`. It only widens the Content-Security-Policy so the browser may talk to Keycloak; empty is right for open mode. |
| `KANBAN_PUBLIC_URL` | (empty) | Address of the installation without trailing slash, for example `https://kanban.example.com`. The help pages (`/help/`), the guide for LLM tools (`/ai`) and the start page name it; empty, they name the address they were requested with (scheme from `X-Forwarded-Proto`). |

The web client takes the access mode, realm and client id from the backend (`GET /api/access`), so one image serves
every installation.
