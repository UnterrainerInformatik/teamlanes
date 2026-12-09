# Live updates

The wall screen shows the board all day and must change the moment someone moves a card on a phone or an LLM tool
creates one. cms-kanban pushes the board over server-sent events (SSE).

## The stream

`GET /api/board/events?board=<name>` (default `cms`, `&kiosk=1` for the wall screen's view) with
`Authorization: Bearer <access token>` and `Accept: text/event-stream`. An invalid board name is `400`.

```text
event: snapshot
data: {"board":"cms","focus":true,"lanes":[{"kind":"OPEN","username":null,"displayName":"Offen",...,"cards":[...]}],"overdueCardCount":0,"unreadCardCount":0,"season":"christmas","generatedAt":"2026-11-18T09:00:00Z"}

: keepalive

event: snapshot
data: {...}
```

- There is one event type, `snapshot`. Its data is exactly what `GET /api/board` returns with the same `board` and `kiosk`
  at that moment for the user who opened the stream: the whole view of that board, never a diff. Each card's `unread` and the board's `unreadCardCount` are
  that user's, so two users' streams get different JSON for the same change. The client replaces its state with it
  and never merges anything.
- The first event arrives right after connecting. So a reconnect needs no replay and no `Last-Event-ID` (which is
  not supported): the client always starts from the full state.
- Another `snapshot` follows after every committed change to a card of **any** board (by anyone, through any
  endpoint; a card of another board may stand in a shown lane as a foreign card), after a lane
  sync that changed lanes, and within a minute after the local date changes while any card is open (so `dueInDays`
  and `overdue` move on at midnight). A change whose transaction rolls back (for example a `409`)
  sends nothing.
- A read mark (`POST /api/cards/{id}/read`) sends a `snapshot` to the streams of the user who marked the card only;
  every other stream receives nothing, since nothing changed for them.
- A comment line `: keepalive` arrives every 25 seconds.

## The personal stream

`GET /api/me/board/events?board=<name>` streams the caller's personal board (see
[rest-api.md](rest-api.md#personal-board)) the same way: one event type `snapshot` whose data is what
`GET /api/me/board` returns with the same `board`, the keepalive, and the same token expiry. `board` is optional here:
without it the cards of every board are included.

- Connecting answers `409` for a caller without a person (anonymous in open mode), and on a person's first visit
  creates the default lanes before the stream starts, so the first snapshot already shows them.
- A snapshot follows every change that reaches the board streams (a card's assignee, text or due date shows on the
  personal board too) and every change to the caller's own personal board (`PersonalBoardChanged(owner)`: a lane
  added, renamed, moved or deleted, a card placed). That event goes only to the owner's streams; the board streams of
  everybody get a snapshot as well, because the card label `personalLane` may have changed. A change of today's
  season (`BoardChanged` from `DayWatcher` or the extra dates) reaches every personal stream too, with the new
  `season`, also when the person has no open cards.
- Snapshots built for the stream never create lanes: a person whose lanes were deleted meanwhile gets an empty board
  until their next direct request.

## How a change reaches the streams

```mermaid
sequenceDiagram
  participant W as Wall screen
  participant E as BoardEventsResource
  participant B as LiveUpdateBroadcaster
  participant P as Phone
  participant S as CardService
  participant DB as MariaDB

  W->>E: GET /api/board/events (Bearer)
  E->>B: register(sink, username, token exp)
  B->>DB: load snapshot
  B-->>W: event: snapshot
  P->>S: POST /api/cards/42/move
  S->>DB: UPDATE positions (tx)
  S->>S: fire BoardChanged
  DB-->>S: commit
  S-->>B: @Observes(AFTER_SUCCESS) BoardChanged
  B->>B: 200 ms coalescing window
  B->>DB: load snapshot per user (new tx)
  B-->>W: event: snapshot (wall screen user's)
```

- `CardService`, `LaneSync` and `DayWatcher` fire the CDI event `BoardChanged`. `LiveUpdateBroadcaster` observes it
  with `TransactionPhase.AFTER_SUCCESS`, so only committed changes count.
- `BoardEventsResource` passes `CurrentUser.username()` (the main account for a secondary sign-in), the board and the
  kiosk flag with each stream. On a flush the broadcaster groups the streams by this view (user, board, kiosk) and
  builds `BoardService.snapshot(username, board, kiosk)` once per distinct view; there are a handful of browsers and
  one wall screen.
- Seasons: the snapshot carries `season`, today's season id or `null` (see [rest-api.md](rest-api.md#seasons)).
  `PUT /api/seasons/{id}/extra-dates` fires `BoardChanged("season dates changed")` when it changes today's season;
  `DayWatcher` fires at the local date change when there are open cards **or** the new date has another season than
  the previous one, so the wall switches into and out of a season even on an empty board.
- The personal board service fires `BoardChanged` and `PersonalBoardChanged(owner)`; the latter adds the owner to the
  pending user names, and on a flush a personal view `(user, board, personal)` is built with
  `PersonalBoardService.streamSnapshot(username, board)`.
- `POST /api/cards/{id}/read` fires `ReadMarked(username)`, also observed `AFTER_SUCCESS`. It flushes only that
  user's streams.
- **Coalescing:** the first `BoardChanged` or `ReadMarked` starts a 200 ms window; everything arriving within it is folded into one
  snapshot, loaded after the window closes. The last snapshot after a burst always shows the state after the last
  commit. Three moves within 100 ms produce one or two events, not three. Pending work is one "all streams" flag plus
  a set of user names; a pending "all" covers the user names, so a read mark and a move in the same window give each
  stream one snapshot.
- All sending runs on one thread (`board-events`), so the connect snapshot, later snapshots and keepalives reach each
  stream in order.
- A failed write removes the stream.

## Keepalive and token expiry

- The keepalive keeps idle connections open through proxies and NATs. Common proxy idle limits are 60 to 100 seconds
  (Cloudflare's proxy: 100); 25 seconds stays well below them. The response also carries `Cache-Control: no-cache` and
  `X-Accel-Buffering: no` so no proxy buffers it.
- Each stream remembers the `exp` of the token it was opened with. The keepalive job closes streams whose token has
  expired, at the latest one keepalive interval after the expiry.
- **The client reconnects** when the stream ends, with a fresh access token (refreshed from its refresh or offline
  token), and gets a new snapshot at once. With 5-minute access tokens that is a reconnect every few minutes, which
  the user never sees. Reconnect with a short back-off on errors as well (network loss, `503` during a deployment).
- **A board locked meanwhile:** when a board gets a role the stream's user does not hold, the next flush closes that
  team board stream instead of sending a snapshot, so the reconnect is answered `404` like any board the user may not
  see. The web client then drops the board it showed (`EventLoop` reports `StreamNotFound`, `BoardStore` clears the
  board) and keeps retrying with the back-off, so the board comes back if it is unlocked or the user gets the role.

## Why no `EventSource`

The browser's `EventSource` cannot send an `Authorization` header, and the server does not accept tokens in the query
string, because those end up in access logs and browser history. The Compose client uses Ktor's SSE client, which
sends the header; from a shell:

```bash
curl -N -H "Authorization: Bearer $TOKEN" -H "Accept: text/event-stream" http://localhost:8081/api/board/events
```

## Limits

The open streams and the coalescing timer live in memory of one backend instance. Running a second instance would
need a message bus between them; the `live` package is the seam for that. One instance is the plan.

## Configuration

| Property | Default | Meaning |
| --- | --- | --- |
| `kanban.sse.coalesce-millis` | `200` | Coalescing window |
| `kanban.sse.keepalive-interval` | `25s` | Keepalive and expiry check (`off` in tests) |
| `kanban.day-watch.interval` | `1m` | How often `DayWatcher` checks whether the local date changed |
| `kanban.lane-sync.interval` | `10m` | How often lanes are read from Keycloak |
