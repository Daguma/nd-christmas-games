---
spec_id: MG-001
sidebar_label: "Plan"
sidebar_position: 2
title: "Christmas Song Bingo – technical plan"
status: approved
created: 2026-12-28
---

# MG-001: Christmas Song Bingo – technical plan

## Spec reference

- Spec: [spec.md](./spec.md)

## Architecture

- **The server is the only authority.** Cards, marks, drawn songs, calls and scores live in the API. Phones send actions and show what they receive.
- **Actions** are HTTP requests. **Updates** reach each phone through Server-Sent Events (SSE). Both ship with Spring MVC and the browser, so there are no new dependencies.
- After every change, each participant receives a fresh snapshot built for their role, so nobody receives another player's card. Reconnecting needs no replay.
- **State is in memory**, in a single API instance. A restart closes all rooms. There is no database.
- **Events:** `snapshot` (the state for that participant), `heartbeat` (every 5 s, a named event with data `{}`, so the page can tell a dead connection from a quiet room; after 12 s of silence it reconnects) and `closed` (`{"reason":"host-gone"}`, then the stream ends).
- **Identity without accounts:** joining sets a random token in an `HttpOnly`, `SameSite=Strict` cookie scoped to the room. It identifies a returning participant. The web app and API must share an origin.

## Back-end (apps/api)

Package `dev.ndchristmas.api.games.songbingo`.

| Part | Responsibility |
|---|---|
| `Room` | State machine: `LOBBY → ROUND → CHECKING → ROUND_OVER → LOBBY` |
| `CardGenerator` | 3x3 cards of 9 different songs, no repeated set, injectable randomness |
| `CallQueue` | Calls in arrival order, 5 s automatic calls, verdicts, penalties, line and bingo prizes |
| `Scoreboard` | 1 point per line, 3 per bingo, ties alphabetical |
| `RoomRegistry` | Room codes, join limits, dissolution |
| `Presence` | Who is connected, 30 s player and 60 s host grace periods |
| `RoomStreams` | SSE connections and heartbeat; writes on virtual threads, so a stalled phone blocks nobody |
| `JoinAttemptLimiter`, `ClientAddress` | Throttle wrong codes per phone |

All changes to a room run under that room's lock. Time comes from an injected clock and scheduler, so tests never wait.

### Endpoints

Base path `/api/song-bingo/rooms`.

| Method and path | Who | Action |
|---|---|---|
| `POST /` | anyone | Create a room with the host's name |
| `POST /{code}/participants` | anyone | Join with a name |
| `GET /{code}/events` | participant | SSE snapshot stream |
| `PUT /{code}/songs` | host | Save the song list |
| `PUT /{code}/referee` | host | Appoint the referee |
| `POST /{code}/games` | host | Start a game |
| `DELETE /{code}/games/current` | host | Finish the game |
| `POST /{code}/rounds` | host | Start another round |
| `POST /{code}/draws` | referee | Record a song |
| `PUT /{code}/marks/{songId}` | player | Mark a song |
| `POST /{code}/calls` | player | Call line or bingo |
| `POST /{code}/calls/current/confirmation` | referee | Confirm the verdict of the pending call |
| `DELETE /{code}/marks/{songId}` | player | Unmark a song |
| `DELETE /{code}/draws/last` | referee | Undo the last recorded song |

The confirmation sends `{ "callId": n }`, naming the call the referee saw.

### Snapshot

| Field | Sent to |
|---|---|
| `code`, `you`, `participants`, `referee`, `state`, `drawn`, `wins`, `scoreboard` | everyone |
| `songs` (as written) | host |
| `songList` (with ids) | referee, during a game |
| `card`, `marks`, `penalised`, `ownCallPending`, `out` | players with a card |
| `call` (`id`, `player`, `kind`; `songs` and `valid` only for the referee) | everyone, while a call is checked |
| `lastCall` | everyone, once a call has been resolved |
| `refereeAway` | everyone, during a game |

`state` is `CHECKING` while any call is queued. Winning songs are the `songs` ids of each entry in `wins`.

### Refusals

Errors are `application/problem+json` with a stable `reason` that the web app translates.

| Status | Reasons |
|---|---|
| 400 | `name-required`, `name-too-long`, `songs-required`, `title-too-long`, `too-many-songs`, `song-required`, `call-kind-required`, `call-id-required` |
| 401 | `not-in-room` |
| 403 | `not-host`, `not-referee`, `not-player` |
| 404 | `room-not-found`, `participant-not-found`, `song-not-found`, `song-not-on-card` |
| 409 | `name-taken`, `room-full`, `game-started`, `game-running`, `no-game`, `round-not-over`, `songs-missing`, `not-enough-songs`, `referee-required`, `not-enough-players`, `host-cannot-referee`, `player-cannot-referee`, `referee-away`, `no-round`, `already-drawn`, `nothing-drawn`, `checking-call`, `own-call-pending`, `line-incomplete`, `bingo-incomplete`, `call-penalised`, `prize-taken`, `already-called`, `no-call`, `stale-call`, `out-of-round` |
| 429 | `too-many-attempts` |
| 503 | `too-many-rooms` |

- Room codes: 6 characters without look-alikes (no `0/O`, `1/I`). After 30 wrong codes in a minute an address is throttled; correct joins are never counted.
- Behind the web proxy every request comes from the same computer, so the proxy forwards each phone's address in `X-Forwarded-For`. The API believes only its last entry, and only when the request comes from loopback. A throttled phone therefore never blocks another.
- Limits: names up to 20 characters, titles up to 100, lists up to 500 songs, 100 people per room, 100 rooms, 3 streams per participant. These only protect the server; the game sets no maximum in practice.
- A room whose host never opens the event stream is dissolved after 60 s. A join retried with the same name and the room cookie recovers its seat.
- While the referee is away during a game, a newcomer may join as a stand-in, with no card.
- Song lists drop blank lines and duplicates (ignoring case and spaces) before counting to 20.

### Catalog

`GameSummary("MG-001", "christmas-song-bingo", "Christmas Song Bingo", 3, null)`. The game has no maximum, so `maxPlayers` becomes nullable and the home page shows "3+ players". This changes a contract used by the API and the web app.

## Front-end (apps/web)

- Route: `/games/christmas-song-bingo`, with `?code=` for invitation links. The home card links to it.
- Components, under `app/games/song-bingo/`:

| Component | Shows |
|---|---|
| `entry` | Create a room, or join with code and name |
| `lobby` | Code and share link, participants, song list editor, referee choice, start |
| `card` | 3x3 card, marking, "Line" and "Bingo" buttons, drawn songs |
| `referee-console` | Pending songs with search, drawn songs, call review |
| `scoreboard` | Lines, bingos, score, next round or finish |
| `referee-away` | Notice that the referee is away, and the host's choice of a stand-in |
| `waiting-screen` | Someone in a game with no card who is not the referee |

- State: one `SongBingoStore` holds the latest snapshot as signals. It owns the `EventSource` and shows a "reconnecting" message while it is down.
- Invitation link: built from the page's own address. Opened on `localhost` or a loopback address, the lobby shows no link and asks the host to open the game with the computer's network address and create the room there (the seat cookie belongs to the address used).

## Accessibility plan

| Spec requirement | How | Test |
|---|---|---|
| Touch, mouse, keyboard | Native buttons; targets of at least 44px | Component tests, manual |
| 320px and up | Fluid 3x3 grid, wrapping titles, no truncation | Manual |
| Not color alone | Marked cells get an icon and `aria-pressed` | Component test |
| Announcements | One polite live region for draws, calls and results | Component test |
| Reduced motion | Animations only under `motion-safe` | Manual |
| Contrast and focus | Existing theme tokens | Manual |

## Testing strategy

Test first: each task starts with a failing test for its criteria.

| Criteria | Level |
|---|---|
| AC1–AC7, AC33 | API (MockMvc) and `entry` component |
| AC8–AC11, AC35, AC41 | API and `lobby` component |
| AC12, AC13, AC34 | `CardGenerator` unit and API |
| AC14–AC17, AC37 | `Room` unit, API and `referee-console` component |
| AC18–AC25, AC30, AC36 | `CallQueue` unit, API and `card` component |
| AC26–AC28, AC42 | `Scoreboard` unit and component |
| AC29, AC38 | `Room` unit and API |
| AC45–AC48 | `CallQueue` unit with a fake clock, API and `card` component |
| AC49 | `Room` unit, API and `referee-console` component |
| AC31, AC32, AC39, AC40, AC43, AC44, AC50 | `Presence` unit with a fake clock, and API |

- Manual check: one game with three phones plus a referee, including locking a phone.
- No end-to-end tool is added.

## Risks and decisions

- **Locked phones drop the connection.** Players have 30 s to return and the host 60 s.
- **Concurrent calls** are ordered by arrival at the server, not by when the button was pressed.
- **Disconnect detection** can lag by one heartbeat.
- **Privacy:** only nicknames, titles and scores are held, and only in memory.
- **Local network only.** The host computer runs the web app and API; phones join over the same Wi-Fi by its IP address. The web dev server listens on the network with `nx serve web --configuration=lan`, and its proxy (`xfwd`) keeps the API reached from the same origin. Plain HTTP means no `Secure` cookie, and browser share and clipboard APIs are unavailable, so the code and link are shown as selectable text.
- **Later, out of scope:** public hosting on the owner's Ubuntu server cluster behind a Cloudflare tunnel and domain. It will need HTTPS and `Secure` cookies.
