# Web client

The web client is the wall screen of cms-kanban: a 27" 4K screen in a kiosk browser that shows the board all day,
plus phones and tablets that maintain it by touch. It is written in Kotlin with Compose Multiplatform, runs in the
browser as WebAssembly (Wasm GC), and talks to the backend only through the REST API and the event stream described
in [rest-api.md](rest-api.md) and [live-updates.md](live-updates.md). The UI speaks English, German, French, Italian,
Spanish and Ukrainian (see Languages); the specs quote the German wording.

| Light | Dark | Personal board |
| --- | --- | --- |
| ![Board, light theme](images/board-light.png) | ![Board, dark theme](images/board-dark.png) | ![My cards](images/personal-board.png) |

The client stays thin: it never sorts cards, computes ages or decides whether a card is overdue. It renders the board
the server sends and sends commands.

## Structure

One Gradle build in `client/` with its own wrapper, next to the Maven backend. One module `composeApp`; all UI, state
and API code is in `commonMain`, so an Android target later is a new source set and entry point, not a rewrite.

```text
client/
├── gradle/libs.versions.toml           pinned Kotlin, Compose Multiplatform, Ktor versions
├── composeApp/
│   ├── webpack.config.d/devServer.js   dev server on :8080, proxies /api and /q to :8081
│   └── src/
│       ├── commonMain/kotlin/at/elitezettl/kanban/client/
│       │   ├── api/     DTOs, KanbanApi (REST, bearer, one retry on 401), BoardEvents (SSE), EventLoop
│       │   ├── auth/    AccessConfig, ClientSession: AuthSession (OidcClient, PKCE, TokenStore) or
│       │   │            OpenSession (PersonChoice), Navigator
│       │   ├── board/   BoardStore, BoardScreen, KioskBoard, LaneColumn, CardTile, ClippedText, Header, DropBar
│       │   ├── cards/   CardDialog, PersonPicker, QuickPickRow, DragState, CardGestures
│       │   ├── personal/ PersonalBoardStore, PersonalBoardScreen (`/me`, see Personal board)
│       │   ├── people/  ChoosePersonDialog (`Ich bin …`), PeopleDialog (`Personen verwalten …`), open mode
│       │   ├── theme/   colour schemes, typography, icons
│       │   ├── App.kt   root composable; Kiosk.kt reads `kiosk=1`; VersionWatcher reloads the kiosk
│       │   ├── Strings.kt  the UI texts as an interface; StringsEn/De/Fr/It/Es implement it, DateTexts the dates
│       │   └── Language.kt the six languages, LanguageState (address, stored choice, browser, default), LocalStrings
│       ├── commonTest/  unit tests (Ktor MockEngine, kotlin.test, coroutines-test)
│       └── wasmJsMain/  main.kt, BrowserTokenStore, BrowserNavigator, BrowserPreferences, pointer check,
│                        index.html, ai.txt, help/ (static MCP setup pages, see Help pages)
├── Dockerfile                          nginx-unprivileged with the static build
└── nginx/                              default.conf.template, headers.inc.template
```

Startup (`wasmJsMain/main.kt`): check for WebGL2 (Compose draws on a canvas through it; without it the page shows a
hint in the interface language instead of crashing), read `GET /api/access` (`Startup` in `App.kt`), then wire the session of the mode
(`AuthSession` in Keycloak mode, `OpenSession` in open mode, both a `ClientSession`) → `KanbanApi` → `EventLoop` →
`BoardStore` → `App`. While `/api/access` fails (network error, an answer other than `200`, an unknown mode, or
Keycloak mode without OIDC settings) the page shows `Server nicht erreichbar` with `Erneut versuchen` instead of the
board. The API base is always the page's own origin. In kiosk mode it also starts the `VersionWatcher` (see Kiosk
mode).

## Dev loop

Needs JDK 21+ and a Chromium-based browser or Firefox with Wasm GC.

```bash
docker compose up -d                                   # MariaDB
./mvnw quarkus:dev                                     # backend on http://localhost:8081
cd client
./gradlew :composeApp:wasmJsBrowserDevelopmentRun      # client on http://localhost:8080, reloads on change
./gradlew build                                        # compile + unit tests in headless Chrome
./gradlew :composeApp:wasmJsBrowserDistribution        # production build in composeApp/build/dist/wasmJs/productionExecutable
```

- The dev server proxies `/api` and `/q` to the backend without compression, so the event stream is not buffered and
  the browser sees one origin, as in production.
- The client takes the mode and the realm from the backend it talks to (`GET /api/access`, through the proxy).
  Against `./mvnw quarkus:dev` that is the real realm `elite`; `http://localhost:8080/*` is a registered redirect URI
  of client `cms-kanban`, and sign-in goes through Entra ID as in production. Against
  `KANBAN_AUTH_MODE=open ./mvnw quarkus:dev` the client starts without any sign-in (see Open mode).

## Sign-in

Keycloak mode only; in open mode there is no sign-in (see Open mode below).

Authorization code flow with PKCE (`S256`) as public client `cms-kanban`, written in Kotlin on Ktor (no JS library),
so the Android app can reuse it. `oidcUrl` and the client id come from `GET /api/access`, the endpoints from
`<oidcUrl>/.well-known/openid-configuration`.

```mermaid
sequenceDiagram
    participant B as Browser (web client)
    participant K as Keycloak realm elite
    participant A as Backend /api
    B->>B: no refresh token stored
    B->>B: create verifier, challenge (S256) and state, keep them with the page path and query (/cms?kiosk=1) in sessionStorage
    B->>K: redirect /auth?client_id=cms-kanban&code_challenge=…&state=…
    K-->>B: redirect back ?code=…&state=…
    B->>B: check state, restore the page path and query (history.replaceState)
    B->>K: POST /token (code, verifier)
    K-->>B: access token (5 min), offline refresh token
    B->>B: refresh token -> localStorage
    B->>A: GET /api/me, GET /api/board/events (Bearer)
    Note over B,K: later: POST /token grant_type=refresh_token, ahead of expiry and on 401
```

- **Storage:** the offline refresh token is in `localStorage`, so the kiosk survives browser restarts for weeks.
  Verifier, state and the path and query the page was opened with are in `sessionStorage` and deleted after use. The access token is kept in memory only.
- **Refresh:** scheduled 30 s before the access token expires, and on a `401`. A mutex makes concurrent `401`s share
  one refresh. A request is repeated once after a refresh; a second `401` starts a new sign-in.
- **Failures:** `invalid_grant` (token revoked or expired) clears the storage and redirects to the login. Network
  errors keep the stored token and retry with back-off, so a Wi-Fi drop does not end the session.
- **Address after the redirect back:** the page's own path and query come back (`/elektrik?kiosk=1` stays
  `/elektrik?kiosk=1`), so a board link sent to a colleague opens that board after the first sign-in; only `code`,
  `state`, `session_state`, `iss` and error parameters are dropped. The `redirect_uri` is always origin + `/`, so
  Keycloak sends the browser back to the start address and the client puts the stored path back
  (`history.replaceState`); the registered redirect URIs need no change.
- **Wrong state:** a redirect whose `state` does not match is not exchanged; a new sign-in starts.
- **`Abmelden`** (last entry of the user menu, see User menu): clears the storage and redirects to Keycloak's
  end-session endpoint with `id_token_hint` and the page origin as `post_logout_redirect_uri`; the next load starts
  at the login.
- The realm ends offline sessions after 30 days idle (60 days for this client). The kiosk uses its token daily, so
  the timer resets; if it ever expires, the login page appears.

See [authentication.md](authentication.md) for the Keycloak side.

## Open mode

When `GET /api/access` answers `mode: open` ([authentication.md](authentication.md#open-mode)), `main.kt` wires an
`OpenSession` instead of `AuthSession`:

- **No sign-in:** no redirect, no token, no refresh; the kiosk view opens straight away. Requests and the event
  stream carry no `Authorization` header.
- **Who am I:** `PersonChoice` keeps the person this browser acts for as a `username` in `localStorage`
  (`kanban.person`), `null` for a guest. Every request and the event stream then send `X-Kanban-Person: <username>`;
  without a choice they send nothing and the browser is a guest. Nothing is verified.
- **Header label:** in both modes the name comes from `GET /api/me`; in open mode it is the chosen person's display
  name, or `Gast` when `/api/me` answers without one.
- **Choosing:** `Ich bin …` in the user menu opens `ChoosePersonDialog`: the active people of `GET /api/lanes` in
  lane order plus `Niemand (Gast)`, the current choice marked, with the hint that it applies to this browser only
  and is not checked. A choice is stored, `/api/me` and the open board are reloaded, so the own lane stands right
  after `Offen` and new cards carry the person as creator.
- **Choice gone:** when `/api/me` no longer names the chosen person, or a non-kiosk snapshot lacks the person's lane
  (the own lane is always in it), the client clears the choice and goes on as a guest.
- **People:** `Personen verwalten …` opens `PeopleDialog` on `/api/people` ([rest-api.md](rest-api.md#people-in-open-mode)):
  the active people with `Umbenennen` and `Entfernen` (the confirmation says how many open cards stay in the lane),
  and a name field with `Hinzufügen`. The server's refusals appear in the interface language (`Diesen Namen gibt es schon.`,
  `Bitte einen Namen eingeben.`, `Der Name ist zu lang (höchstens 80 Zeichen).`, `Diese Person gibt es nicht
  mehr.`); every change reaches all open boards through the live updates.

## Live updates

`EventLoop` keeps `GET /api/board/events` open through Ktor's SSE client with the bearer header (the browser's
`EventSource` cannot send headers). Every `snapshot` replaces the whole board in `BoardStore`; nothing is merged.

```mermaid
stateDiagram-v2
    [*] --> Connecting
    Connecting --> Streaming: connected
    Streaming --> Streaming: snapshot (back-off reset) / keepalive
    Streaming --> Waiting: stream ended, error, or 60 s without event or keepalive
    Connecting --> Waiting: error
    Waiting --> Connecting: after back-off 1, 2, 5, 10, 30 s, token refreshed if needed
```

- In Keycloak mode the server closes the stream when the access token expires; the loop refreshes and reconnects,
  the board stays on screen. In open mode the stream is never closed for token reasons.
- A stream that stays open without any sign of life for 60 s (the server sends a keepalive every 25 s) counts as
  failed: a dropped Wi-Fi or a frozen server does not end it on its own.
- `Verbindung unterbrochen – Stand HH:MM` appears in the header when no stream has been connected for 10 s (at once
  for a silent stream) and disappears with the next snapshot.

## Boards and routing

A board is a name on the card (see [rest-api.md](rest-api.md#boards)); the address picks the board, like a Jitsi room.
`Routing.kt` (`resolve`, pure and unit-tested in `BoardsTest`) turns the address into a `Route`:

| Address | Shows |
| --- | --- |
| `/` | board list (`BoardListScreen`) |
| `/cms`, `/elektrik`, `/georg` | that board; an unknown but valid name is an empty board |
| `/cms?kiosk=1` | the wall screen's view of that board (see Kiosk mode) |
| `/?kiosk=1` (old wall address) | replaced by the kiosk address of the default board, `defaultBoard` of `GET /api/access` (`/cms?kiosk=1` unless `KANBAN_DEFAULT_BOARD` names another; `main.kt` hands it to the `Router` once access is loaded) |
| `/CMS`, `/cms/x` | replaced by `/cms` (lowercased, further segments dropped, `history.replaceState`) |
| `/done?board=&createdBy=&assignee=&q=&from=&to=` | the done cards (see Done cards); `kiosk=1` is ignored |
| `/me`, `/me?board=elektrik` | the personal board, optionally limited to one board (see Personal board) |
| `/c_m_s`, `/api…` reserved names | `Ungültiger Board-Name` with a link `Zur Board-Liste` |

- **Board list** (`/`): the TeamLanes logo (`TeamLanesLogo`, drawn like `favicon.svg`), the title `TeamLanes` and
  the tagline `Wer arbeitet woran – und wen frage ich?` over a soft backdrop (faint vertical lanes, two glows of the
  primary colour), then a field `Board öffnen` (hint `Name, z. B. cms, elite, elektrik`) that opens the typed name,
  trimmed and lowercased, on `Enter` or its button, then every board of `GET /api/boards` with its open-card count;
  a click opens one. The list is loaded each time it is shown. A board without open cards is drawn muted
  (`surfaceContainerLow`, text in `onSurfaceVariant`). A board with `deletable` true has a delete icon button at the
  end of its entry (tooltip and screen reader name `Board löschen`): a click calls `DELETE /api/boards/{name}` at once,
  without a confirmation and without opening the board, and reloads the list; a refusal (`409`, someone created a card
  on it meanwhile) shows the notice `Das Board hat inzwischen offene Karten und bleibt.` and reloads too. An empty
  list (only when loading failed, since the default board always exists) says how to open a board. A protected board (`role` of
  `GET /api/boards`) shows a lock and its role before the counts (`RoleMark`; screen readers hear
  `Nur für Rolle accounting`).
- **A new board** is opened by typing its name into `Board öffnen`; the board list offers no other way to create
  one. It is locked afterwards from the lock in its header (see Header and the access dialog under User menu).
  The entries (fixed height) stand in columns of equal width, filled top to bottom, then left to right, in name order:
  one column (560 dp wide, like the field above) while all fit into the height below the field, otherwise as many
  columns of about 280 dp as needed, each holding as many entries as fit the height; when the width allows fewer
  columns, they grow taller and the page scrolls. Below 600 dp (phone layout) there is one column. The layout is
  measured from the window, so it reflows when the window changes (`boardListLayout` in `BoardListScreen.kt`).
  A board with `myOpenCardCount` above 0 has an accent border (primary colour) and a light tint of it, and shows
  `2 bei dir` in the accent colour next to the total.

```mermaid
flowchart LR
    H["visible height below the field"] --> R["rows that fit"]
    W["window width"] --> C["columns that fit (1 below 600 dp)"]
    N["number of boards"] --> L{"n &le; rows?"}
    R --> L
    L -- yes --> One["one column"]
    L -- no --> More["ceil(n / rows) columns, at most what fits the width"]
    C --> More
```
- **Navigation** stays inside the page (`history.pushState`); back and forward re-read the address. Switching boards
  closes the event stream of the old board and opens one for the new board (`BoardStore` holds one board at a time;
  snapshot and stream carry `board`, and `kiosk=1` in kiosk mode).
- **Header:** the board name instead of `Kanban`; outside the kiosk a click on it opens `/`. Right after the name
  stands the board's lock (`LockButton` in `board/Header.kt`), a pill like the name: a closed lock and the role
  (`role` of the snapshot; truncated at 96 dp on the phone, 200 dp otherwise) for a protected board, an open lock for
  a public one. Screen readers hear `Nur für Rolle accounting` or `Für alle sichtbar`. The open lock shows only when
  `boardRoles` of `GET /api/me` is not empty, so a caller without roles sees no lock on a public board
  (`showsLock` in `BoardScreen.kt`); a click opens the access dialog. At the wall only a protected board shows its
  lock and role, not clickable; open mode shows no lock. `Meine Karten` stands between `+ Karte` and the user menu
  (see User menu). `n überfällig` and the unread icon use the snapshot's counts, which with `focus` count this
  board's cards only.
- **New cards** go to the open board (`board` in `POST /api/cards`). The card dialog of a foreign card shows its board
  as a read-only line `Board`; there is no field to change it.
- Assets are referenced with absolute paths, so every board path loads the same bundle; nginx already serves
  `index.html` for every unknown path.

## Board and layout

- `Offen` is per board: it holds only the unassigned cards of the open board, so another group's backlog never shows
  up there. A foreign card dragged from a person lane into `Offen` becomes unassigned on its own board and therefore
  leaves this view; it appears in `Offen` of its own board. The client draws only what the snapshot holds.
- Lanes and cards appear exactly in server order, `Offen` first, then the signed-in person's own lane (always, also
  empty, not in kiosk mode), then the lanes with cards of this board (high cards on top, then by due date, parked cards at
  the bottom; the client never reorders). A card shows its title, the rest of the text and a last line with creator · creation date (`16.11.`,
  browser time zone) on the left and the days until due from the server's `dueInDays` at the right end (`noch 3 T.`,
  `heute fällig`, `2 T. über` in the warning colour; a parked card, whose `dueInDays` is `null`, has no due part). When the line does not fit, the creator's name is shortened first;
  date and due part stay whole. The compact kiosk card has no such line. The title takes at most 2 lines and the rest
  at most 3, so a long card stays small on the board; the dialog shows the full text (see "Card dialog layout"; the field
  scrolls inside, counter `n / 100000`).
- **Checklist progress:** a card whose `checklistTotal` (server count of `- [ ]` / `- [x]` lines) is above `0` shows,
  between the creation date and the overdue clock icon / due part, a 6 dp rounded bar and the count
  `checklistDone/checklistTotal` (`2/5`, muted `labelMedium`). The bar is greedy: it takes the width the line leaves
  free, at least 36 dp, and shrinks to that minimum before the creator's name is shortened (`FooterStart` layout in
  `CardTile`); on a parked card it reaches up to the right end. The fill is the share `done / total` in
  `BoardColors.checklistProgress` (blue, the theme's `primary`) on an `outlineVariant` track; once every item is ticked
  the whole bar is `BoardColors.checklistDone` (green). The count states the progress too, so it does not rely on
  colour. Screen readers hear the group once as `2 von 5 erledigt`. Without checklist items there is no bar and no
  count; the compact kiosk card and the dialog never show it. The client never counts the items itself; ticking a
  box in the dialog updates the bar through the saved card. Only below phone width, where date, minimum bar and count
  no longer fit, the bar goes below its minimum and the group is clipped, so nothing covers the due part.
- **Overdue:** an overdue card (server flag `overdue`) gets a warning border (3 dp) and background and a clock icon
  directly before its due part; the word `überfällig` is only in the header (`n überfällig`, from
  `overdueCardCount`). A card whose `dueInDays` is negative (by definition the same cards) is also hatched: diagonal
  stripes at 45° (6 dp, 6 dp gaps) in `BoardColors.overdueContainer` on `BoardColors.hatchBackground`, a background
  further from the text colour than the warning one, so text keeps at least the unhatched warning contrast; drawn behind the content (`Modifier.hatched` in `CardTile`), also on compact kiosk
  cards.
- **High priority:** a card with `priority` `high` has a border 2 dp wider than the same normal card (overdue 5 dp, lane
  colour 4 dp, `Offen` 2 dp in the outline colour) and, unless overdue, a background tinted in its lane's colour:
  `LaneColor.highContainer` (light `lerp(white, accent, 0.24)`, dark `lerp(#2A2D34, accent, 0.20)`, about twice the
  lane background's tint, starting from the card surface). In `Offen` it is the neutral `BoardColors.highContainer`
  (light `#D3D7E0`, dark `#454A55`), clearly apart from the `Offen` lane background. `LaneColorsTest` checks every
  palette entry and `Offen` in both themes: text on the tint at least 4.5:1, and a visible difference from the lane
  background. There is no icon. `cardBorderWidth` is pure and unit-tested (`CardMarkingTest`).
- **Parked (`Liegt noch rum`):** a card with `priority` `parked` has a normal card's background and, instead of the
  solid frame, a thin dashed border (1.5 dp, dashes 6 dp / gaps 4 dp) in the lane accent, in `Offen` the outline
  colour. Compose's `BorderStroke` cannot dash, so `Modifier.dashedBorder` in `CardTile` strokes the rounded rectangle
  inside the card's bounds; `cardBorderWidth` returns `null`, so the layout does not change. A parked card never shows
  the overdue marking or hatching. Same on compact kiosk cards. The client decides this from `priority` alone.
- **Scrollbars:** outside kiosk mode, on a device with a mouse, a scrollbar appears wherever content does not fit:
  vertically in each lane (also in the phone's one-lane view), horizontally below the board, and vertically in each
  area of the card dialog that scrolls on its own (see "Card dialog layout"). So the board can be scrolled with a mouse without a wheel, where dragging moves a card instead. The bars are
  Compose's own `VerticalScrollbar` / `HorizontalScrollbar`, wrapped as `expect` / `actual` in `board/Scrollbars.kt`
  (`VerticalScrollbarFor`, `HorizontalScrollbarFor`, `hasFinePointer`; implementation in `Scrollbars.wasmJs.kt`).
  They are shown only while `ScrollState.maxValue > 0` and when `matchMedia("(any-pointer: fine)")` matched at start
  (plugging in a mouse later needs a reload); touch-only devices swipe. Thickness 6 dp, rounded, theme outline colour
  faint at rest and stronger on hover. The lane's bar sits in its padding gutter, never over a card, and is not part of
  a card, so pressing it never starts a drag; wheel, Shift + wheel and swiping keep working. Kiosk does not use them.
- **`…` when text is left out:** the last visible line ends in `…` whether the text is cut because a line is too wide
  or because there are more lines than fit; text that fits completely never ends in `…`. Compose marks only lines that
  are too wide, so `clipLines` (pure, unit-tested) first keeps the first lines and puts the mark on the last kept one
  (`Monitor`, `Tastatur`, `Maus…`). `ClippedText` covers the rest: when wrapped lines push text out of view, it cuts at
  the end of the last visible line and lays the text out once more with the mark. The cut is kept per text and width,
  so a card is laid out again only when its text or the lane width changes. The compact kiosk card does the same for
  title and first line of the details (`Rechner Sabrina` / `Neu aufsetzen…`).
- **Lane colours:** each person lane is drawn in the colour of its `colorIndex` (`theme/LaneColors.kt`, a light and a
  dark set): tinted lane background, heading and count badge in the accent, a 2 dp accent frame on its cards (also on
  the drag preview). `Offen` and unknown indices stay neutral. An overdue card shows its orange marking instead of the
  frame. On the phone each tab and the selected tab's indicator use the lane's accent. The twelve colours are one per
  hue family, index 0 to 11: blue, teal, green, purple, pink, indigo, violet, brown, magenta, slate, charcoal and
  mauve; no orange, amber or red (overdue marking, errors). `LaneColorsTest` checks 4.5:1 for every accent on the card
  surface and on its lane background, and a minimum pairwise OKLab distance of 0.08 between the accents of each theme
  (the palette reaches 0.089; the old green and lime green were 0.022). The server keeps a copy of the light accents
  (`lane/LanePalette`) to pick a new lane's colour far from its neighbours; `LanePaletteTest` fails when the two
  differ, so a palette change touches both. The client never picks a colour.
- **Cards of other boards:** a card with `foreign` true shows its board's name as a small chip beside the title
  (`secondaryContainer`, `labelSmall`), always. While the board has open cards of its own (`focus`), foreign cards
  stand below the board's cards (server order) and are greyed: a veil over the whole card, border included, in light
  white at 55 %, in dark black at 50 %, so they are clearly lighter or darker and the lane colour stays recognisable.
  On a board without open cards (`/georg` as a personal view) nothing is greyed. Foreign cards open, edit, move and
  finish like any other. `isGreyed` and `showsBoardBadge` in `CardTile` are pure and unit-tested.
- **Unread cards:** a card with `unread` true (server-computed for the signed-in user, see
  [rest-api.md](rest-api.md#read-marks-unread-cards)) shows an 8 dp dot in the theme's `primary` colour at its top
  right corner, inside the side padding so it never covers text, with the screen reader label `ungelesen`. It shows on
  normal, overdue, high and parked cards alike. While the snapshot's `unreadCardCount` is above 0 the header
  has an icon button at its right end (`MarkEmailUnread` with the count as badge, label `Ungelesene Karten: <n>`); a
  click opens the first unread card in board order (lane order, then order within the lane, `firstUnread()`) in the
  card dialog. At 0 the icon is absent. Kiosk mode shows neither dot nor icon. The client never counts unread cards
  itself.
- **Type:** board roles in `theme/Theme.kt`: `laneTitle` (`titleLarge` × 1.2: 26 sp, 36 sp on the wall), `cardTitle`
  (`titleMedium` × 0.92, bold: 15 / 22 sp) and `cardText` (`bodyMedium` × 0.92: 13 / 18 sp). They derive from the
  Material roles, so the kiosk's `dense()` scales them too; dialogs and header keep the Material sizes.
- **Empty `Offen`:** while `Offen` has no cards and there are person lanes, it is a narrow column with heading and
  count only (`narrowLaneWidth`, measured from the heading in the current type), and the person lanes share the rest.
  It stays a drop target; with its first card it takes the normal width again. Alone on the board it keeps its full
  width and the empty-board hint. Not on the phone.
- **Wall screen** (window ≥ 2400 dp wide): larger type set, compact cards.
- **Desktop and tablet** (≥ 600 dp): lanes side by side at equal width, at least 280 dp; the board scrolls
  horizontally when they do not fit, each lane scrolls vertically on its own, both with a scrollbar when a mouse is
  present (see Scrollbars).
- **Phone** (< 600 dp): one lane at a time, a tab row with lane names and counts, swipe between lanes.
- **Themes:** Material 3 light and dark. `System`, `Hell` or `Dunkel` is chosen in the user menu and stored in
  `localStorage` under `kanban.theme` (removed for `System`).
- **Phone header:** icons only (overdue count, `+`, `Meine Karten`, the person icon of the user menu; the role of the
  lock truncates first), with narrower icon buttons and
  spacing so all of them fit into 360 dp.

## User menu

`Meine Karten` is a header button between `+ Karte` and the user menu (`MyCardsButton` in `board/Header.kt`, an
outlined button with `ViewColumn`; on the phone only the icon, labelled for screen readers). On `/me` the same place
holds `← Zurück zum Board`, which goes back to the board shown last (the board list when none was). For a guest in
open mode without a chosen person the click opens `Ich bin …`; once a person is chosen it opens `/me`. The kiosk
header has no such button.

The other personal controls sit in one `DropdownMenu` at the right end of the header, after `Meine Karten`
(`UserMenu` in `board/Header.kt`, spec `web-user-menu`). The anchor is the signed-in person's display name (open mode: the chosen
person, or `Gast`) with a drop-down arrow; on the phone, and before `/api/me` has answered, it is a person icon.
Kiosk mode keeps only the person icon (see below).

```
    Erledigte Karten
──────────────
  Ich bin …                 (open mode only)
  Personen verwalten …      (open mode only)
──────────────              (open mode only)
  KI-Tools verbinden …      (opens /help/ in a new tab)
──────────────
Sprache   [ System (Deutsch) ▾ ]   (drop-down field; opens the list below)
            ✓ System (Deutsch)
              English
              Deutsch
              Français
              Italiano
              Español
              Українська
──────────────
Darstellung                 (section title, disabled)
  [ System | Hell | Dunkel ]
──────────────
Ansicht                     (section title, disabled)
    Kiosk-Modus      [ off]
    Saison-Deko      [on ]
──────────────
Benachrichtigungen          (section title, disabled; only with mail)
    E-Mail bei Änderungen [on ]
──────────────
Verwaltung                  (section title, disabled; administrators only)
    Termine …
    Test-Mail …
    Personen und Rollen neu laden   (Keycloak mode only)
──────────────
  ⇥ Abmelden                (Keycloak mode only)
```

- Every choice closes the menu; a click outside or `Esc` closes it without a change.
- The theme is a one-line three-way switch (`SingleChoiceSegmentedButtonRow`); choosing one calls `onSelectTheme(ThemeMode)` up to `App.kt`, which
  applies and stores it.
- `KI-Tools verbinden …` opens the help overview `/help/` in a new tab (see Help pages); `Abmelden` signs out (see
  Sign-in).
- `Sprache` is one line with a drop-down field (`LanguageItem` in `Header.kt`, a nested `DropdownMenu`) showing the
  current choice, `System` with the language it stands for in brackets (`System (Deutsch)`). The list holds `System`
  and the six languages, each named in its own language, the current choice checked; a choice applies at once, is
  stored per browser (see Languages) and closes the list and the menu, while `Esc` or a click outside closes only the
  list.
- In open mode `Ich bin …` and `Personen verwalten …` follow `Erledigte Karten`, and `Abmelden` is
  left out (see Open mode).
- `Erledigte Karten` opens `/done?board=<the open board>`, on `/me` `/done` with the board filter of `/me` if one is
  set (see Done cards); the kiosk menu has no such entry.
- `Kiosk-Modus` and `Saison-Deko` are single-line switches (`SwitchItem`, the switch scaled to 75 % so the entry
  keeps the height of a menu item). `Kiosk-Modus` sets `kiosk=1` in the address and keeps the other parameters
  (`Router.setKiosk`, nothing stored). `Saison-Deko` turns the seasonal decoration on or off in this browser
  (`localStorage` key `kanban.seasonDecoration`, `off` or absent).
- **Access dialog** (`BoardAccessDialog` in `board/BoardAccessDialogs.kt`, title `Zugriff: <board>`): opened from the
  header's lock, never from the user menu. It lists `Alle` and only the caller's own `boardRoles`, so nobody can lock
  themselves out; a protected board shows its current role as chosen (a holder has it in `boardRoles`). `Speichern`
  calls `PUT /api/boards/{name}/access` (which also stores a board that is not stored yet), the header follows with
  the next snapshot. Choosing a role for a public board with open cards (`focus`) adds the warning `Karten von
  Personen ohne die Rolle accounting bleiben bei ihnen, sind für sie aber nicht mehr sichtbar.` A refusal stays in the
  dialog in the interface language: `Diese Rolle hast du nicht.` (`400` naming `role`), an invalid name (`400` naming
  `board`), or no access (`404`).
- **Locked while open:** when a board is locked with a role a viewer does not hold, the server closes that viewer's
  event stream; the reconnect is answered `404` like any board the caller may not see. The client then drops the last
  snapshot and shows `Board wird geladen …` as for a board that does not exist, retrying with the back-off (see
  [live-updates.md](live-updates.md#keepalive-and-token-expiry)).
- **Person picker on a protected board:** `BoardStore.loadPeople` keeps only `Offen` and the `members` of
  `GET /api/boards/{name}/access` (`restrictToMembers`), so the picker and the quick picks of the card dialog offer
  nobody the server would refuse.
- `Verwaltung` appears only when `GET /api/me` answers `admin: true` (the client role `admin` of `cms-kanban`, see
  [authentication.md](authentication.md#administrators-the-client-role-admin); everyone in open mode), never in kiosk
  mode, on the boards and on `/me` (`AdminMenu` in `Header.kt`). The server checks the role on its own; the client
  only hides what would be refused. `Termine …` opens the extra dates dialog (see Seasonal decoration). `Test-Mail …`
  opens `TestMailDialog` (`admin/TestMailDialog.kt`): an address field prefilled with the caller's e-mail, `Senden`
  (enabled for a non-empty field, a progress ring while the server waits for the mail server) and `Schließen`.
  `BoardStore.sendTestMail` posts `POST /api/admin/test-mail`; the dialog shows `Testmail an <address> verschickt.`
  or the refusal in the interface language (`testMailRefusal`: invalid address, no `KANBAN_SMTP_HOST`, open mode,
  the mail server's reply for a `502`, `403`) and stays open for another try. `Personen und Rollen neu laden`
  (`AdminMenu.onReloadPeople`, left out in open mode) calls `BoardStore.reloadPeople`: `POST /api/lanes/sync`, the
  notice `Personen und Rollen neu geladen (<n> Personen).` with the active person lanes of the answer, then
  `loadPeople()`, so the picker of a protected board offers a new role holder without waiting for the 10-minute sync.
  A refusal (`503` Keycloak unreachable, `403`) is the usual notice.
- `Benachrichtigungen` with the switch `E-Mail bei Änderungen` appears only when `GET /api/me/notifications` answered
  `available: true` (the server sends mail and the caller has an e-mail address), never in open or kiosk mode.
  `BoardStore` loads the setting once after sign-in (`KanbanApi.notifications()`; the request's `Accept-Language`
  tells the server the language for the mails). Toggling sends `PUT /api/me/notifications`
  (`setNotifications`) and closes the menu; on failure the switch keeps its old state and the board shows the usual
  error notice. See [email-notifications.md](email-notifications.md).
- In kiosk mode the header keeps only a person icon; its menu holds the two switches. `Kiosk-Modus` off sets
  `kiosk=0` and shows the normal view.
- There are no separate `?`, theme, decoration or `Abmelden` buttons in the header.

## Personal board

`/me` shows the signed-in person's own lanes with every open card assigned to them, of all boards (REST:
[rest-api.md](rest-api.md#personal-board)). It is the person's own planning; moving a card here never changes the
team board.

- **Store:** `PersonalBoardStore` holds the last snapshot for the open filter, kept current by the stream
  `GET /api/me/board/events` (`EventLoop.runPersonal`, the same reconnect logic as the board stream). A card move is
  shown at once (`PersonalBoardStore.moved`) and undone with a notice when the server refuses it; every answer of the
  server replaces the board. The stream runs only while `/me` is open, never in kiosk mode, and in open mode only once
  a person is chosen.
- **Screen:** `PersonalBoardScreen` reuses the header, filter row, `WideBoard` / `PhoneBoard`, `LaneColumn`,
  `CardTile`, `DragState`, `DropBar`, `CardDialog` and `PersonPicker` of the team board, with `CardStyle.PERSONAL`:
  every lane in the person's colour, the board badge on every card, no personal-lane label (the lane says it). The
  header title is `Meine Karten`, without `+ Karte`; the header button reads `Zurück zum Board`.
- **Lanes:** each lane head has a menu (⋮) with `Umbenennen`, `Nach links`, `Nach rechts` and `Löschen`; moves that
  are not possible are disabled, and `Löschen` is disabled for the last lane. Deleting asks first and says where the
  cards go (`Die Spalte „Wartet“ wird gelöscht. Ihre 2 Karten kommen ans Ende von „Eingang“.`; the count is that of
  the cards shown). `+ Spalte` stands after the last lane (on the phone in the filter row) and opens a name dialog
  (`Name, z. B. Heute`; the field has the focus, `Enter` saves). A taken or empty name is shown in the dialog.
- **Cards:** drag and drop (mouse and touch) between and within the lanes calls `POST /api/me/cards/{id}/place`;
  dropping on `Erledigt` in the drop bar finishes the card as on the team board. A click opens the card dialog, whose
  `Erledigt` button finishes it too. Either way the notice offers `Rückgängig`, as on the team board.
- **Filter:** `Alle Boards` or one of `boards` from the snapshot; the choice goes into the address
  (`/me?board=elektrik`, `Router.setPersonalFilter`, `replaceState`), so a reload keeps it.
- **Label on the team board:** each card of a team board shows its assignee's personal lane (`personalLane`) as a
  small muted outlined label in its footer (in the compact layout after the title), also in kiosk mode.
- **Not available:** in kiosk mode `/me` says `Im Kiosk-Modus nicht verfügbar` with a button to the normal view; a
  guest in open mode sees a hint to choose `Ich bin …` first.

## Done cards

`/done` lists the done cards of `GET /api/cards/done` (`done/DoneScreen.kt`, `done/DoneStore.kt`, spec
`web-done-cards`). The server filters, orders and pages; the client keeps the pages loaded so far.

- **Header:** `← <board>` back to the board the user came from (`← Zur Board-Liste` when the view was opened
  directly), the title `Erledigte Karten`, and on the phone (below 600 dp) a `Filter` button that folds the filters
  in and out.
- **Filters:** `Board` (`Alle Boards` or a board of `GET /api/boards`), `Angelegt von` and `Erledigt bei` (`Alle` or a
  person of `GET /api/lanes`; `Erledigt bei` also offers `Offen`), `Suche`, `Von` and `Bis` (`TT.MM.JJJJ`, `TT.MM.JJ`
  or `TT.MM.` for this year). Search and date fields send after a pause of 400 ms, so a half-typed year is never
  sent; an invalid date is marked at its field, and `Von` after `Bis` is marked at `Von` and asks the server
  nothing. Every change replaces the address (`Router.showDone`, `history.replaceState`, other parameters such as
  `lang` kept), so reloading or sending the address shows the same view; `DoneFilters.of` drops invalid values of a
  hand-edited address.
- **List:** `37 erledigte Karten`, then one entry per card: title, board badge, `bei <last assignee> · von <creator> ·
  erledigt am <day>` (`Offen` when it was finished there), and `Wieder öffnen`. 50 cards per page, `Mehr laden`
  while more match; `Keine erledigten Karten gefunden.` without a match.
- **Reading:** a click on an entry opens a read-only dialog with the text rendered as Markdown, `Angelegt von … am …`
  and `Erledigt von … am …`, `Wieder öffnen` and `Schließen`.
- **Reopen:** `POST …/reopen` (the server's rule: the lane of the last assignee if active, else `Offen`); the card
  leaves the list, the count drops, and the snackbar shows `Wieder offen: <title>` with `Zum Board`, which opens the
  card's board. A failure shows the board's notice (for example `Die Karte ist bereits wieder offen.`) and loads the
  list again. The view does not follow the event stream; it loads on every filter change and after a reopen.

## Seasonal decoration

During a season (`season` of the board view or of the personal board, see [rest-api.md](rest-api.md#seasons)) the
client draws, on a board and on `/me` alike, a
deliberately kitschy decoration in the light and the dark theme (package `season`, spec `web-seasonal-themes`):
Christmas with garlands, lights, candy canes, Santa's sleigh with reindeer and the Christkind on a snowy day or a
starry night; New Year with subdued fireworks, streamers, confetti and lucky charms; Easter with bunnies, eggs in
grass, chicks and pussy willow; carnival, Valentine's Day and Halloween with their motifs. Each season also tints the
header and the board background (`SeasonalTint`; `SeasonalTintTest` keeps header texts at ≥ 4.5:1).

- **Which season:** the address parameter first (`?season=0` none, `?season=easter` that season, for kiosk screens
  and previews; never stored, unknown ids ignored; on `/me` kept next to `board`, as in `/me?board=cms&season=easter`),
  then the switch (`Aus` = none), then the `season` of the board view or the personal board (`effectiveSeason`). The
  hint on `/me` in kiosk mode and for a guest in open mode stays plain. An unknown id from a newer server shows nothing.
- **Slots, not an overlay:** the decoration draws only in places that hold no text: the board area behind the lanes
  (margins and gaps), faintly inside each lane behind its opaque cards, the lanes' top and bottom padding, the
  header's free space between texts and controls (a weighted spacer reports its bounds), the header's bottom padding,
  and the card dialog (see below). Each slot is an empty `Spacer` with its own
  `graphicsLayer` and no pointer input (`DecorationSlot`), so clicks and drags pass through, and it takes no room:
  the kiosk shows exactly the same cards with and without decoration.
- **Motion:** while a season is shown (in kiosk mode too), `rememberDecoration` advances the decoration's clock at
  most 30 times a second through `paceFrames`: it waits with `delay` until the next 33 ms slot, then asks for exactly
  one frame, and a late frame does not cause a burst of catch-up frames. Between two decoration frames the page does
  not redraw, so a 144 Hz desktop draws about 30 frames a second, not 144; without a season no loop runs. The frame
  time is read only inside the slots' draw lambdas, so a frame redraws the decoration layers and never recomposes or
  redraws lanes and cards. Each slot draws in two passes: the parts that never move (garland swags and baubles, snow
  drifts, strings of bunting and chains, dots) once into a cached still picture through `drawWithCache`, redrawn only
  on a resize, theme or layout change; the moving parts on top every frame. Motifs are sprites (`Sprites.kt`): drawn
  once per pixel size into an immutable bitmap, periodic motion (legs, wings, a wave) as 8 phase pictures per cycle,
  then placed with one call. Particles (snow, stars, lights, confetti, fireworks) stay plain circles and lines. All
  cached pictures are immutable bitmaps, so Skia uploads each texture once; replaying recorded drawings or batching
  points with round caps measured several times more expensive. On the wall's Celeron N3160 (Christmas, 3 lanes) the
  page went from 13 frames a second with the main thread always busy to 30 decoration frames with it busy about
  60 % of the time (`ScriptDuration` 585 instead of 977 ms a second). Ambient
  motion (snow, twinkling lights, fireworks, confetti, hearts, bats, butterflies) is a pure function of the time with
  seeded pseudo-random particles, so frames allocate nothing. `FlyByScheduler` sends one fly-by at a time across the
  header, 2 to 3 minutes after the previous one, taking the season's fly-bys in turn (Santa's sleigh and the
  Christkind, the chimney sweep with the lucky pig or a rocket volley, the Easter bunny, a streamer, Cupid, a witch).
  With `prefers-reduced-motion: reduce` the decoration is drawn still and no fly-by runs.
- **Translucent lanes:** during a season the lane backgrounds are 60 % opaque (`SEASONAL_LANE_ALPHA`), so the
  board's decoration (snow, fireworks, hearts …) shows through them; cards stay opaque. `SeasonalTintTest` checks that
  every lane heading and the `Offen` texts keep 4.5:1 on the lane composited over the season's background.
- **Card dialog:** the title band is tinted with motifs right of the title and the garland below it; the season's
  lane-head strand runs along both side paddings (turned by 90°) and its lane-bottom strip along the bottom padding;
  the ambient motion runs faintly behind the content; list bullets in the rendered text take the season's shape
  (bauble, clover, egg, star, heart, pumpkin); and an easter egg lies on `Schließen` / `Anlegen`: a reindeer in a Santa
  hat with a glass of sparkling wine, the lucky pig with a glass, a chick in its eggshell, a mask, two hearts, a ghost;
  a second one lies on `Löschen`. In the free room below the fields (at least 64 dp, at most 170 dp) a little tableau
  plays, such as a fir tree, a waving snowman, presents and a reindeer in the snow.
- **Board fly-bys:** besides the header's, a second `FlyByScheduler` (75 s behind) sends a big scene across the whole
  board every 2 to 3 minutes, over lanes and cards, without taking clicks (slot `BOARD_OVER`): Santa's sleigh with four
  reindeer ahead and a trailer of presents behind, or the Christkind; the chimney sweep and the lucky pig on a rocket,
  or a big rocket bursting; the Easter bunny dropping eggs; a streamer with a mask; Cupid with hearts; the witch with
  bats.
- **Motifs:** drawn in code from paths and circles in a 100 × 100 unit box (`season/Motifs.kt`, scenes in
  `season/Scenes.kt`), no bitmaps or fonts, sharp on 4K and free of licensing questions.
- **Extra dates dialog** (`Termine …`, `SeasonDatesDialog`): every season with its calendar window and extra dates,
  today's season marked `heute`; a date field preset to today adds a date, a chip's ✕ removes one, each saved at once
  with `PUT /api/seasons/{id}/extra-dates`. A date of another season is refused and shown in the interface language ("Der 01.03.2027
  gehört schon zu Fasching."), composed from the list the dialog shows; a `403` (the admin role was taken away
  meanwhile, `SeasonSave.Forbidden`) shows `Das dürfen nur Administratoren.`. The board switches through the next
  snapshot. The dialog is reached from the section `Verwaltung`, so only administrators see it.

## Help pages

The entry `KI-Tools verbinden …` of the user menu (see User menu) opens the overview `/help/` (`HELP_OVERVIEW` in
`Strings.kt`) in a new tab (`Navigator.open`, `window.open(url, "_blank", "noopener")`), so the board tab stays
connected; the overview links the five guides (spec `web-help`).

The pages are plain static files in `composeApp/src/wasmJsMain/resources/help/`, not Compose screens: a link works
without sign-in and without loading the Wasm bundle, so it can be sent to a colleague, and the browser's find, zoom
and translation work.

| Address | Content |
| --- | --- |
| `/help/` | overview, links to the five guides and the board |
| `/help/claude-code.html` | `claude mcp add …`, `/mcp` → `Authenticate` |
| `/help/claude-app.html` | claude.ai / Claude Desktop custom connector with own OAuth client `cms-kanban` |
| `/help/copilot-vscode.html` | user `mcp.json`, client id prompt, Agent mode |
| `/help/chatgpt.html` | developer mode, `Create` connector with OAuth client `cms-kanban` |
| `/help/gemini.html` | Gemini CLI: `kanban` entry with `httpUrl` and `oauth` in `~/.gemini/settings.json`, `/mcp auth kanban`; not the Gemini app |

- Every page holds its content once per language as `<div class="lang" lang="xx">` (nav, main, footer); `help.js`
  shows the block of the interface language that `/language.js` resolves exactly as the client does (address `lang=`,
  the menu's stored choice, the browser's languages, the installation's default language) and titles the page with its
  `h1`. Without script the English block shows.
- Every page has the same order: what you need, add the server, sign in, try it, disconnect. Each
  shows when its menu paths were last checked, because the vendors change their dialogs; how to update them is in
  [mcp.md](mcp.md#help-pages-for-colleagues).
- `help.css` uses the board's palette and follows the system's light or dark mode (the board's own theme choice lives in
  the Wasm client's `localStorage` and is not read); one column of at most 46 rem.
- `help.js` (served from `'self'`, no inline script, so the CSP is unchanged) adds a copy button (`Copy`,
  `Kopieren`, …) to every element with `data-copy`; without script the values are still selectable text.
- nginx serves `/help/` with `try_files $uri $uri/index.html =404`, so an unknown help page is a `404`, not the board;
  `/help` redirects to `/help/` (relative redirect, `absolute_redirect off`). The dev server answers unknown paths with
  the single page.
- Each of the five setup pages has a step "3. Standard-Board festlegen" with a field `Standard-Board` (`Default
  board`, …; default `cms`): `help.js` keeps it to lowercase letters, digits and `-` and writes it after the sentence
  start held in `data-board` (`Merk dir: Mein Standard-Board im Kanban ist <name>.`, `Remember: my default board in
  the Kanban is <name>.`, …), so the copy button copies the sentence for the LLM tool's memory. The step says where each tool keeps it. Server addresses and commands are the plain
  `https://<host>/mcp` for every board.
- Addresses are placeholders in the files (`__KANBAN_URL__`, `__KANBAN_HOST__`): nginx replaces them in every HTML
  and plain-text answer with `KANBAN_PUBLIC_URL` of the web container, or, when it is empty, with the address of the
  request (scheme from `X-Forwarded-Proto`). Links marked `data-account` get the account console
  (`oidcUrl` + `/account`) from `GET /api/access`. The dev server replaces nothing, so `help.js` and `start.js`
  fill in the page's own address there.
- The overview and the five setup pages show the shortcut sentence in the page's language
  (`Lies kanban.example.com/ai und verbinde dich mit dem Kanban`, `Read kanban.example.com/ai and connect to the
  Kanban`, …) with a copy button near the top. `/ai` itself stays English, written for LLMs.
- Each page also has a note for boards without sign-in (open mode): `help.js` reads `GET /api/access` and, in open
  mode, shows that the server address is enough and the sign-in steps are skipped. Without script, or when the
  request fails, the pages describe the setup with sign-in.

### Connection guide for LLM tools

`resources/ai.txt` is the setup written for an LLM (content and purpose: [mcp.md](mcp.md#connection-guide-for-llm-tools-ai)).

| Address | Answer |
| --- | --- |
| `/ai` | `ai.txt` as `text/plain; charset=utf-8` |
| `/llms.txt` | the same file |
| `/ai/` | `301` to `/ai` |

nginx serves all three with exact `location =` blocks, the shared security headers and `Cache-Control: no-cache`.
`index.html` points to it for tools that fetch `/`: `<link rel="alternate" type="text/plain" href="/ai">`, a meta
description and a line with `https://kanban.example.com/ai` below the loading message, a sibling of
`#kanban-loading` (which `main.kt` overwrites when WebGL is missing) hidden by the same `data-kanban-started` rule.
`/language.js` sets the page's `lang` and `/start.js` writes both texts in the interface language.

## Languages

The interface exists in English (`en`), German (`de`), French (`fr`), Italian (`it`), Spanish (`es`) and Ukrainian
(`uk`), spec `web-languages`. Card texts, board names, people's names and personal lane names are shown as entered.

```mermaid
flowchart LR
  A["lang= in the address<br/>(not stored)"] -->|none| B["choice of the menu<br/>localStorage kanban.language"]
  B -->|System| C["first of navigator.languages<br/>that is one of the six"]
  C -->|none| D["defaultLanguage of GET /api/access<br/>KANBAN_DEFAULT_LANGUAGE, default de"]
  D -.->|before the answer, or when it fails| E["de"]
```

- **Which language:** `resolveLanguage` in `Language.kt`: the address parameter `lang=<code>` (pins the page, never
  stored, an unknown code is ignored), then the menu's choice in `localStorage["kanban.language"]` (absent for
  `System`), then the first of `navigator.languages` whose primary subtag is one of the six (`de-AT` → German), else
  the installation's default language. `LanguageState` holds it, sets `<html lang>` and stores a menu choice; a choice
  in the menu replaces a pinned language on that page. `system` is what `System` stands for (shown in the menu as
  `System (Deutsch)`).
- **Installation default:** the backend's `KANBAN_DEFAULT_LANGUAGE` (default `de`), the same setting as for mails to
  people whose language is unknown. `main.kt` passes `defaultLanguage` of `GET /api/access` to
  `LanguageState.setDefault`; until then, and when the call fails, German stands in. A browser whose language is one
  of the six never sees the default: an `en-US` wall stays English unless its address carries `lang=de`. The static
  pages do the same in `/language.js`: German at once, and only when the browser named no supported language they ask
  `/api/access` and switch through a `kanban-language` event if the default differs.
- **Texts:** `interface Strings` has one property or function per text; `StringsEn`, `StringsDe`, `StringsFr`,
  `StringsIt`, `StringsEs` and `StringsUk` implement it, so a missing translation does not compile. Ukrainian counts
  with `ukrainianPlural` (one / few / many) and avoids gendered verb forms, as a person's gender is not known. Texts with values are functions
  (`removePersonText(name, openCards)`), so plurals and word order stay per language. Composables read
  `strings` (`LocalStrings`, provided by `ProvideStrings` around everything in `main.kt`, a change recomposes);
  `BoardStore` reads the current language through a function when it makes a notice. Only characters the bundled
  fonts draw: Latin-1 plus `– … „ “` (French and Italian use the straight apostrophe), and Cyrillic with `’` and `№`
  from `NotoSansCyrillic-{Regular,Medium,Bold}.ttf` (Noto Sans subsets, OFL, about 50 KB each). `WithFallbackFonts` in
  `main.kt` preloads them into the `FontFamily.Resolver` as fallback fonts before the first frame, so the Wasm runtime
  never tries to download a font for a missing glyph (the CSP would block it); every other character keeps the default
  font.
- **Dates:** `DateTexts` per language (weekday and month abbreviations, order): the due line `Di., 8. Dez.` /
  `Tue, Dec 8` / `Вт, 8 груд.` (with the year when it is not this year), the tile's `08.12.` (`Dec 8` in English), the dialog's `08.12.2026, 14:05` /
  `Dec 8, 2026, 14:05`. The due date field takes and shows `DD.MM.YYYY` in every language.
- **Server identifiers:** REST and MCP keep their values; the client translates lane `kind` `OPEN` (`Offen`,
  `Open`, `Ouvert`, …, `Strings.laneName`), the season names by id (`Strings.seasonName`) and its own error texts.
- **`Accept-Language`:** `KanbanApi` sends the interface language's code on every request (the browser's header would
  name the system, not the menu choice).
- **Check:** `./gradlew check` runs `checkUiStrings`, which fails on a string literal with an umlaut or a literal word
  in `Text(`, `label =`, `contentDescription =` … outside the `Strings*.kt` files.
- **Adding a language:** add a `StringsXx` and `DateTextsXx`, an entry in `enum class Language`, a block in each help
  page and the start texts in `start.js`, the code in `language.js`'s `SUPPORTED` and labels in `help.js`; on the
  backend an entry in `language.Language` and a `NotificationMessagesXx` bundle. Check that the bundled fonts draw its
  script (else add a subset as for Cyrillic). The French, Italian, Spanish and Ukrainian texts were written by Claude;
  a native speaker's review is a welcome contribution.

## Markdown in card texts

Card texts are stored as plain Markdown; the client renders a small, **line-based** subset of it on the board, in the
compact kiosk card and in the opened card (`web-markdown` spec). Parser in `MarkdownLine.kt`, renderer to an
`AnnotatedString` with drawn bullets and checkboxes in `RenderMarkdown.kt`, all pure and unit-tested.

| Written | Shown |
| --- | --- |
| `**fett**`, `__fett__` / `*kursiv*`, `_kursiv_` / `***beides***` | bold / italic / both (underscores only at word boundaries) |
| `==Text==`, `==🔴Text==` | coloured background; 🔴 🟠 🟡 🟢 🔵 🟣 🟤 ⚫ pick the colour, yellow without one |
| `- `, `* `, `+ ` / `1. ` | drawn bullet / number as written; two spaces or a tab per level, at most four |
| `- [ ] ` / `- [x] ` | empty / ticked box (ticked text muted) |
| `[Text](https://…)`, bare `https://…` | link; only `https://`, `http://`, `mailto:` |
| `# ` … `###### ` | bold heading; on the board never larger than the card title |
| `` `Text` `` | inline code: monospace on the code background, nothing inside interpreted (backslashes too) |
| ```` ``` ```` / ```` ```bash ```` … ```` ``` ```` | code block: the lines between two fences monospace on the code background, exactly as written |
| `\*`, `\_`, `\=`, `\[`, `\#`, `` \` ``, `\\` | the character itself |

- Every stored line is one rendered line; block quotes, tables and markup that is not closed on its line stay as
  written. Text without markers looks as before.
- **Code:** a backtick pair with at least one character between it on one line is inline code (`Span.code`), checked
  before links, highlights and emphasis, whose closer searches skip it; an unclosed backtick or an empty pair stays as
  written. A fence is a line `` ^```[A-Za-z0-9_+#.-]*[ \t]*$ ``; fences pair top-down, a last fence without a partner
  opens no block, and the title line is never a fence. `codeBlockLines(lines, firstLine)` in `MarkdownLine.kt`
  marks both fences and the lines between them (same rule as `CODE_FENCE` in `CardRules.java`, see the REST docs'
  checklist counts). `renderMarkdown` takes these lines as `codeLines` (default: computed from its own text, title
  excluded) and skips `parseMarkdownLine` for them: a fence renders as an empty line, a content line as one raw code
  span, so no bullets, checkboxes or headings inside and the line count stays the same. `CardTile` (board and kiosk)
  computes `codeBlockLines` on the unclipped rest and passes it with the clipped text, so a block cut by the line
  limit still renders as code. Code spans get `MarkdownStyle.codeFont` at `0.9.em` and `BoardColors.codeBackground`
  (black at 9 % in light, 25 % in dark, translucent so it suits every card background; checked in
  `HighlightColorsTest`). The background covers the glyphs only, so a block has a ragged right edge. The text field
  for editing keeps its normal font.
- **Monospace font:** the wasm canvas has no system fonts (`FontFamily.Monospace` would draw the default
  proportional font), so the client bundles JetBrains Mono NL Regular (`composeResources/font/JetBrainsMonoNL-Regular.ttf`,
  ~205 KB, `compose.components.resources`, loaded in `markdownStyle()` via `Res.font`). The NL variant has no
  ligatures, so `->` or `!=` are drawn as written. Licence: SIL Open Font License 1.1, text in
  `composeResources/font/OFL.txt` next to the font. Until the font has loaded, code is drawn in the fallback font
  and reflows once.
- **Icons (emoji and symbols):** card texts may hold emoji and Unicode symbols (✅ ⚠️ 📞 ➜ ★); they are stored as
  typed. The client bundles Noto Color Emoji 2.057 in its COLRv1 build (`composeResources/font/NotoColorEmoji.ttf`,
  5.0 MB, 2.9 MB gzip on the wire) and a subset of Noto Sans Symbols 2 (`NotoSansSymbols2-Regular.ttf`, 0.49 MB,
  0.2 MB gzip; without the 364 characters the emoji font also has),
  both SIL OFL 1.1 (`OFL-NotoColorEmoji.txt`, `OFL-NotoSansSymbols2.txt` next to them). `LoadIconFonts` in
  `FallbackFonts.kt` registers them as fallback fonts 1.5 s after the first screen (the start gate waits only for the
  small Cyrillic fonts) and tries again every minute after a failed download. Until then icons are boxes; afterwards
  they turn into icons without a reload, in tiles, kiosk, `/me`, done view, the opened card and the text field. Emoji are drawn in colour, composite ones
  (skin tone, ZWJ sequences, flags) as one icon; symbols that are not emoji (➜ ★) in the text colour. Characters that
  are emoji with text presentation by default (⚠ ☎ ✔) are always colour emoji: with both fonts having them, Skia's
  fallback picked either one depending on the line, hence the subset. The 8 highlight emoji keep their meaning after
  `==` and are drawn as emoji anywhere else. The font fallback alone is not enough: the default font has a few emoji
  as black symbols (`⚠`), so Skia never falls back for them whatever `U+FE0F` says, and in the production build text
  laid out before the fonts were registered keeps its boxes, and inside a span of the emoji font a missing glyph does
  not fall back to Symbols 2. So once loaded, both fonts are provided as `LocalIconFonts` (`IconFonts`, with the code
  points of Symbols 2 read from its `cmap` by `fontCoverage` in `markdown/FontCoverage.kt`), and `withIconFonts`
  (`markdown/IconFonts.kt`, tested in `IconFontsTest` and `FontCoverageTest`) puts them as spans on every run of emoji
  and symbols (U+2300–23FF, U+2600–27BF, U+2B00–2BFF, U+1F000–1FAFF, anything followed by `U+FE0F`, joiners, keycaps,
  tags): Symbols 2 on the code points it has (➜ ★), the emoji font on the rest. That happens in `renderMarkdown`
  (through `MarkdownStyle.iconFonts`) and in `EmojiBlockTransformation` for the text field. The new spans change the
  text, so Compose lays it out again. Card text in plain `Text` outside these (notices) relies on the fallback alone. UI texts (`Strings`) still use no emoji, as the fonts come
  late.
- The card limits (title 2, details 3, compact 2 lines) and the `…` rule count rendered lines and visible characters.
- **Board:** checkboxes and links are drawn but inert; a click opens the card, a long press drags. Kiosk: nothing reacts.
- **Opened card:** shown rendered. A checkbox click toggles `- [ ]` / `- [x]` in the draft and is saved at once (see
  "Autosave of an opened card"; for a new card it goes out with `Anlegen`); a link opens in a new tab. A click
  elsewhere on the text switches to the text field (raw text) with the cursor at the clicked place: `PressTracker` in
  `CardDialog.kt` records the press position (pointer input on the `Initial` pass, not consumed, forgotten after the
  gesture's `Final` pass), `getOffsetForPosition` of the text layout gives the rendered offset, and `sourceOffset`
  (`markdown/SourceOffset.kt`) maps it back: same source line (one rendered line per source line), bullets,
  checkboxes, indents and a numbered item's number to the start of the item's text (`contentStart`), otherwise a
  forward match of the rendered characters in the source line, so the cursor lands right in front of the clicked
  character, behind hidden markers (`**`, `==🔴`, `[`, escapes); right of a line's end → end of the source line; code
  block lines column by column. A click below the last line appends a line break (unless the text is empty or already
  ends with one) and puts the cursor into that new last line; it is not an undo step, and since the autosave compares
  the trimmed text it saves nothing on its own. On gaining the focus, the text field of Compose for Web reports a
  cursor of its own (the end of the text, or shifted by one per colour emoji before the cursor, which
  `EmojiBlockTransformation` shows as one character); `CursorOnFocus` replaces the first change that only moves the
  cursor after the switch with the placed one, so the browser's input gets it too. Activating the text by keyboard (`Enter`) or typing a character with
  a fine pointer puts the cursor at the end (the character appended). Keys that type no character (`Pos1`, `Ende`, `Bild auf` / `Bild ab`, arrows, `Einfg`, `Entf`, `F1`–`F12`,
  lock and modifier keys, `Tab`, `Enter`, `Backspace`) are ignored there: Compose/Wasm reports the DOM `keyCode` of
  some of them as a printable code point (`Ende` would type `#`), so `typedChar` rejects them by `Key`
  (`NON_PRINTING_KEYS`) before looking at the code point. `Vorschau` in the toolbar switches back to the rendered view of the current draft, as often as wanted;
  switching keeps the draft (text, ticked boxes, fields) and, for an opened card, saves the text at once; for a new
  card it sends nothing, so `Anlegen` and `Abbrechen` work from either view. Back in the rendered view the dialog
  itself has the focus (a phone keyboard closes, the shortcuts keep working), and click, typing and checkboxes work
  as on opening. A new card starts in the text field and can switch to `Vorschau` too. Both views are one flag,
  `editing`, in `CardDialog`; the draft lives apart from it.
- **Tap outside the text field:** while the text field is shown, a tap (press and release without dragging)
  anywhere in the dialog outside the text field (frame, label and counter below), the toolbar and the scrollbar
  gutter switches to the rendered draft like `Vorschau`. The tapped element still does its own thing: a quick-pick
  button assigns, the priority switch toggles, `Schließen` closes, `Anlegen` creates, a tap into the due date field puts
  the cursor there and that field keeps the focus; otherwise the dialog has it, so a phone keyboard
  closes. No switch for scroll drags, a right click, two fingers, a tap that only closes the colour menu, and while
  the card is being created or deleted (a running autosave does not block it).
  Keyboard users switch with `Vorschau`; moving the focus with `Tab` does not switch.

  The dialog watches presses in the `Initial` pointer pass and never consumes them, so its children see every press
  as before. The excluded areas are window bounds recorded on layout; the press position decides, so a text selection
  dragged out of the field never switches. After the switch the focus effect waits one frame (text fields take the
  focus on pointer up) and focuses the dialog only if the due date field does not have it.
- **Toolbar while editing:** above the text field (not on the rendered text) 40 dp icon buttons with a tooltip and
  a screen reader name: first `Rückgängig` and `Wiederholen` (see "Undo and redo" below), set apart by a 12 dp
  spacer, then `Fett`, `Kursiv`, `Liste`, `Checkbox`, `Link`, `Hervorheben`, `Icon`, and set apart by a spacer at
  the end of the row `Vorschau` (eye icon; icons from Material Symbols in `theme/Icons.kt`). None of them takes the
  focus (`focusProperties { canFocus = false }`), so they act on the text field's cursor and selection, and the focus
  goes back to the field after each formatting click. `Vorschau` closes an open menu and switches to the
  rendered view. All are disabled while the card is being created or deleted, not during an autosave;
  `Rückgängig` / `Wiederholen` also while there is nothing to undo / redo.

  | Button | With a selection | Without |
  | --- | --- | --- |
  | `Fett` / `Kursiv` | `**…**` / `*…*` around it, still selected | `****` / `**`, cursor in the middle |
  | `Liste` | every touched line after its leading spaces: `- ` added where missing; removed when all lines are `- ` items | same, on the cursor's line |
  | `Checkbox` | every touched line becomes `- [ ] `, replacing `- ` / `* ` / `+ `; removed when all are checkbox items | same, on the cursor's line |
  | `Link` | an address (`https://`, `http://`, `mailto:`) becomes `[](address)`, cursor in the brackets; other text `[text](https://)` with `https://` selected | `[](https://)`, cursor in the brackets |

  A selection ending right at the start of a line does not touch that line. Bold, italic and links are not removed
  by a second click. The edits are pure `TextFieldValue` functions in `MarkdownEditing.kt` (`wrapInline`,
  `toggleBullet`, `toggleCheckboxItem`, `insertLink`, `applyHighlight`, `insertText`, next to `toggleCheckbox` of the rendered
  view), unit-tested in `MarkdownEditingTest`.
- **Highlight menu:** `Hervorheben` opens a `DropdownMenu` with 8 drawn circles (`theme/HighlightColors.kt`, light
  and dark tints, none like the overdue orange), named by their colour. With a selection a colour wraps it as
  `==🔴…==`, inside a highlight it recolours it, otherwise it inserts `==🔴==` with the cursor inside. The popup is
  not focusable (`PopupProperties(focusable = false)`), so the text field keeps its caret and a phone keyboard stays
  open; it closes on a pick, on a click outside and on `Esc`, which the dialog's key handler catches first so it
  closes only the menu.
- **Icon menu:** `Icon` (smiley icon) opens a `DropdownMenu` of the same kind with a 9 × 8 grid of `CARD_ICONS`
  (`markdown/CardIcons.kt`), one theme per row: office and IT work (✅ ❌ ⚠️ ❗ ❓ ℹ️ ⭐ 🔥 💡, 📞 📧 💻 🖥️ 🖨️ 📱 🔑 🔒 🔧,
  📦 🚚 📅 ⏰ ⏳ 📌 📎 📝 📄, 💶 👤 👥 🏢 🚗 ➡️ 🎉 🎂 ❤️), faces (😀 😃 😄 😁 😆 😅 😂 🤣 😊, 😉 😏 😋 😛 😜 😎 🤔 😬 😢),
  hands (👍 👎 👌 ✌️ 🤞 👏 🙌 💪 🙏) and people (👋 🤝 ✋ 👊 🤦 🤷 💃 🕺 🥳); no highlight emoji, checked in
  `CardIconsTest`. A pick inserts the icon at the cursor or over the selection, cursor after it (`insertText`), as one undo step; the focus stays in the field. One state
  (`ToolbarMenu`) says which of the two menus is open, so `Esc`, a click outside and `Vorschau` treat both alike.
  Icons can also be typed with the system's emoji keyboard.
- **Undo and redo:** the dialog keeps one history of the card text, with cursor and selection, from opening until
  closing (`cards/TextHistory.kt`, pure, unit-tested in `TextHistoryTest`). Steps are: a run of typing, deleting and
  pasting with less than one second between the changes (the autosave pause); each formatting or colour button; each
  checkbox tick or untick in the rendered view; the character typed in the rendered view that switches to the text
  field; each list continuation or ended list (see "Lists continue on Enter"). Moving the cursor or the selection alone is no step. A new change after an undo drops what could have been
  redone; the history keeps the last 100 steps. `Rückgängig` / `Wiederholen` in the toolbar and `Ctrl+Z` /
  `Ctrl+Y` / `Ctrl+Shift+Z` (also with `Cmd`) act in the text field and, keys only, in the rendered view while
  the due date field does not have the focus; there the field keeps its own undo. The dialog's
  key handler consumes the keys, so the text field's built-in undo, which does not see toolbar edits or ticks, never
  runs. Undo and redo cover the card text only (not person, priority, `Liegt noch rum`, due date). An
  undone or redone text is a text change like any other: in the text field it is saved after the pause, in the
  rendered view at once, for a new card it goes out with `Anlegen`; the focus stays where it was. Disabled while
  the card is being created or deleted and while the person picker is open.
- **Lists continue on Enter:** Enter on a list item line (`- `, `* `, `+ `, `1. `, `- [ ] `, `- [x] `, after
  leading spaces or tabs) below the title and outside a closed code block starts the next line with the same
  indentation and the next marker: a bullet repeats, a number counts up (`9.` → `10.`), a checkbox continues as an
  empty `- [ ] `. With the cursor in the middle of the item the rest of the line moves into the new item. Enter on an
  item that holds nothing but its marker clears the line instead (no new line), which ends the list. With the cursor
  in the leading spaces or the marker, on the title line, on plain lines and inside a code block Enter is a plain line
  break; `Shift+Enter` always is. The pure function `continueList(previous, next)` (`markdown/MarkdownEditing.kt`,
  unit-tested in `MarkdownEditingTest`; markers from `listMarker` in `MarkdownLine.kt`, the parser the renderer uses)
  looks at the value change, not at the key: it acts only when exactly one `\n` replaced the old selection and the
  cursor sits right after it, so the Enter of a touch keyboard, which often sends no key event in a browser, works
  too, and a paste with line breaks is left alone. `CardDialog.typeText` records a continued value as an undo step of
  its own, so one `Ctrl+Z` returns to the text before Enter. `Shift+Enter` sets a one-shot flag in `onDialogKey`
  (cleared by any other key) that makes the next change skip `continueList`. No outdent and no renumbering of later
  items.
- **Colour emoji in the field:** the web font has no emoji, so `EmojiBlockTransformation` draws each of the 8 as a
  coloured block; the stored text keeps the emoji, and Backspace / Delete remove a block as one character.

## Kiosk mode

![A board in kiosk mode on a 1920×1080 wall screen](images/kiosk.png)

A wall screen opens a board with `?kiosk=1`, for example `https://kanban.example.com/cms?kiosk=1` (the old
`/?kiosk=1` is replaced by the kiosk address of the installation's default board, `KANBAN_DEFAULT_BOARD`). The reference wall is a 28" at 1920×1080, Chromium without mouse and keyboard on a
small Celeron N3160 machine.

```sh
chromium --kiosk --force-device-scale-factor=1.5 'https://kanban.example.com/cms?kiosk=1&lang=de'
```

`lang=de` pins the wall to German whatever the kiosk browser's language is (see Languages).

- **Size:** the scale factor is the only size switch; Compose follows the browser's `devicePixelRatio`. At 1.5 the
  window is 1280×720 dp, so the wall type (≥ 2400 dp) does not apply. 1.25 is too small across the room.
- **Flag:** read from the address only and never stored in `localStorage`; another browser never switches into it.
  It survives the first sign-in because the page path and query are restored after the redirect back (see Sign-in).
  The client sends `kiosk=1` with snapshot and stream, so the server leaves out the kiosk account's own lane; any
  board can have a wall screen (`/elektrik?kiosk=1`).
- **Hidden:** `+ Karte`, the user menu's normal entries (help, theme, `Abmelden`), the unread icon and the unread dots
  on cards; a person icon with the `Kiosk-Modus` and `Saison-Deko` switches stays. Board name, `n überfällig` and the out-of-date
  indicator stay.
- **Read only:** cards have no click, hover or press effect, no drag, no dialog; the done and assign targets never
  appear. A stray touch changes nothing.
- **Lanes:** all side by side at equal width (an empty `Offen` narrow, see above), no minimum, no horizontal scroll,
  at any width. From 6 lanes on a smaller
  type and spacing set (`Typography.dense()`, 85 %) is used; about 5 lanes keep full-size headings at 1280 dp.
- **Overflowing lanes:** a lane never scrolls or cuts a card off. `FittedCards` measures the lane's cards: if they fit,
  normal cards; otherwise all compact (title and text in at most two lines, no details line); if even that is too
  much, as many compact cards as fit from the top in server order and then `+N weitere`. The server's order is its
  priority, so the hidden cards are the lowest. Measuring happens on a new snapshot or window size, not per frame.
- **Load:** apart from the seasonal decoration no animation runs at the wall, and lanes and cards are drawn only on a
  new snapshot or a connection change. Without a season a minute without changes requests no frame; during a season
  only the decoration layers redraw, about 30 times a second (the wall machine at about 40 %). `/cms?kiosk=1&season=0` switches the decoration off
  for the wall alone.
- **Reload after a deploy:** `VersionWatcher` reads `/version.json` once a minute and remembers the first `version`
  it gets. When a later answer names a different one, the page reloads; the address keeps `/cms?kiosk=1` and the refresh
  token is in `localStorage`, so the board comes back signed in. Failures, time-outs (10 s), non-`200` answers and
  unreadable JSON are ignored (a deploy in progress), so the dev server, which has no version file, never reloads.
  The version is a fingerprint of the client files (see Delivery), so a backend-only deploy keeps it. Outside kiosk
  mode nothing is checked. Restarting the kiosk browser stays as the manual fallback, for example for a client from
  before the watcher.
- **Sign-out at the kiosk:** clear the browser's site data for the host; the next start shows the login.

## Commands and drag and drop

| Action | UI | API |
| --- | --- | --- |
| Create | `+ Karte`, dialog with text, due date (`Tage` / `Datum`), `Hohe Priorität`, `Liegt noch rum`, person (optional) | `POST /api/cards` with the open `board` (empty due date and normal priority left out) |
| Edit | tap or click a card; the full text, extended by writing on, due date, priority, person | `PATCH /api/cards/{id}` (due date, priority and `assignee` only when changed) |
| Delete | `Löschen` in the card dialog, with confirmation | `DELETE /api/cards/{id}` |
| Move | drag onto a lane position | `POST /api/cards/{id}/move` with `assignee`, `position` in the view and the open `board` |
| Finish | drag onto `Erledigt` or `Erledigt` in the card dialog, `Rückgängig` in the snackbar | `POST …/done`, undo `POST …/reopen` |
| Assign to anyone | drag onto `Zuweisen`, pick from `Offen` + `GET /api/lanes` | `POST …/move` without position |

Drag and drop is own gesture code, not the HTML5 drag and drop API (which ignores touch and gives no control over
the preview):

- **Mouse** drags as soon as the pointer moves past the touch slop. **Touch** drags only after a long press, so a
  swipe still scrolls.
- `DragState` at board level holds the dragged card, the pointer and the last laid-out bounds of every lane, card and
  drop target. `resolve` is pure: `Erledigt` / `Zuweisen` win (they float above the lanes), otherwise the lane under
  the pointer, with the index = number of the lane's other cards whose centre is above the pointer, matching the
  server's `move`. Unit-tested in `DragStateTest`.
- The index is a position in the lane as this board shows it; the server keeps the card within its group (this
  board's cards or the foreign ones) and its priority block, so a foreign card dropped among the board's cards lands at
  the end of the board's cards, at the top of the foreign ones.
- A drop outside every target, or on the card's own slot, sends nothing.
- If a snapshot removes the dragged card mid-drag, the board takes over the gesture until release; the server's
  `404`/`409` then shows as a notice.
- `move` answers with the board, which is shown at once; the other commands wait for the next snapshot.

**Mark read on open:** opening an existing card whose `unread` is true sends `POST /api/cards/{id}/read`
(`BoardStore.markRead`); the next snapshot drops the dot and lowers the header count. While the dialog is open, each
snapshot that shows the open card unread (a colleague changed it, and the dialog shows the change) marks it again.
`cards/ReadMarker` judges each pair of snapshot and open card once, so recomposing never sends a duplicate, and a read
card or a new card sends nothing. A failed mark is only logged; the dialog works on and the card is marked on the next
opening. Unit-tested in `UnreadTest`.

**Card dialog layout:** chosen from the browser window's width (`LocalWindowInfo`, not the dialog's own
constraints) by the pure `cardDialogLayout` in `cards/CardDialogLayout.kt` (unit-tested in `CardDialogTest`); the
threshold is `TWO_COLUMN_MIN_WIDTH = 960.dp`. Both layouts share one shell: a `Dialog` with
`usePlatformDefaultWidth = false` and a `Surface` with the `AlertDialogDefaults` shape, colour and elevation, 24 dp
padding, title in `headlineSmall` and the button row at the bottom. Material's `AlertDialog` caps its width at 560 dp,
so it is not used here (the person picker and the delete confirmation still are).

```mermaid
flowchart TB
    W{"window width ≥ 960 dp?"}
    W -- no --> One["One column, up to 560 dp wide:<br/>text, then the fields;<br/>the whole content scrolls"]
    W -- yes --> Two["Two columns, up to 1040 dp wide, up to 1000 dp tall:<br/>left: text filling the height, scrolls by itself<br/>right (320 dp): fields, scrolls on its own if needed"]
    One --> Row["button row at the bottom, full width"]
    Two --> Row
```

- **One column** (phone, narrow window): `min(560 dp, window − 48 dp)` wide, at most `window height − 48 dp` tall.
  The text part (toolbar and text field while editing, the rendered text otherwise) comes first, the fields below;
  the whole content scrolls, with a scrollbar in a gutter on devices with a mouse. The text field grows to 20 lines
  and then scrolls inside; the rendered text grows from 112 to 440 dp and then scrolls in its frame.
- **Two columns** (window at least 960 dp wide): `min(1040 dp, window − 48 dp)` wide and
  `min(1000 dp, window height − 48 dp)` tall. The left column holds the text part and fills the height: the text
  field has no line limit, scrolls inside and follows the cursor; the rendered text takes the column's height (at
  least 112 dp) and scrolls in its frame, with its own scrollbar in a gutter outside the clickable frame, so a press
  on it never starts editing. The right column, 320 dp wide, holds everything else in the usual order (`Liegt noch
  rum`, due date, `Hohe Priorität`, `Für:`, quick-pick buttons, `Zuweisen an`, field errors, creator line,
  general error) and scrolls on its own, with a scrollbar, only when it does not fit (a wide but low window). The
  dialog content as a whole does not scroll.
- **Parts:** `CardTextPart`, `CardFieldsPart` and `CardDialogButtons` are private composables; all state (draft,
  `editing`, `textValue`, focus requesters, history, errors) stays in `CardDialog`, so both layouts show the same
  state. The text part is wrapped in `movableContentOf`, so a layout switch moves the text field instead of
  recreating it.
- **Resizing across 960 dp** switches the layout at once and keeps the draft, the view, the cursor, the selection
  and the focus; the switch itself sends no save. On Compose/Wasm the focus does not survive the move, so the dialog
  remembers which element took the focus last (`FocusMemory`: text field, due date or the dialog) and,
  read while composing the switch, the text's selection; one frame later it puts both back. A field that is gone
  after the switch hands the focus to the dialog.
- **Tap outside the text field** works the same in both layouts: `TapExclusions` keeps one bound per scrollbar
  (dialog content, right column, rendered text), and a press on any of them never switches the view.

Card dialog fields (create and edit alike):

- **`Fällig`** is the card's one deadline: a text field over the full column width with the segmented choice
  `Tage` | `Datum` (screen reader name `Fällig in`) in the line below, `Tage` when the dialog opens. Both modes
  edit the same `dueDate`; the client converts, the API only knows the date.
  - **`Tage`** takes a whole number from 0 to 365 (hint `0 bis 365`), meaning the browser's today plus that many
    days. An opened card shows the server's `dueInDays`, so `2` today reads `1` tomorrow, and an overdue card shows
    a negative number, which is no entry error as long as it is not edited. The supporting line shows the date with
    its weekday (`Sa 05.12.2026`).
  - **`Datum`** takes `TT.MM.`, `TT.MM.JJ` or `TT.MM.JJJJ` (hint `TT.MM.JJJJ`); without a year it means the next
    occurrence, today included (`05.01.` on 19.11.2026 is 2027-01-05). The supporting line shows the days until due
    (`noch 2 T.`).
  - Switching the mode converts a valid entry (`2` ↔ `05.12.2026`) and keeps its date, so the switch alone sends
    nothing; an invalid entry stays as typed and gets the new mode's hint.
  - Empty means the default deadline (supporting line `leer = Standardtermin in 7 Tagen`): left out on create, so the
    server sets creation date + 7; on an opened card emptying the field sends `dueDate: null`, which resets it to
    today + 7. An invalid entry (`400`, `31.11.`) keeps the dialog open with the hint at the field and sends
    nothing.
  - `DueField` in `CardDialog.kt` holds text, mode and the text the dialog last wrote with its date; `parseDueInput`,
    `formatDueInput` and `dueSupportingLine` (`Time.kt`) are pure and unit-tested (`DueFieldTest`). The
    browser's today is used for `Tage` and to complete a missing year; all users are in the board's time zone.
- **`Hohe Priorität`** is a switch, off for a new card; only a change is sent.
- **`Liegt noch rum`** is a checkbox, checked for an opened parked card. While checked, `Fällig` and
  `Hohe Priorität` are hidden, and saving sends `priority` `parked` without a due date (on an opened card with a due
  date `BoardStore.update` sends `dueDate: null`, which the server accepts). Unchecking it shows the fields again,
  the due date field empty in its mode, with the switch off; saving then sends `normal` or `high`, and the due date
  only when entered, so the server sets a fresh deadline (today + 7, shown as `7` in `Tage` mode after the save).
- **`Für:`** shows the chosen person (an opened card starts with its lane). Below it one button per lane with a
  `quickPickRank` from `GET /api/lanes`, in rank order and drawn in the lane's colour; the chosen one is filled. A
  click sets the person, saved at once for an opened card (the card moves lanes while the dialog stays open) and sent
  with `Anlegen` for a new one. The dialog loads the lanes when it opens; while loading, or when nobody is ranked,
  there are no buttons. `Zuweisen an` opens the searchable picker for everyone else, saved the same way.
- Each save of an opened card sends one `PATCH` with the fields changed since the last save; a changed person moves
  the card by age in the same request.

Autosave of an opened card (a new card instead has `Anlegen` and `Abbrechen` and sends nothing before `Anlegen`):

- **When:** the text one second after the last keystroke (formatting and colour buttons count as typing), and at once
  on switching to the rendered view and on closing; a ticked checkbox, a quick-pick button, a person from the picker,
  `Hohe Priorität` and `Liegt noch rum` at once; the due date when its field loses the focus (Tab,
  another field, closing), never while typing, so emptying the due date to type a new one does not reset it half way.
- **What:** `changes(saved, draft)` (`CardDraft.kt`, unit-tested) diffs the draft against the card as last saved:
  the opened card, then the server's answer to each successful `PATCH`, which `BoardStore.update` returns as
  `SaveResult.Saved`. A draft equal to it sends nothing, so opening and closing without a change sends no request.
- **How:** one loop per dialog, fed by a conflated channel. It waits out the one-second pause for typed text (each
  further keystroke restarts it; an immediate trigger cuts it short), validates the due date, sends one
  `PATCH` and only then takes the next trigger with the newest draft. So saves never overlap, and what changes during
  a save goes out with the next one; typing and the other fields stay usable meanwhile (`busy` is only set while
  creating or deleting).
- **After a save** the due date field shows the saved card's value in its mode (for example the server's fresh deadline after
  emptying the due date or unchecking `Liegt noch rum`), unless the field has the focus or was changed after that save
  was sent; the text field always keeps what was typed.
- **Status** in the button row between `Erledigt` at the left end and the buttons at the right: `Speichert …` while a save is pending or running, `Gespeichert` after
  the last one succeeded, `Nicht gespeichert` (error colour) after a failure or while an entry is invalid, nothing
  before the first change. The whole row is one full-width `Row` at the bottom of the dialog, across both columns in the
  two-column layout: the status takes the width the buttons leave; `Löschen` has 8 dp and `Erledigt` 16 dp
  horizontal padding. Below 440 dp of row width (`BoxWithConstraints`, a phone) the status stands in its own line
  above the buttons, 16 dp high even while empty so the buttons do not jump, and the buttons get tighter padding
  (`Erledigt` 8 dp, `Schließen` 12 dp, 4 dp gaps), so all three fit in one row at 360 px in every language. A new card's row is laid out the same way, with `Abbrechen` and `Anlegen`.
- **Buttons:** `Erledigt` (outlined) at the left end, `Löschen` and `Schließen` at the right; no `Speichern`, no
  `Abbrechen`. A slip in the text is undone with
  `Rückgängig` / `Ctrl+Z` (see "Undo and redo"); other fields are fixed by changing them again.
  `Schließen`, `Esc`, `Ctrl+Enter` and a tap next to the dialog all call `close()`: it commits the due date,
  sends what is pending, waits for a running save and then closes. With an invalid entry (hint at the field) or a
  failed save (notice, for example `Server nicht erreichbar`) the dialog stays open with the draft; closing again
  retries.
- **Finish** (`Erledigt`) runs the close path with a `finishing` flag: it commits the due date, sends what is
  pending and waits for a running save; where `close()` would close, it calls `onFinish` (`BoardStore.finish`,
  `POST /api/cards/{id}/done`) with the card as last saved, disables the buttons meanwhile and closes on success.
  The board's snackbar then offers `Rückgängig`, as after the drop on the done target; there is no confirmation. An
  invalid entry or a failed save keeps the dialog open as for `Schließen`, and the card stays open; a failed finish
  (for example a `409` because someone else finished it) shows the board's notice and leaves the dialog open. Team
  board and `/me` share the dialog, so both have the button; a new card's dialog does not. No keyboard shortcut.
- **Delete** drops pending changes and waits for a `PATCH` already on its way, so only the `DELETE` follows.

Keyboard: a new card's dialog puts the focus into the text; `Zuweisen an` opens the picker with the focus in the
search field, and after picking (or cancelling) the focus is back in the text, so a card can be written without the
mouse apart from choosing the person. An opened card puts the focus into the text with the cursor at the end, nothing
selected, when the device has a fine pointer (`matchMedia("(any-pointer: fine)")`: mouse or touchpad, also a tablet
with a mouse); on a touch-only device it focuses the dialog itself instead, so the on-screen keyboard stays closed.
Either way the dialog's keys work before any click, and the same choice is made again after the delete confirmation
closes.

Shortcuts in the card dialog, wherever the focus is inside it (one `onPreviewKeyEvent` handler in `CardDialog`, calling
the same actions as the buttons):

| Key | Effect |
| --- | --- |
| `Ctrl+Enter` / `Cmd+Enter` | new card: create, as `Anlegen`; opened card: save what is pending and close, as `Schließen`. Validation errors keep the dialog open |
| `Esc` | new card: cancel, as `Abbrechen` (the input is dropped); opened card: save what is pending and close, as `Schließen`. With the highlight menu open it only closes the menu |
| `Ctrl+Entf` (`Ctrl+Delete`) | opened card only: ask for the delete confirmation, as `Löschen` |
| `Ctrl+Z` / `Cmd+Z` | undo the last change of the card text, as `Rückgängig`; in the text field and the rendered view, not in the due date field |
| `Ctrl+Y`, `Ctrl+Shift+Z` (`Cmd` too) | redo, as `Wiederholen`; same places as undo |
| `Enter` in a list item (text field) | continue the list with the next marker, or end it on an empty item (see "Lists continue on Enter") |
| `Shift+Enter` (text field) | plain line break, never continues a list |
| `Enter` / `Esc` in the confirmation | delete / close only the confirmation |
| `Esc` in the person picker | close only the picker, as `Abbrechen`; the card dialog stays open. Handled by `PersonPicker` itself (`onPreviewKeyEvent`, as the confirmation does, since `onDismissRequest` does not fire for `Esc` on Wasm), so it works after a drop on `Zuweisen` too. The `Esc` removes the focused search field, which leaves the browser focus on `<body>` where Compose gets no keys; `restoreKeyboardFocus()` puts it back on the Compose canvas two frames later |

The keys are ignored while the card is being created or deleted and while the person picker is open (the picker
keeps its own keys); a running autosave does not block them.
In the text field `Ctrl+Entf` therefore no longer deletes the next word; `Ctrl+Backspace` still deletes the previous
one. On a Mac keyboard `Delete` is backspace, so the delete shortcut is PC only.

Errors: validation errors (`400`) appear at the dialog field they belong to (for example the 100000-character limit);
`404` and `409` and anything else appear as a short notice. The last board the server sent stays on screen, except
when its event stream answers `404` (the board was locked with a role the caller does not hold).

## Delivery

```mermaid
flowchart LR
    gradle["client-build job<br/>gradlew build + wasmJsBrowserDistribution"] --> image["cms-kanban-web image<br/>nginx-unprivileged + static files"]
    image --> web["service web"]
    traefik["Traefik<br/>kanban.example.com"] -->|"/api, /q (priority 100)"| backend["service backend"]
    traefik -->|"everything else (priority 1)"| web
```

- `client/Dockerfile` copies `productionExecutable` into `nginxinc/nginx-unprivileged:stable-alpine` (port 8080).
- One image runs everywhere: the client reads the mode and the OIDC settings from the backend (`GET /api/access`).
  The former `/config.json` is gone; nginx answers it with `404`, so a client cached from before gets a clear error
  and a reload fixes it. `KANBAN_OIDC_URL` and `KANBAN_OIDC_CLIENT_ID` on the web container are no longer read.
- The web container has two settings. `KANBAN_AUTH_ORIGIN` is the origin of the sign-in server (for example
  `https://auth.example.com`); it only widens the CSP (`connect-src`, `form-action`); empty, the image default and
  right for open mode, allows only `'self'`. `KANBAN_PUBLIC_URL` is the address the help pages, `/ai` and the start
  page name (see Help pages); empty, they name the address of the request.
- `/version.json` (`{"version":"<sha256>"}`) is written by the Dockerfile after copying the build: a SHA-256 over the
  sorted `sha256sum` lines of all served files (without source maps). Identical client files give
  the same version, so the image rebuilt for a backend-only push keeps it; any changed file gives a new one. The kiosk
  reloads on a change (see Kiosk mode). The dev server does not serve it.
- Caching: content-hashed `.wasm` files are cached for a year; `index.html`, `version.json` and
  fixed-name files are `no-cache` (a cached copy costs a `304`). gzip for Wasm, JS, CSS, JSON, SVG and the fonts
  (`.ttf` gets its own `location` with `types { font/ttf ttf; }`, as nginx's `mime.types` has no `ttf` and would send
  `application/octet-stream`, which `gzip_types` does not match). Unknown paths serve `index.html` (also
  `/?code=…&state=…`), except under `/help/`, where they are a `404`.
- Headers: a strict CSP (`script-src 'self' 'wasm-unsafe-eval'`, `connect-src 'self'` plus `KANBAN_AUTH_ORIGIN`), `nosniff`, no
  referrer. The refresh token in `localStorage` is why the CSP matters; card text is rendered as plain text only.
- Same origin as the API, so no CORS. Stack, reverse proxy and rollback: [operation.md](operation.md).

Browser support: Wasm GC is required (Chromium ≥ 119, Firefox ≥ 120); Safari is best effort. WebGL2 must be
available.
