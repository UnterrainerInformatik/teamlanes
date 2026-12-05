# E-mail notifications

The server can tell a person by e-mail when **someone else** assigns a card to them or changes a card they are
responsible for, so people who rarely look at the wall dashboard still notice. The feature is optional per
installation (it needs an SMTP server) and per person (a switch in the user menu, on by default). Code:
package `at.elitezettl.kanban.notification`.

## When it is available

Mail is available only when both hold:

- `KANBAN_SMTP_HOST` is set (not empty), and
- the access mode is Keycloak (in open mode people managed in the app have no reliable e-mail address).

Otherwise the server records nothing, sends nothing, and `GET /api/me/notifications` answers `available: false`;
every other behaviour is as without the feature. The startup log says which case applies
(`E-mail notifications on: SMTP host …` or `E-mail notifications off: …`) and warns when `KANBAN_MAIL_FROM` is
missing. A person additionally needs an e-mail address on their lane (in realm `elite` the user name is the address).

Card operations never wait on SMTP and a broken mail server never fails a card write or the health checks: changes
are written into a table after the card's transaction committed, and a scheduled job sends them later.

## What causes a notification

The assignee of a card is notified when a person **other than the assignee**

| Change | Kind | Who gets it |
| --- | --- | --- |
| creates the card with them as assignee | `ASSIGNED` | the assignee |
| moves or assigns the card into their lane (drag and drop, `move`, `PATCH` with `assignee`) | `ASSIGNED` | the new assignee |
| moves or assigns the card to another person or to `Offen` | `UNASSIGNED` | the previous assignee (naming the new one or `Offen`) |
| changes the text | `TEXT` | the assignee |
| changes the due date | `DUE` | the assignee |
| changes the priority | `PRIORITY` | the assignee |
| finishes the card | `DONE` | the assignee |
| reopens the card | `REOPENED` | the assignee |
| deletes the card | `DELETED` | the assignee |

- The acting person is the caller as recorded for writes: the main account of the person, whether the change comes
  from the web client, the REST API or an MCP tool. A change by the assignee themself never notifies anyone, also when
  an LLM tool makes it on their behalf.
- Reordering within the same lane notifies nobody. A `PATCH` that changes several fields gives several kinds; one
  that also changes the assignee gives only `ASSIGNED` / `UNASSIGNED`.
- Cards of every board count. Cards in `Offen` notify nobody (they have no owner).
- Not notified: a person without an e-mail address, a disabled or merged lane, a person whose switch is off.

## Batching

```mermaid
sequenceDiagram
  participant L as Lena (web/REST/MCP)
  participant C as CardService
  participant R as NotificationRecorder
  participant DB as notification_pending
  participant S as NotificationSender (every minute)
  participant M as SMTP
  L->>C: move card to Georg
  C-->>R: CardNotice (after commit)
  R->>DB: insert row for Georg (actor Lena)
  S->>DB: Georg quiet for 5 min, or first row 30 min old?
  S->>M: one mail, rows grouped by card
  S->>DB: delete sent rows
```

- `CardService` fires a `CardNotice` for each notifiable write; `NotificationRecorder` observes it after the commit
  (`AFTER_SUCCESS`, so rolled-back writes leave nothing) and writes one row per recipient and kind into
  `notification_pending`, with the card title and board as they were at that moment (a deleted card keeps its title)
  and the card's text, due date and priority before and after the change (`text_before` … `priority_after`). The mail
  is built from these snapshots only, never from the live card, so it stays right after the card was deleted or
  changed again.
- `NotificationSender` runs every minute (`kanban.notification.interval`). For each person it sends one mail when no
  new row arrived for the quiet period (`kanban.notification.quiet`, default `PT5M`) or the oldest row is older than
  the maximum delay (`kanban.notification.max-delay`, default `PT30M`). A burst of edits gives one mail; a steady
  stream gives a mail at least every 30 minutes.
- Rows of one card are merged into one entry listing every kind and every acting person. A card that was changed and
  changed back is still listed.
- Rows are deleted only after the SMTP server took the mail. A failed mail is tried again on the next run; rows older
  than 24 hours are dropped with a warning in the log. The rows live in the database, so they survive a restart.
- Only one backend instance runs, so there is no cross-node locking.

## Content and language

![A notification mail with change marks](images/notification-mail.png)

- From `KANBAN_MAIL_FROM` to the person's e-mail address, with a plain-text and an HTML part
  (`src/main/resources/templates/notification.txt` / `.html`).
- Subject: product name and number of cards, e.g. `TeamLanes: 2 Karten geändert`.
- Per card: the title (first line of the text), the board, what happened and by whom (`zugewiesen von Lena Gruber`,
  `Fälligkeit geändert von …`), **the whole card**: the rest of its text, its due date (`kein Termin` for a parked
  card) and its priority, and a link `${KANBAN_PUBLIC_URL}/<board>`, e.g. `https://kanban.example.com/cms`. The card
  is shown as it is after the last collected change; a deleted card as it was deleted, a finished one as it was
  finished.
- A closing sentence says the mails can be switched off in the user menu (`E-Mail bei Änderungen`).
- Rows collected before the server recorded card contents (before the update that added them) show the title only.

**Privacy:** the mail contains the full card text. Mails go only to the Keycloak address of the person responsible
for the card (or the one it was taken from), and each person can switch them off. Do not put anything into a card
that must not leave the board by mail.

### Change marks

When the text, due date or priority changed, the entry compares the card before the **first** collected change of
that card with the card after the **last** one (so several edits by several people show up as one comparison):

| What | HTML part | Plain-text part |
| --- | --- | --- |
| added line | green background, green bar | `+ line` |
| removed line | struck through, red background, red bar, in its old place | `- line` |
| unchanged line | as on the board | `  line` (two spaces) |
| checkbox only ticked / unticked | shown once in its new state, green, with `abgehakt` / `Haken entfernt` | `+ - [x] line (abgehakt)` |
| due date, priority | old value struck through, new value bold on green | `12.12.2026 → 19.12.2026` |

- Lines are compared as whole lines (`LineDiff`: longest common subsequence after trimming the common beginning and
  end; above 2 000 differing lines the middle is shown as removed and added). A changed line is the old line removed
  followed by the new one added; there are no word-level marks.
- The title line is left out of the body when it did not change (the header shows the title); a changed title appears
  as the old title removed and the new one added.
- A card changed and changed back within one mail is listed with `Am Ende unverändert: …` and no marks. Cards that
  were only assigned, given away, reopened, finished or deleted show no marks.
- Above 60 lines the text is shortened: the changed lines with two unchanged lines around each, `…` between the
  pieces, or without changed lines the first 20 lines; then `Gekürzt. Die ganze Karte steht am Board.`
- Colour is never the only mark: removed lines are struck through, the plain-text part has `+` / `-`, ticked lines a
  label.

### Card text in the HTML part

`MailMarkdown` renders the text with the Markdown subset of the web client (see
[web-client.md](web-client.md) and the web-markdown spec): bold, italic, `==` highlights in the eight colours (the
light-theme colours), bullets, numbered items, checkboxes as `☐` / `☑`, links, headings (never larger than the
card title), inline code and fenced code blocks. Differences from the board: only `https://`, `http://` and
`mailto:` addresses become links, checkboxes are characters, and all styling is inline so Outlook, Gmail and
Thunderbird show it. Every line is escaped first, so HTML in a card text (`<img …>`, `<script>`) is shown as text and
never loads anything. The plain-text part shows the text as written.

Languages: English, German, French, Italian, Spanish, Ukrainian (typed Qute message bundles `NotificationMessages*`;
the Ukrainian subject follows the Ukrainian plural, `1 картку` / `3 картки` / `5 карток`). A mail is written in the
language of the person's most recent request to `/api/me/notifications` whose `Accept-Language` names one of these
(the web client sends its interface language when it loads the switch after sign-in); otherwise, for example in the
first mail to someone who never opened the web client, in the installation's default language
`KANBAN_DEFAULT_LANGUAGE` (default `de`, shared with the web client, see [web-client.md](web-client.md#languages)).

## The per-person switch

`GET /api/me/notifications` answers `{"available": <bool>, "enabled": <bool>}`; `PUT /api/me/notifications` with
`{"enabled": <bool>}` sets the switch and answers the same (see [rest-api.md](rest-api.md#e-mail-notifications)).

- On by default; stored in `notification_setting` under the main account's user name, so it applies to every account
  and browser of the person. No row means on, with the default language.
- Switching off drops the person's collected, not yet sent notifications.
- `PUT` answers `409` when the feature is not available to the caller (no SMTP host, open mode, or no e-mail address).
- The web client shows the switch `E-Mail bei Änderungen` in the section `Benachrichtigungen` of the user menu (see
  [web-client.md](web-client.md#user-menu)). There is no MCP tool for it.

## Settings

| Variable | Content | Default |
| --- | --- | --- |
| `KANBAN_SMTP_HOST` | SMTP server; unset switches the feature off | (none) |
| `KANBAN_SMTP_PORT` | SMTP port | `587` |
| `KANBAN_SMTP_START_TLS` | STARTTLS: `DISABLED`, `OPTIONAL` or `REQUIRED` | `OPTIONAL` |
| `KANBAN_SMTP_TLS` | `true` for TLS from the first byte (usually port 465) | `false` |
| `KANBAN_SMTP_USER` | SMTP user name; unset for a relay without authentication | (none) |
| `KANBAN_SMTP_PASSWORD` | SMTP password (a secret) | (none) |
| `KANBAN_MAIL_FROM` | Sender address, e.g. `TeamLanes <kanban@example.com>` | (none; the relay will most likely refuse) |
| `KANBAN_PUBLIC_URL` | Address of the web client, for the board links | the original installation's address (always set it); dev: `http://localhost:8080` |
| `KANBAN_DEFAULT_LANGUAGE` | Default language of the installation, also of mails to people whose language is not known: `en`, `de`, `fr`, `it`, `es`, `uk` (replaces `KANBAN_MAIL_LANGUAGE`, which is no longer read; the backend warns when it is still set) | `de` |

Leave a variable out rather than setting it to an empty value: Quarkus refuses an empty `KANBAN_SMTP_HOST` at
startup (`quarkus.mailer.host is defined as the empty String`). A compose file should therefore list the mail
variables without a value, so one that is missing from `.env` is not set in the container at all.

The batching intervals are plain properties in `application.properties` (`kanban.notification.interval`, `.quiet`,
`.max-delay`); tests set the interval to `off` and call the sender directly with a fixed clock, and use the Quarkus
mock mailer. Every setting is also listed in [configuration.md](configuration.md).

## Relay tips

- Use a sender address of a domain the relay is allowed to send for, and make SPF/DKIM of that domain cover the relay;
  otherwise the mails land in spam or are refused.
- Microsoft 365: `smtp.office365.com`, port `587`, `KANBAN_SMTP_START_TLS=REQUIRED`, a licensed mailbox (or shared
  mailbox with SMTP AUTH enabled for it) as user and sender; SMTP AUTH must be allowed for that mailbox.
- A company relay that accepts the server by IP: set only host, port and sender, leave user and password unset.
- Port 465 (implicit TLS): `KANBAN_SMTP_PORT=465`, `KANBAN_SMTP_TLS=true`, `KANBAN_SMTP_START_TLS=DISABLED`.
- When a mail fails, the log of the backend names the address and the SMTP error, and the mail is tried again every
  minute for 24 hours.

## Test mail

An administrator (client role `admin` of `cms-kanban`) checks the SMTP settings from the user menu: `Verwaltung` →
`Test-Mail …` sends one mail to an address of their choice (`POST /api/admin/test-mail`, see
[rest-api.md](rest-api.md#administration)). The dialog shows `Testmail an <address> verschickt.` when the mail server
accepted it, or the mail server's reply when not (`502`), for example a refused sender; without `KANBAN_SMTP_HOST` it
says that mail is not available. The test mail is not a notification and is not retried.

## Trying it locally

`docker compose --profile mail up -d` starts Mailpit next to MariaDB: SMTP on `127.0.0.1:1025`, inbox on
`http://localhost:8025`. Then:

```bash
KANBAN_SMTP_HOST=localhost KANBAN_SMTP_PORT=1025 KANBAN_SMTP_START_TLS=DISABLED \
  KANBAN_MAIL_FROM=kanban@localhost ./mvnw quarkus:dev
```

To see a mail, change a card of another person with your account (or vice versa) and wait for the quiet period, or
start the backend with a shorter quiet period (`KANBAN_NOTIFICATION_INTERVAL=5s KANBAN_NOTIFICATION_QUIET=PT5S`, plus
the variables above). `http-auto/notification-mail.http` does that end to end: it creates a card for another person,
edits it, reads the mail through the Mailpit API (`GET http://localhost:8025/api/v1/messages`) and checks the change
marks in both parts.
