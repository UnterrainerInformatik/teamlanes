# REST API

Every feature of cms-kanban is reachable over this API; the web client is one consumer of it, LLM tools are another.
The machine-readable description is the OpenAPI document at `/q/openapi` (no token needed); Swagger UI runs at
`/q/swagger-ui` in dev mode only.

- Base URL: `http://localhost:8081` locally; in production the web client's host, as API and web client share one
  origin behind the reverse proxy (see [operation.md](operation.md)).
- **Keycloak mode** (the default): every path under `/api` except `/api/access` needs
  `Authorization: Bearer <access token>` of realm `elite`, client `cms-kanban` (see
  [authentication.md](authentication.md)). Without a valid token the answer is `401` with no body.
- **Open mode** (`KANBAN_AUTH_MODE=open`): no path needs a token. A request may name the person it acts for in the
  header `X-Kanban-Person: <username>`; without it the caller is anonymous (see
  [authentication.md](authentication.md#the-caller-x-kanban-person)). `GET /api/access` tells a client which mode
  it talks to.
- JSON in and out, timestamps ISO 8601 in UTC.
- User names in realm `elite` are e-mail addresses. They are used as they are wherever the API speaks of a person
  (`assignee`, `createdBy`, `doneBy`, `?assignee=`; URL-encode them in the query string). People added in open mode
  have a user name derived from their name (`anna-berger`).

## Endpoints

| Method and path | Body | Answer | Purpose |
| --- | --- | --- | --- |
| `GET /api/board?board=&kiosk=` | | `200` board, `400` | The view of one board: lanes in order with their open cards, see [boards](#boards) |
| `GET /api/board/events?board=&kiosk=` | | SSE stream | The same view again after every change, see [live-updates.md](live-updates.md) |
| `GET /api/boards` | | `200` board list | Every stored board, also empty ones, see [boards](#boards) |
| `PUT /api/boards/{name}` | | `201` / `200` board, `400` | Create a board before its first card, see [boards](#boards) |
| `DELETE /api/boards/{name}` | | `204`, `400`, `404`, `409` | Delete a board without open cards, see [boards](#boards) |
| `GET /api/boards/{name}/access` | | `200` access, `400`, `404` | The role that protects the board and its holders, see [protected boards](#protected-boards) |
| `PUT /api/boards/{name}/access` | `{"role"}` | `200` access, `400`, `404`, `409` | Protect a board with a role (also one with cards; `409` only in open mode), change or remove it, see [protected boards](#protected-boards) |
| `GET /api/lanes` | | `200` lane list | All lanes, for name mapping and person pickers |
| `POST /api/lanes/sync` | | `200` lane list, `403`, `409`, `503` | Read the realm's users and the board role holders now (administrators only); `409` in open mode |
| `POST /api/people` | person | `201` lane + `Location`, `400`, `409` | Add a person (open mode), see [people in open mode](#people-in-open-mode) |
| `PATCH /api/people/{username}` | person | `200` lane, `400`, `404`, `409` | Rename a person or change the e-mail (open mode) |
| `DELETE /api/people/{username}` | | `204`, `404`, `409` | Remove a person: the lane turns inactive (open mode) |
| `GET /api/cards?assignee=&board=` | | `200` card list, `400` | Open cards, optionally of one lane and of one board |
| `GET /api/cards/done?board=&createdBy=&assignee=&q=&from=&to=&limit=&offset=` | | `200` `{cards, total}`, `400` | Done cards, newest finished first, filtered and paged, see [done cards](#done-cards) |
| `GET /api/cards/{id}` | | `200` card, `404` | One card, open or done |
| `POST /api/cards` | create | `201` card + `Location` | New open card in its lane, placed by priority and due date |
| `PATCH /api/cards/{id}` | patch | `200` card, `409` | Change `text`, `dueDate`, `priority`, `assignee` |
| `DELETE /api/cards/{id}` | | `204` | Delete for good (card created by mistake) |
| `POST /api/cards/{id}/move` | move | `200` board | Assign to a person or `Offen`, reorder within a board's view |
| `POST /api/cards/{id}/done` | | `200` card, `409` | Finish; the card leaves the board |
| `POST /api/cards/{id}/reopen` | | `200` card, `409` | Undo finish |
| `POST /api/cards/{id}/read` | | `204`, `404` | Mark the card as read for the caller, see [read marks](#read-marks-unread-cards) |
| `GET /api/me/board?board=` | | `200` personal board, `400`, `409` | The caller's own lanes with their open cards of every board, see [personal board](#personal-board) |
| `GET /api/me/board/events?board=` | | SSE stream, `409` | The same again after every change, see [live-updates.md](live-updates.md) |
| `POST /api/me/lanes?board=` | lane name | `201` personal board, `400`, `409` | Add a personal lane at the end |
| `PATCH /api/me/lanes/{id}?board=` | lane name and/or position | `200` personal board, `400`, `404`, `409` | Rename or move a personal lane |
| `DELETE /api/me/lanes/{id}?board=` | | `200` personal board, `404`, `409` | Delete a personal lane; its cards go to the end of the first remaining lane |
| `POST /api/me/cards/{id}/place?board=` | place | `200` personal board, `400`, `404`, `409` | Move a card within the personal board; the team board stays as it is |
| `GET /api/me` | | `200` identity | Who the caller is (the main account for a secondary sign-in; open mode: the chosen person, or all `null`), whether they are an administrator (`admin`), and their client roles (`boardRoles`) |
| `GET /api/me/notifications` | | `200` notification setting | The caller's e-mail notification switch, see [e-mail notifications](#e-mail-notifications) |
| `PUT /api/me/notifications` | notification setting | `200` notification setting, `400`, `409` | Switch the caller's e-mail notifications on or off |
| `GET /api/access` | | `200` access | The mode (`keycloak` / `open`), in Keycloak mode where to sign in, and the installation's `defaultLanguage` and `defaultBoard`; no token in either mode |
| `GET /api/seasons` | | `200` season list | Seasons with their next window and extra dates, plus today's season, see [seasons](#seasons) |
| `PUT /api/seasons/{id}/extra-dates` | ISO date array | `200` season, `400`, `403`, `404`, `409` | Replace a season's extra dates (administrators only), see [seasons](#seasons) |
| `POST /api/admin/test-mail` | `{"to"}` | `200` `{sent, to}`, `400`, `403`, `409`, `502` | Send one test mail through the SMTP server (administrators only), see [administration](#administration) |

Open without a token in Keycloak mode: `/api/access`, `/q/health/live`, `/q/health/ready`, `/q/openapi`.

### Request bodies

```jsonc
// POST /api/cards
{
  "text": "Anruf Lidl (Gudrun) bis Fr 20.11.\nRückruf wegen Lieferschein", // required, 1..100000 chars after trimming
  "assignee": "sina.muster@cms-building.at",                          // optional; absent or null = Offen
  "dueDate": "2026-11-20",                 // optional, YYYY-MM-DD; absent or null = creation date + 7
  "priority": "high",                      // optional, normal | high | parked; absent or null = normal
                                           // parked: dueDate must be absent or null, else 400
  "board": "elektrik"                      // optional, a board name; absent or null = cms; never changes afterwards
}

// PATCH /api/cards/{id}: only the fields present change, all or none of them
{
  "text": "Anruf Lidl (Gudrun)\nNummer im CRM",
  "dueDate": null,                                 // null resets to today + 7 (parked: stays empty)
  "priority": "normal",                            // a change moves the card into the other block; parked <-> not: see parked cards
  "assignee": "georg.huber@cms-building.at" // a different lane moves the card by due date; null = Offen
}                                                  // a "board" field is ignored: the board of a card never changes

// POST /api/cards/{id}/move
{
  "assignee": null,  // required: exact user name of an active lane, or null for Offen
  "position": 0,     // optional, zero-based in the lane as board `board` shows it, kept within the card's group
                     // and priority block; absent = placed by due date
  "board": "cms"     // optional, the board whose view `position` refers to; absent = the card's own board
}

// POST /api/me/lanes, PATCH /api/me/lanes/{id}
{
  "name": "Heute",   // POST: required; PATCH: optional. 1..40 chars after trimming, unique among the caller's
                     // lanes ignoring case (409 otherwise)
  "position": 0      // PATCH only, optional: 0-based target index, past the end = the end; PATCH needs one of the two
}

// POST /api/me/cards/{id}/place
{
  "laneId": 17,      // required: one of the caller's personal lanes (404 otherwise)
  "position": 0      // optional, 0-based among that lane's cards; absent or past the end = the end
}

// POST /api/people, PATCH /api/people/{username} (open mode only)
{
  "displayName": "Anna Berger",   // POST: required, 1..80 chars after trimming, unique among active people
                                  // (ignoring case); PATCH: absent or null keeps the name
  "email": "anna@example.com"     // optional; absent or null: none (POST) / unchanged (PATCH); "" removes it
}

// PUT /api/me/notifications
{
  "enabled": false   // required, a boolean
}
```

Other fields in a body are ignored, in particular every server-owned card field below. The one exception is the
removed `staleAfterDays`: `POST` and `PATCH` answer it (any value, `null` too) with `400` naming `staleAfterDays`, so
an old client does not lose the deadline it meant to set without noticing (see [due date](#due-date)).

### Card

```json
{
  "id": 42,
  "text": "Anruf Lidl (Gudrun) bis Fr 20.11.\nRückruf wegen Lieferschein",
  "title": "Anruf Lidl (Gudrun) bis Fr 20.11.",
  "board": "cms",
  "assignee": "sina.muster@cms-building.at",
  "position": 0,
  "priority": "normal",
  "ageDays": 3,
  "overdue": false,
  "dueDate": "2026-11-20",
  "dueInDays": 2,
  "checklistTotal": 0,
  "checklistDone": 0,
  "unread": false,
  "personalLane": "Wartet",
  "done": false,
  "createdAt": "2026-11-15T08:12:00Z",
  "createdBy": "georg.huber@cms-building.at",
  "createdByName": "Georg Huber",
  "updatedAt": "2026-11-17T14:03:11Z",
  "updatedBy": "georg.huber@cms-building.at",
  "doneAt": null,
  "doneBy": null,
  "lastAssignee": null,
  "lastAssigneeName": null
}
```

- `title` is the first non-blank line of `text`, trimmed, at most 4000 characters. The first line is a short title;
  details may follow below it and are extended by editing the text (`PATCH`), not by a log or dated entries.
  `text` is stored as a CLOB (`longtext`); the 100000-character bound only guards against accidental pastes.
- `board` is the board the card was created on (see [boards](#boards)); it never changes. Cards inside a board
  snapshot carry one more field, `foreign`: `true` when the card belongs to another board than the one shown. Card
  answers outside a snapshot have no `foreign`.
- `assignee` is `null` for `Offen`. For a done card it is the last assignee, which reopen goes back to.
- `lastAssignee` and `lastAssigneeName` name the person whose lane a done card was in when it was finished (the main
  account for a secondary account's lane); both are `null` for an open card and for a card finished in `Offen`.
  Reopening clears them.
- `position` is `null` for a done card.
- `dueDate` is a calendar date without time and the card's one deadline; every card that is not parked has one (see
  [due date](#due-date)). Any valid date is accepted, also one in the past. `dueInDays` and `overdue` are
  server-owned, see [days until due](#days-until-due) and [overdue cards](#overdue-cards).
- `priority` is `normal`, `high` or `parked`; high cards stand above the normal ones of their lane, parked cards below
  them (see [ordering within a lane](#ordering-within-a-lane)). For a parked card `dueDate` and
  `dueInDays` are `null` and `overdue` is always `false` (see [parked cards](#parked-cards)). Clients must cope with a
  third value and with these `null` fields.
- `checklistTotal` and `checklistDone` are server-owned, see [checklist counts](#checklist-counts).
- `unread` is server-owned and relative to the caller, see [read marks](#read-marks-unread-cards).
- `personalLane` is server-owned: the name of the assignee's personal lane the card stands in, or the assignee's first
  lane (the inbox) when the card has not been placed, see [personal board](#personal-board). `null` for `Offen` and
  for a done card; also `null` when the assignee has never opened the personal board.
- `createdBy`, `createdByName`, `updatedBy`, `doneBy` come from the caller's token, never from the body. When the
  caller signs in with a secondary account of a person (see [one person, several accounts](#one-person-several-accounts)),
  they name the main account.

### Lane and board

```json
{
  "kind": "PERSON",
  "username": "sina.muster@cms-building.at",
  "firstName": "Sina",
  "lastName": "Muster",
  "displayName": "Sina Muster",
  "email": "sina.muster@cms-building.at",
  "active": true,
  "colorIndex": 7,
  "openCardCount": 2,
  "quickPickRank": 1
}
```

`quickPickRank` is only in `GET /api/lanes` (see [quick-pick ranking](#quick-pick-ranking)). The lane `Offen` has `kind: OPEN`, `username: null`, `colorIndex: null` and `displayName: "Offen"`. `displayName` of a person is first and
last name, or the user name when both are empty.

The board is `{"board": "cms", "focus": true, "lanes": [...], "overdueCardCount": 1, "unreadCardCount": 2,
"season": "christmas", "generatedAt": "..."}`; `season` is today's season id or `null` (see [seasons](#seasons)); each lane is a lane as above plus `cards`, its open cards in order (cards of the board first,
then those of other boards, see [boards](#boards)). With `focus` true, `openCardCount` of a lane, `overdueCardCount` and
`unreadCardCount` count only the board's own cards; otherwise all cards of the snapshot. `unreadCardCount` counts the
open cards with `unread` true for the caller.

## Boards

Every card belongs to exactly one board, a short name such as `cms`, `elite` or `elektrik`, kept on the card (column
`card.board`). There is no membership per board, and a board is open to every signed-in user unless it is
[protected by a role](#protected-boards): a board gives focus, not separation, unless it is protected.

The server keeps the list of boards in table `board` (`name`, `created_at`, `created_by`; entity `BoardEntity`). A
board is stored when its first card is created (`POST /api/cards` or the MCP tool `create_card`) or with
`PUT /api/boards/{name}`, and stays until it is deleted, also while it has no open cards. Reading never stores a
board: `GET /api/board`, its event stream and `GET /api/cards?board=` answer for any valid name (an empty snapshot
for an unknown one), so a typo in `Board öffnen` leaves nothing behind. The installation's default board always exists: `cms`, or the board named by `KANBAN_DEFAULT_BOARD` (see
[configuration.md](configuration.md#board)). It cannot be deleted (`409`), and a card created without `board`, as well
as `GET /api/board` and its event stream without `board`, use it. After the variable changes, the former default board
stays as an ordinary board.

```mermaid
stateDiagram-v2
    [*] --> Stored: first card / PUT
    Stored --> Stored: cards created, done, reopened
    Stored --> [*]: DELETE (no open cards, not cms)
    note right of Stored: done cards keep their board name<br/>and belong to it again when it comes back
```

- **Names:** 1 to 32 characters of `a-z`, `0-9` and `-`, starting with a letter or a digit. Reserved, because they are
  paths of the app or the proxy: `api`, `mcp`, `q`, `ai`, `help`, `assets`, `boards`, `done`. Every endpoint answers a name
  that breaks these rules (uppercase included) with `400` naming `board`. The rule lives in `board/BoardName`
  (server) and `Routing.kt` (client).
- **Board of a card:** set on create (`board` in `POST /api/cards`, default `cms`), never changed afterwards; `PATCH`
  and `move` ignore a `board` value for the card. Cards from before boards exist belong to `cms`.
- **`GET /api/boards`** lists every stored board the caller may see, also those without open cards,
  `[{"name": "cms", "openCardCount": 12, "myOpenCardCount": 2, "deletable": false, "role": null}, …]`, ordered by
  name. `role` is the role that protects the board (`null`: public).
  `myOpenCardCount` counts the board's open cards in the caller's lane (a secondary account counts as its main account;
  0 for a caller without a person). `deletable` is `true` when the board has no open cards and is not `cms`. The MCP
  tool `list_lanes` returns the same list as `boards`.
- **`PUT /api/boards/{name}`** stores the board and answers `201` with its entry as in the list; for a stored board it
  answers `200` with its entry and changes nothing. An invalid name is `400` naming `board`.
- **`DELETE /api/boards/{name}`** removes a board without open cards: `204`. `409` naming `board` while it has open
  cards and for `cms`, `404` for a valid name that is not stored, `400` for an invalid name. Its done cards stay
  unchanged with their `board` value (`GET /api/cards/{id}` and the done-cards search still find them); a new card on
  that name stores the board again. Deleting and creating a card take the same `BoardLock`, so a board is never deleted
  while it has an open card. Both writes fire `BoardChanged`.
- **Take-over at startup** (`BoardTakeover`): `cms` and every board with open cards are stored if missing, creator
  `system`. Boards whose cards were all done before this table existed are not brought back.
- **`GET /api/cards?board=elektrik`** returns the open cards of that board only; combinable with `assignee`.

### Protected boards

A board can be protected by one client role of `cms-kanban` (see
[authentication.md](authentication.md#protected-boards-client-roles-per-board) for the Keycloak side). The caller holds a
role when the access token lists it in `resource_access.cms-kanban.roles`; `GET /api/me` shows them as `boardRoles`.
The role is kept in table `board_access` (`board`, `role`, audit fields; entity `BoardAccessEntity`); a board without
a row is public.

- **`GET /api/boards/{name}/access`** answers `{"board": "accounting", "role": "accounting", "members": [...]}`:
  `members` are the user names (main accounts) of the people who hold the role, read from Keycloak. A public board has
  `role` `null` and no members. A protected board answers only holders of its role; everybody else gets `404`.
- **`PUT /api/boards/{name}/access`** with `{"role": "accounting"}` protects the board, `{"role": null}` makes it
  public again; the answer is the same as for `GET`. Rules:
  - a public board can be protected whether or not it has cards; a board that is not stored yet is stored;
  - its cards, open or done, keep their assignees; from then on they follow the rules below, so an assignee without
    the role no longer sees them (board, own lane on other boards, personal board, `GET /api/cards/{id}` `404`) until
    a holder reassigns them;
  - the caller must hold the new role (`400` naming `role`, also for a name that breaks the rules);
  - the role of a protected board is changed or removed only by a holder of it (`404` for everybody else);
  - `409` in open mode.
  A change sends a new snapshot to the open streams; a team board stream of a user without the new role is closed
  instead, and its reconnect gets `404`.
- **Invisible without the role:** `GET /api/board`, its stream, `GET /api/cards?board=`, `POST /api/cards`,
  `PUT`/`DELETE /api/boards/{name}` and every endpoint with the id of one of its cards (open or done) answer `404`;
  `GET /api/boards`, `GET /api/cards`, the done-cards search, the cards of other boards in person lanes,
  `openCardCount` and `quickPickRank` in `GET /api/lanes`, every count of a snapshot, the personal board and every MCP
  tool leave its cards out. Each event stream applies the roles of the token it was opened with. Board names are not
  secret: a `404` on create tells that the name is taken.
- **Wall screens:** with `kiosk=1` the cards of a protected board appear only when the requested board is that board,
  so a wall screen of `cms` never shows accounting cards in person lanes, even when its account holds the role.
- **Assignees:** a card of a protected board goes only to a holder of its role, on create, patch and move (`400`
  naming `assignee`). Cards assigned before a person lost the role stay assigned and hidden from that person until a
  holder reassigns them. E-mail notifications about the card go only to holders.
- **Delete:** a holder may delete a protected board like any other; the `board_access` row stays, so its done cards
  stay hidden from others and the board is protected again when it is stored again. To remove the protection for
  good, make the board public first.
- Every snapshot carries `role`, so clients can mark a protected board.

```mermaid
flowchart TD
    R[Request naming board B or a card of B] --> P{B protected?}
    P -- no --> OK[answer as usual]
    P -- yes --> H{token lists the role of B?}
    H -- yes --> K{kiosk view of another board?}
    K -- no --> OK
    K -- yes --> HIDE[leave B's cards out]
    H -- no --> NF[404 / leave B's cards out]
```

### The view of a board

`GET /api/board?board=<name>` (default `cms`) and the event stream with the same parameters compute everything the
board shows on the server:

1. `focus` is `true` when the board has at least one open card.
2. Lanes: `Offen`; the caller's own lane, right after `Offen`, also when it is empty (left out with `kiosk=1`, the wall
   screen's view, a display hint, not a permission); every other person lane with at least one open card of this
   board, in lane order.
3. `Offen` holds only the unassigned open cards **of this board**, in lane order: every board has its own `Offen`.
   Unassigned cards of other boards are not part of the snapshot and never count.
4. Each shown person lane holds **all** its open cards: first those of this board, then those of other boards, each
   part in the lane order. Every card carries `foreign` (`board` differs from the requested one).
5. Counts as above: with `focus` only the board's own cards, otherwise all cards in the snapshot.

So an empty board such as `/georg` is a personal view: an empty `Offen` and the caller's lane with all their cards,
none of them counted apart. The web client greys the `foreign` cards only while `focus` is true.

```mermaid
flowchart LR
  lane["one order per lane<br/>A(elektrik) B(cms) C(elektrik)"] --> cms["view of cms<br/>B | A C (foreign)"]
  lane --> el["view of elektrik<br/>A C | B (foreign)"]
```

### Moving within a view

There is still **one order per lane**; a board view is a stable partition of it. `POST /api/cards/{id}/move` with
`board` reads `position` in the lane as that board shows it. The server clamps the position to the card's group
(this board's cards, or the foreign ones) and to its priority block, then maps it back: in the lane order the card
stands directly before the card that follows it in the view, or directly after the card before it when nothing of
its group follows. All other cards keep their relative order, so every other board's view stays as it was. A foreign
card therefore cannot be dropped among the board's own cards; it lands at the nearest end of its group. A foreign
card moved into `Offen` becomes unassigned on its own board (the board of a card never changes): it leaves the view it
was moved in and shows up in `Offen` of its own board. The answer is the snapshot of that board. Without `board` the view of the card's own board is used.

## Lanes: which exist, which are shown

- Keycloak mode: one lane per user of realm `elite` (service accounts excluded), read from Keycloak at start-up,
  every 10 minutes and on `POST /api/lanes/sync`, which also reads the holders of the roles that protect boards
  again and is reserved to administrators (`403` otherwise). No role is needed for a lane. Open mode: one lane per person added with
  `POST /api/people` (see [people in open mode](#people-in-open-mode)); nothing is synced.
- A user that is disabled or gone gets `active: false`: it takes no new cards (`400`), its open cards stay.
- **`GET /api/lanes`** lists `Offen`, every active lane (also empty ones) and inactive lanes that still hold open
  cards. This is the list an LLM maps a spoken name against, and the list a person picker shows.
- **A board view** shows `Offen` always (with that board's unassigned cards only), the caller's own lane (not in the kiosk view) and every other person lane
  only while it holds an open card of that board (see [the view of a board](#the-view-of-a-board)). To give an empty
  lane its first card, create or move the card with that lane's `username`.
- Order: `Offen` first, then person lanes by display name, case-insensitive.
- **Colour:** every person lane has a `colorIndex` from 0 to 11, the same in `GET /api/lanes` and on the board. The
  sync gives the lanes without one an index, one after the other in lane order. For each it considers the indices
  used by the fewest active lanes (so colours repeat only with more than 12 people) and among those picks the one
  whose colour is farthest from the colours of the lane's neighbours: the nearest active, unmerged person lane with
  an index before it and after it in lane order (`Offen` and lanes without an index do not count). The distance is
  measured in OKLab between the light-theme accents (`lane/LanePalette`, kept equal to the client's
  `theme/LaneColors.kt` by `LanePaletteTest`), the smaller one when there are two neighbours; the lowest index wins
  among equals. Once given, the index never changes (rename, deactivation, empty periods, restarts, lanes added
  before or after it). Clients map the index to their own shades; `null` means neutral.

### Quick-pick ranking

`GET /api/lanes` gives the active person lanes with the most open cards a `quickPickRank` from 1 to 6: most open
cards first, ties in lane order, at most six, lanes without open cards never. `Offen`, inactive lanes and all others
have `null`; done cards do not count. The list stays in lane order. The card dialog of the web client turns the
ranked lanes into one-click buttons.

The server resolves no nicknames and no fuzzy names. `assignee` must be an exact `username` from `GET /api/lanes`
(or of a secondary account, see below).

### One person, several accounts

Keycloak mode only; open mode merges nothing. Some people have one realm account per mail domain. The server treats them as **one person** with one lane:

- Merge domains: an ordered list, `kanban.person-merge.domains` (`KANBAN_MERGE_DOMAINS`, comma-separated), default
  `elite-zettl.at,cms-building.at,unterrainer.info`.
- Enabled accounts are one person when first and last name are equal, ignoring case, accents (`ß` = `ss`) and extra
  spaces, and all their e-mail domains are in the list. Accounts with an empty first or last name, without an e-mail
  or with another domain are never merged.
- The **main account** is the one whose domain comes first in the list (equal domains: the older lane). Only it has a
  lane in `GET /api/lanes` and on the board; the **secondary accounts** have none.
- On the sync that merges an account, its open cards move to the end of the main lane in their order, done cards
  whose last lane it was reopen into the main lane, and cards it created name the main account as creator.
- `assignee` with a secondary account's user name is accepted and lands in the main lane; the answer names the main
  account.
- Signed in with a secondary account, the caller **is** the main account: `GET /api/me` returns the main account's
  `username`, `displayName` and `email` (the roles stay those of the token), and every write records the main
  account.
- When the accounts no longer match (name changed, domain removed from the list, main account disabled), the next
  sync gives the secondary account its lane back, empty and with its old colour; cards stay where they are.

### People in open mode

In open mode no Keycloak is read; the people are kept by the server itself, each as a person lane exactly like a
realm user's (colour, order, quick-pick ranking, inactive handling). In Keycloak mode all three endpoints answer
`409` ("People come from Keycloak …").

- **`POST /api/people`** creates the person and answers `201` with the lane as `GET /api/lanes` lists it and
  `Location: /api/people/{username}`. The `username` is derived once from `displayName` and never changes: umlauts
  transliterated (`ä` → `ae`, `ß` → `ss`), accents dropped, lower case, every run of other characters one `-`,
  trimmed, a suffix `-2`, `-3` … when any lane (active or not) has it already, `person` when nothing is left
  (`Jürgen Weiß` → `juergen-weiss`, `  O'Brien  ` → `o-brien`).
- A `displayName` an active person has already (ignoring case) is `409`. The name of a removed person makes that
  person's lane active again, with its user name, colour and cards.
- **`PATCH /api/people/{username}`** changes `displayName` and/or `email`; user name and cards stay. `404` for an
  unknown user name, `409` when another active person has the new name.
- **`DELETE /api/people/{username}`** makes the lane inactive, as a disabled realm user's: its open cards stay, it
  takes no new cards (`400` on assign) and it leaves `GET /api/lanes` once it is empty. `204`, also when repeated.
- Every change sends a fresh snapshot to every open board stream.
- `POST /api/lanes/sync` answers `409` in open mode.

## Ordering within a lane

Open cards of a lane always have positions `0 .. n-1`. The cards with `priority` `high` form a block at the top, the
`normal` ones a block below it and the `parked` ones a block at the bottom; no card ever stands outside its block.

- A card that enters the high or the normal block without `position` (created, moved into the lane, reopened, or its
  priority changed) goes before the first card of the block that is due later, or due the same day and created after
  it. So each of these blocks is sorted by due date, then age, until somebody reorders it by hand. Changing only the
  due date does not move a card.
- A card that enters the parked block without `position` is placed by creation time, the oldest at the top.
- A card moved **with** `position` goes exactly there (drag and drop), within its block; a position outside the block
  means the nearest end of the block. This changes only the relative order.
- Finishing, deleting or moving a card away closes the gap.
- Every write that changes positions locks one row of table `board_lock` first, so concurrent writes are applied one
  after another and cannot produce duplicate positions. Concurrent edits of the same card are last-writer-wins.

```mermaid
sequenceDiagram
  participant C as Client
  participant R as CardResource
  participant S as CardService
  participant DB as MariaDB
  participant B as LiveUpdateBroadcaster

  C->>R: POST /api/cards/42/move {"assignee": "sina.muster@cms-building.at"}
  R->>S: move(42, body)
  S->>DB: SELECT … FROM board_lock FOR UPDATE
  S->>S: validate assignee (active lane), card open
  S->>DB: shift old lane: position > p  → position - 1
  S->>S: target position = within the card's priority block, before the first card due later
  S->>DB: shift new lane: position >= t → position + 1
  S->>DB: UPDATE card (lane, position)
  S->>S: fire BoardChanged
  DB-->>S: commit
  S-->>B: BoardChanged (after success)
  R->>DB: load board
  R-->>C: 200 board
  B-->>B: 200 ms later: snapshot to every stream
```

## Due date

Every card that is not parked has exactly one deadline, `dueDate`. There is no separate alarm: a card is
[overdue](#overdue-cards) from the day after its due date.

| Request | Result |
| --- | --- |
| create without `dueDate` | `dueDate` = creation date + 7 (`CardRules.DEFAULT_DUE_DAYS`) |
| create or patch with `dueDate` | that date, also one in the past (the card is overdue at once) |
| patch `dueDate: null` | `dueDate` reset to today + 7, like unparking |
| create or patch with `staleAfterDays` (any value, `null` too) | `400` naming `staleAfterDays`, nothing changes |

A changed `dueDate` does not move the card; an explicit position is what `move` is for.

**Breaking** (2026-12-03, `single-due-date-field`): the stale threshold `staleAfterDays` and the card field `stale`
are gone, `overdue` and the board's `overdueCardCount` replace `stale` and `staleCardCount`, and `dueDate: null`
resets to today + 7 instead of creation date + threshold. Earlier (2026-11-20, `card-deadline-and-priority`)
`dueDate: null` stopped removing the due date.

## Parked cards

A card with `priority` `parked` lies around without a deadline ("liegt noch rum"): no due date, never overdue. It is
the one exception to "every card has a due date"; the API sends `dueDate` and `dueInDays` as `null`.

| Request | Result |
| --- | --- |
| create with `priority` `parked` | card at the bottom of its lane, by creation time, due fields `null` |
| create or patch ending up parked, with a non-null `dueDate` | `400` naming `dueDate`, nothing changes |
| `dueDate: null` for a parked card | accepted (the web client sends `dueDate: null` when parking) |
| patch `{"priority": "parked"}` | due date dropped, card into the parked block by creation time |
| patch a parked card to `normal` / `high` without `dueDate` | `dueDate` = today + 7 |
| patch a parked card to `normal` / `high` with `dueDate` | that due date |

The resulting priority decides: the one sent, else the stored one. Unparking gives a fresh deadline, so an old card
does not turn overdue the moment it is picked up again.

**Rollback** to a version before `parked-cards-and-scrollbars`: it cannot read `PARKED` or a `NULL` due date, so run
`UPDATE card SET priority = 'NORMAL', due_date = CURDATE() + INTERVAL 7 DAY WHERE priority = 'PARKED'` first.

## Overdue cards

`overdue = open && not parked && dueInDays < 0`, computed on every read, so a card turns overdue at local midnight
after its due day. `ageDays` is the calendar days from the creation date to today, both in the board's time zone
(like `dueInDays`), no weekends; moving or reassigning a card does not reset it. `overdueCardCount` on the board
counts the overdue open cards. A client never computes `overdue`.

## Days until due

`dueInDays` is the number of calendar days from today to `dueDate`, both in the board's time zone
`kanban.time-zone` (`KANBAN_TIME_ZONE`, default `Europe/Vienna`): `0` on the due day, `1` the day before, `-2` two
days after. At 00:30 in Vienna (still the day before in UTC) a card due that day already has `0`. `DayWatcher`
checks the local date every minute (`kanban.day-watch.interval`) and pushes one snapshot when it changes while any
card is open, so `dueInDays` and `overdue` move on at midnight without a client clock.

## Checklist counts

`checklistTotal` is the number of checklist items in `text`, `checklistDone` the number of ticked ones; both are `0`
when the text has none. A checklist item is a line that, after any leading spaces or tabs, starts with `-`, `*` or
`+`, a space and `[ ]`, `[x]` or `[X]`, followed by a space or the end of the line (`[x]` and `[X]` count as ticked).
These are exactly the lines the web client draws as checkboxes. So `  * [X] Monitor`, `+ [ ] Maus` and a bare `- [ ]`
count, `-[ ] Tastatur` (no space after the marker) and `- Toner` do not.
A line inside a closed code block (both fences and the lines between them) does not count: a fence is a line of three
backticks, optionally followed by a language word and trailing blanks; fences pair top-down, a last fence without a
partner opens no block, and the title line is never a fence. So in ``Vorlage\n- [ ] echt\n```\n- [ ] Beispiel\n``` `` only
`echt` counts, while in ``Vorlage\n```\n- [x] erledigt`` the box counts.

`CardRules.checklist(text)` counts on every read (`String.lines()`, so `\r\n` works), for open and done cards alike;
nothing is stored, so the counts always match `text`, in REST answers, the event stream and the MCP tools. Values a
client sends are ignored. The regex `^[ \t]*[-*+] \[([ xX])\](?: |$)` is the checkbox part of the client's
`LIST_ITEM` in `markdown/MarkdownLine.kt`; a comment at each names the other, and both change together. The same holds for
`CODE_FENCE` / `CardRules.codeBlockLines` and the client's `codeBlockLines`.

## Read marks (unread cards)

The server remembers per user and card when the user last read the card (table `card_read`). A card is `unread` for
the caller when it is open, its content was last changed by someone else, and the caller has not read it since.

- **Content change** (columns `content_changed_at`, `content_changed_by` on `card`): creating the card, a `PATCH`
  whose `text`, `priority` or `dueDate` actually differs from the stored value, and `reopen`.
  Not: `move`, reassigning through `PATCH` `assignee` alone, `done`, a `PATCH` with unchanged values (autosave), a card
  turning overdue, renumbering and lane merges.
- A change made with the caller's own token, through any endpoint including the MCP tools, never makes a card unread
  for the caller. A secondary account counts as its main account.
- Done cards are never unread. Cards last changed before the feature existed (`content_changed_at` `NULL`) are read
  for everybody.
- `POST /api/cards/{id}/read` records "read now" for the caller and answers `204`; repeating it is harmless and it
  works for open and done cards. Unknown id: `404`. It changes no card field, `updatedAt` and `updatedBy` included.
  Reading a card with `GET` (REST or MCP) does not mark it read.
- In open mode read marks belong to the person named by `X-Kanban-Person`. For an anonymous caller `unread` is
  always `false` and `POST /api/cards/{id}/read` answers `204` without recording anything (`404` for an unknown id);
  a change by an anonymous caller counts as somebody else's change for every person.
- Every answer that carries cards (REST, board, event stream, MCP tools) computes `unread` for its caller;
  `unreadCardCount` on the board counts the caller's open unread cards. A read mark sends a fresh snapshot to the
  caller's own event streams only (see [live-updates.md](live-updates.md)).

## Editing and reassigning in one request

`PATCH` validates every field present before it applies any, so `{"text": "Neu", "assignee": "sina"}` with an unknown
user name answers `400` naming `assignee` and leaves the text alone. A different `assignee` moves the open card into
that lane, placed by due date within its priority block exactly like `move` without `position`, and closes the gap in
the old lane; the same assignee keeps lane and position. A different `priority` moves the open card into the other
block of its lane the same way (parking and unparking: see [parked cards](#parked-cards)). `assignee` on a done card is `409`. Use `move` for an explicit position.

## Finish, reopen, delete

- `done` keeps the card in the database, readable through `GET /api/cards/{id}`, and removes it from the board, from
  `openCardCount` and from `GET /api/cards`. Finishing a done card is `409`.
- `reopen` puts a done card back into its last lane if that lane is active, otherwise into `Offen`, placed by due date within its priority block.
  Reopening an open card is `409`. Moving a done card is `409`.
- `DELETE` removes the card for good.

## Done cards

`GET /api/cards/done` lists done cards, so finished work can be found again and reopened. The answer is
`{"cards": [...], "total": 37}`: the cards of the page in the shape of `GET /api/cards/{id}`, the most recently
finished first (ties: higher id first), and `total`, the number of done cards matching the filters regardless of
paging. Open cards are never listed. All parameters are optional and combine with AND:

| Parameter | Meaning |
| --- | --- |
| `board` | Only cards of this board; an invalid name is `400` naming `board`, a valid one without done cards gives an empty list |
| `createdBy` | Only cards created by this user name |
| `assignee` | Only cards whose `lastAssignee` is this user name (a secondary account counts as its main account), or `offen` for cards finished in `Offen`; an unknown user name gives an empty list |
| `q` | Full text: split at whitespace, every word must occur in the card text, case-insensitive, as a plain substring (`kassa` finds `Kassatausch`; `%` and `_` are literal); blank is ignored |
| `from`, `to` | Days `YYYY-MM-DD` the card was finished on, both included, as calendar days of the board's time zone (`kanban.time-zone`); an invalid date is `400` naming it, `from` after `to` is `400` naming `from` |
| `limit`, `offset` | Paging: `limit` 1 to 200 (default 50), `offset` 0 or more (default 0); anything else is `400` naming it |

The full text is a `LIKE` per word over the card text, not a database full-text index, so parts of German compound
words match and there is no minimum word length; ordering and the date range use the index on `done_at`. A card
reopened between two pages can shift the next page by one. Reopening a listed card is `POST /api/cards/{id}/reopen`
as everywhere; it is no longer listed afterwards.

## Seasons

A season is a festive look of the board (`Saison` in the web client): a fixed list on the server (enum `Season`), each
with an id, a German label and a calendar window that repeats every year, plus extra dates stored in table
`season_date` (the date is the primary key, so one date belongs to at most one season). In priority order:

| id | label | window (both days included) |
| --- | --- | --- |
| `valentine` | `Valentinstag` | 14 February |
| `carnival` | `Fasching` | Easter Sunday − 52 days (Thursday before Ash Wednesday) to Easter Sunday − 47 days (Shrove Tuesday) |
| `easter` | `Ostern` | Easter Sunday − 7 days (Palm Sunday) to Easter Sunday + 1 day (Easter Monday) |
| `halloween` | `Halloween` | 25 to 31 October |
| `christmas` | `Weihnachten` | 1 to 27 December |
| `new-year` | `Neujahr` | 28 December to 6 January of the following year |

Easter Sunday is the Western date (anonymous Gregorian algorithm, `EasterDate`). **Today's season** in the board's time
zone (`SeasonService.current`): the season today is an extra date of; else the first season in this order whose window
contains today; else none. One installation has one season, like one time zone.

```mermaid
flowchart LR
  T[today in kanban.time-zone] --> X{extra date of a season?}
  X -- yes --> S1[that season]
  X -- no --> W{first window containing today?}
  W -- yes --> S2[that season]
  W -- no --> N[null]
```

`GET /api/seasons` answers
`{"current": "christmas", "seasons": [{"id": "christmas", "label": "Weihnachten", "nextWindow": {"from": "2026-12-01", "to": "2026-12-27"}, "extraDates": ["2026-12-04"]}, ...]}`:
every season in priority order, `nextWindow` being the window that contains today or else the next one, `extraDates`
ascending. `PUT /api/seasons/{id}/extra-dates` with `["2026-12-04"]` **replaces** the season's whole list (duplicates
removed) and answers with the season as listed; to add a date, read the list first and send the old dates along. An
empty array removes all. Unknown id: `404`; a value that is not `YYYY-MM-DD`, or more than 100 dates: `400` naming
`dates`; a date that is an extra date of another season: `409` naming that season's label, and nothing changes. Past
dates may stay; they have no effect. Everyone may read them; only administrators may set them (see
[administration](#administration)), anyone else gets `403` and nothing changes.

When today's season changes, through a PUT or at midnight (`DayWatcher`, also on a board without open cards), every
open board stream and every open personal board stream receives a snapshot, so the wall screen and `/me` switch by
themselves.

## Personal board

Every person has a personal board at `GET /api/me/board`: their own lanes, in their own order, holding every open card
assigned to them on any board. It is for the person's own planning; nothing done there changes the team board (lane,
position, `updatedAt`, read marks of a card stay as they are).

```json
{
  "username": "sina.muster@cms-building.at",
  "board": null,
  "boards": ["cms", "elektrik"],
  "colorIndex": 7,
  "lanes": [
    {"id": 17, "name": "Eingang", "position": 0, "cards": [ /* cards as above */ ]},
    {"id": 18, "name": "In Arbeit", "position": 1, "cards": []},
    {"id": 19, "name": "Wartet", "position": 2, "cards": []}
  ],
  "season": "christmas",
  "generatedAt": "2026-12-04T10:00:00Z"
}
```

- The first request of a person creates three lanes, named in the first supported language of `Accept-Language`
  (`en`, `de`, `fr`, `it`, `es`, `uk`; otherwise the installation's default language, `KANBAN_DEFAULT_LANGUAGE`):
  Inbox / In progress / Waiting, Eingang / In Arbeit / Wartet, and so on. They can be renamed, moved and deleted like any lane; at least one lane stays.
- The first lane is the inbox. A card newly assigned to the person stands at its end; a card that is finished, deleted
  or assigned to someone else leaves the personal board. A card handed back keeps no old place: it starts in the inbox
  again. This is worked out on every request, there is no background job.
- `?board=` limits the cards to one board (all lanes stay); `boards` lists every board with open cards of the person,
  for a filter. The change endpoints take `?board=` too, so their answer matches what the client shows. The card
  `position` field is the team board position; the personal order is the order of `cards` in each lane.
- `colorIndex` is the person's lane color, for drawing the lanes.
- `season` is today's season id or `null`, as on the board view (see [seasons](#seasons)), so the client decorates
  `/me` like a board.
- Every card answer carries `personalLane` (see [card](#card)), so the team board can show where its assignee keeps it.
- The board name `me` is reserved (`400` naming `board`), because `/me` is the personal board in the web client.
- The personal board belongs to a person: an anonymous caller in open mode gets `409` on every `/api/me/board`,
  `/api/me/lanes` and `/api/me/cards` path.
- A lane id that is not one of the caller's is `404`. Placing a card that is not an open card assigned to the caller
  is `409`; deleting the last lane is `409`.

## E-mail notifications

When the server has an SMTP host and runs in Keycloak mode, it mails a person when someone else assigns a card to
them or changes one of their cards, collected into one mail per burst (see
[email-notifications.md](email-notifications.md) for the triggers, batching and settings). Each person has a switch:

```jsonc
// GET /api/me/notifications, and the answer of PUT
{
  "available": true,  // the server sends mail (SMTP host set, Keycloak mode) and the caller has an e-mail address
  "enabled": true     // the caller's switch; on by default
}
```

- The switch is stored per person under the main account, so every account and browser of the person shares it.
- `PUT` with `{"enabled": false}` also drops the caller's collected notifications that were not sent yet.
- `PUT` answers `409` with the uniform error body when `available` would be `false`; `400` (field `enabled`) without
  a boolean `enabled`. Open mode: `GET` answers `available: false`, `PUT` `409`.
- Both requests remember the first language of `Accept-Language` that is one of `en`, `de`, `fr`, `it`, `es`, `uk`
  as the language of the caller's mails; without one the installation's default language (`KANBAN_DEFAULT_LANGUAGE`,
  `defaultLanguage` of `GET /api/access`) applies.
- Without mail: `{"available": false, "enabled": true}`.

## Administration

Administrators hold the client role `admin` of `cms-kanban`, read from `resource_access.cms-kanban.roles` of the
access token (realm roles and roles of other clients do not count; see
[authentication.md](authentication.md#administrators-the-client-role-admin)). In open mode every caller is an
administrator. `GET /api/me` answers it:

```jsonc
// GET /api/me
{
  "username": "georg.huber@cms-building.at",
  "displayName": "Georg Huber",
  "email": "georg.huber@cms-building.at",
  "roles": ["default-roles-elite", "offline_access"],  // realm roles of the token
  "admin": true                                         // client role admin of cms-kanban; always true in open mode
}
```

Reserved to administrators, everyone else gets `403` `Only administrators may do this.` and nothing changes:
`PUT /api/seasons/{id}/extra-dates` (and the MCP tool `set_season_extra_dates`) and the test mail.

`POST /api/admin/test-mail` with `{"to": "georg.huber@cms-building.at"}` sends one mail through the SMTP server
of the [e-mail notifications](#e-mail-notifications), with their sender, in the installation's default language
(subject `TeamLanes: Testmail von kanban.example.com`, a short text naming the caller and the board's address),
and waits for the mail server's answer, at most 30 seconds. Checked in this order:

| Answer | When |
| --- | --- |
| `403` | the caller is not an administrator |
| `400` (field `to`) | `to` missing, empty, or not one bare address `local@domain.tld` |
| `409` | `Mail is not available: KANBAN_SMTP_HOST is not set.`, or `Mail is not available in open mode.`; nothing is tried |
| `502` | the mail server refused the mail, could not be reached or did not answer in time; `message` carries its reply |
| `200` | `{"sent": true, "to": "<address>"}`: the mail server accepted the mail |

The test mail is not recorded as a notification and changes no setting.

## Errors

Every `4xx` except `401`, and `503`, carry this body:

```json
{
  "status": 400,
  "message": "The request is invalid.",
  "fields": { "text": "The text must not be empty." }
}
```

| Status | When |
| --- | --- |
| `400` | Validation failed (`fields` names each field), malformed JSON, unknown or inactive `assignee`, invalid `board` (body or query) |
| `401` | Keycloak mode only: no token, or the token is expired, malformed, from another issuer or for another audience (no body) |
| `403` | An administration task without the admin role (season extra dates, test mail, `POST /api/lanes/sync`) |
| `404` | Unknown card id, unknown person (`/api/people/{username}`) |
| `409` | Finishing a done card, reopening an open one, moving or reassigning (`PATCH` with `assignee`) a done one; a person name that is taken; `/api/people` in Keycloak mode; `POST /api/lanes/sync` in open mode; `PUT /api/me/notifications` when e-mail notifications are not available to the caller; a test mail without mail |
| `502` | The mail server did not accept the test mail |
| `503` | `POST /api/lanes/sync` while Keycloak cannot be reached; the lanes stay as they were |

`message` and the `fields` messages are English sentences meant for humans and logs; clients branch on `status` and
the keys of `fields`.

## Trying it

The OpenAPI document (`/q/openapi`) and Swagger UI (`/q/swagger-ui`, dev mode only) are the quickest way to try a
request. Any HTTP client works: in Keycloak mode with a bearer token of the realm (see
[authentication.md](authentication.md)), in open mode (`KANBAN_AUTH_MODE=open ./mvnw quarkus:dev`) without any token.
