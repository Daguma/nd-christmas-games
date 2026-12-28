---
spec_id: MG-001
sidebar_label: "Tasks"
sidebar_position: 3
title: "Christmas Song Bingo – tasks"
status: approved
created: 2026-12-28
---

# MG-001: Christmas Song Bingo – tasks

Do them in order. Each task starts with a failing test for its acceptance criteria and ends in one commit (`feat(MG-001): ...`).

## Back-end (apps/api)

- [x] T1 (AC1, AC2, AC3, AC4, AC5, AC6): Create a room with its code and join it with a unique name.
- [x] T2 (AC6): Stream per-participant snapshots over SSE.
- [x] T3 (AC11, AC33, AC41): Save and reuse the song list and appoint the referee, as host only. Saving also drops blank and repeated titles; refusing to start with fewer than 20 songs (AC9) is part of T4.
- [x] T4 (AC7, AC8, AC9, AC10, AC11, AC12, AC13, AC34, AC35): Generate cards and start a game under its conditions.
  - From the T3 checks: only the host can start (AC11), decide whether the list and referee can change during a game, and treat titles or names that differ only in invisible or repeated spaces as equal.
- [x] T5 (AC14, AC15, AC16, AC17, AC49): Record and undo drawn songs.
  - From the T3 checks: the referee needs to see the song list, which only the host receives today.
- [x] T6 (AC18, AC19, AC20, AC21, AC22, AC23, AC30, AC37, AC45, AC46): Mark, unmark, call, and resolve calls with penalties.
- [x] T7 (AC24, AC25, AC36, AC47, AC48): Call automatically after 5 seconds.
- [x] T8 (AC26, AC27, AC28, AC29, AC38, AC42): Keep the scoreboard, start new rounds and finish a game.
- [x] T9 (AC31, AC32, AC39, AC40, AC43, AC44, AC50): Handle disconnections of players, host and referee.
  - From the T2 review: cap streams per participant, send off the request and scheduler threads so one stalled phone cannot block a room, and test stream cleanup and shutdown.
  - From the T1 review: remove idle rooms, cap room creation and participants, and let a retried join recover its own seat.

## Front-end (apps/web)

- [x] T10 (AC1, AC2, AC3, AC4, AC5, AC6, AC7): Add the route, the snapshot store and the create/join screen.
- [x] T11 (AC8, AC9, AC10, AC11, AC33, AC35, AC41): Build the lobby with the song list editor and referee choice.
- [x] T12 (AC12, AC18, AC19, AC20, AC21, AC22, AC23, AC24, AC25, AC45, AC46, AC47, AC48): Build the card with marking, calls and results.
- [x] T13 (AC14, AC15, AC16, AC17, AC30, AC36, AC37, AC49): Build the referee console.
- [x] T14 (AC26, AC27, AC28, AC29, AC38, AC42): Build the scoreboard.
- [x] T15 (AC31, AC32, AC39, AC40, AC43, AC44, AC50): Show connection loss, return and room closure.
  - From T9: a `closed` event ends the stream. Snapshots carry `refereeAway` during a game and `out` for players with a card. While the referee is away, a newcomer joins with the code as a candidate, with no card. A join retried with the same name recovers the seat only if the browser still has its cookie, whose path holds the code in capitals.

## Release

- [x] T16: Register MG-001 in the catalog with no player maximum, link it from the home page and serve the app on the local network.
  - From the T1 review: behind the dev proxy all phones share one address, so 30 wrong codes block everyone for a minute. Fix this when serving on the network, and test that correct joins are not counted.
- [ ] T17: Document the game and how to play it on the home network (apps/docs), and run the manual phone, tablet and desktop check, including accessibility.
  - Pending: the guide is written (`apps/docs/docs/song-bingo.md`); the manual check, listed there as a checklist, has not been run on real devices.
