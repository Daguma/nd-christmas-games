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
| `Presence` | SSE connections, heartbeat every 5 s, 30 s player and 60 s host grace periods |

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

- Room codes: 6 characters without look-alikes (no `0/O`, `1/I`). After 30 wrong codes in a minute an address is throttled; correct joins are never counted.
- Input limits: names up to 20 characters, titles up to 100, lists up to 500 songs. These only protect the server; the game sets no list maximum in practice.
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

- State: one `SongBingoStore` holds the latest snapshot as signals. It owns the `EventSource` and shows a "reconnecting" message while it is down.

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
- **Local network only.** The host computer runs the web app and API; phones join over the same Wi-Fi by its IP address. The web dev server must listen on the network. Plain HTTP means no `Secure` cookie, and browser share and clipboard APIs are unavailable, so the code and link are shown as selectable text.
- **Later, out of scope:** public hosting on the owner's Ubuntu server cluster behind a Cloudflare tunnel and domain. It will need HTTPS and `Secure` cookies.
