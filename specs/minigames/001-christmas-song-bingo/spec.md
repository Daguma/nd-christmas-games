---
spec_id: MG-001
sidebar_label: "Spec"
sidebar_position: 1
title: "Christmas Song Bingo"
status: in-progress
created: 2026-12-28
---

# MG-001: Christmas Song Bingo

> Original idea: Este minijuego nuevo consiste en un bingo pero en vez de con numeros va con titulos de canciones, primero te crearas una sala como administrador e invitaras mediante codigo al resto. Al entrar cada miembro le dira que se ponga un nombre y cuando el administrador lo inicie a cada jugador se le dara un carton con 9 canciones. El administrador antes de iniciar el juego, debera elegir una lista de canciones con las que se iran formando los cartones. Estos se generaran atomaticamente como los cartones del bingo. En las reglas del Juego cada ronda habra premio para el primer miembre que haga linea y otro para el primero que haga bingo. Al finalizar cada ronda habra una tabla de clasificacion para saber quien ha hecho mas bingos y lineas. Estaria chulo que pudiera estar integrado con spotify para ir reproduciendo las canciones o en su defecto una playlist ya hecha por el usuario anteriormente y elegir canciones automaticas como en el sorteo de los numeros en la version del bingo normal.

## Summary

Christmas Song Bingo is bingo played with song titles instead of numbers. One person, the host, creates a room, sets up a song list and invites the family with a code. Each player, the host included, chooses a name and receives a card with 9 songs. A referee calls the songs one at a time, and players race to be first to complete a line and first to complete the whole card (bingo). It suits a Christmas gathering because people of all ages can follow bingo, and the music gives them something to sing and laugh about together. A scoreboard after each round keeps a friendly rivalry going.

## Players and setup

- Players: minimum 3, including the host; no maximum
- Referee: one person, other than the host, who calls the songs and moves the draw on; holds no card and does not count towards the 3 players
- Ages: 6 and up
- Devices: one device per player, all on the same local network
- Duration: depends on the list size and the referee's pace; a round lasts until its bingo
- Materials: a song list and something outside the game to play or sing the songs. No camera or microphone.

## How to play

1. The host creates a room and receives a room code.
2. The host shares the code with the family.
3. Each player enters the code, chooses a name and waits.
4. The host writes the song list, or reuses one written earlier in the same room.
5. A referee, who is not the host, joins the game. With at least 3 players, the host starts the game, and each player receives an automatically generated card with 9 songs from the list. Nobody else can join from then on.
6. The referee calls out, plays or sings a song outside the game.
7. The referee records its title in the game, and every player sees it.
8. Players mark the drawn songs on their cards, and can unmark them.
9. A player calls "line" or "bingo"; the game also calls it for a player who has not noticed.
10. Calls are checked in the order they were made. The first valid one wins the prize.
11. The first valid bingo ends the round.
12. The scoreboard is shown, and the host can start another round or finish the game.
13. When the game finishes, everyone returns to the lobby, new people can join with the code and the host can start a new game.

## Rules and scoring

- A card has 9 different songs from the list, laid out as a 3x3 grid. No two cards in a round hold the same set of songs.
- A song list needs at least 20 different songs.
- A line is one horizontal row of 3 songs. Columns and diagonals do not count.
- A call is valid only if every song marked in the line or card has been drawn.
- When a player has marked a whole row or the whole card and has not called it after 5 seconds, the game calls line or bingo for them. Unmarking within those 5 seconds cancels it. The same wrong marks are never called twice by the game.
- A player can unmark a song, except while their call is being checked.
- The referee can undo the last recorded song. Prizes already confirmed stay.
- The game gives the verdict of each call and the referee confirms it.
- Calls are checked one by one in the order they were made. A false call is rejected and penalised, and the next one is checked. If none is valid, the round continues.
- Each round has two prizes: the first valid line (1 point) and the first valid bingo (3 points).
- A player who makes a false call cannot call again until the next song is drawn. This also applies to a call the game made for them.
- The draw is paused while a call is being checked.
- Nobody new can join until the current game has finished, except a replacement referee.
- If the host disconnects and does not return within 60 seconds, the room is dissolved and the game ends for everyone.
- If the referee disconnects, the draw stops until the referee returns or the host appoints another. The replacement is someone who is not playing and joins with the code, only as referee.
- A new game starts with an empty scoreboard.
- A song list can be reused while the room stays open.
- A song is drawn at most once per round. A drawn song can still be marked later.
- The scoreboard adds up the lines and bingos of each player over all rounds. It is ordered by score, highest first; players with the same score are ordered alphabetically.
- Names cannot be repeated in a room.
- A player who is disconnected for more than 30 seconds during a round cannot take part again until the next round, and then returns under the same conditions.

## User stories

- **US1**: As a host, I want to create a room with a code so that only the family I invite can join my game.
- **US2**: As a player, I want to join with a code and choose a name so that I can play without creating an account.
- **US3**: As a host, I want to write the song list before starting so that the game uses the songs I want for my family.
- **US4**: As a player, I want to receive my own 9-song card automatically so that I can play without preparing anything.
- **US5**: As a referee, I want to record each song I call so that the game knows what has been drawn.
- **US6**: As a player, I want the first line and the first bingo of each round to be checked and rewarded so that winning is fair.
- **US7**: As a player, I want the game to call line or bingo for me so that I do not lose by being distracted.
- **US8**: As a family member, I want a scoreboard after each round so that we know who is winning.
- **US9**: As a referee, I want to review line and bingo calls so that only correct ones win.
- **US10**: As a player who lost the connection, I want to come back in the next round so that I am not left out.

## Acceptance criteria

<!-- Given/When/Then. Each one must be verifiable by a test. -->

- **AC1** (US1): Given a person on the start screen, when they create a room, then they become its host and see a code that identifies only that room.
- **AC2** (US1, US2): Given a room whose game has not started, when a person enters its code, then they are asked to choose a name.
- **AC3** (US2): Given a code that matches no room, when a person enters it, then they do not join and see why.
- **AC4** (US2): Given a person choosing a name, when they confirm a blank name, then they do not join and are asked for a name.
- **AC5** (US2): Given a name already used in the room, ignoring letter case and surrounding spaces, when a person confirms it, then they do not join and are asked for another.
- **AC6** (US2): Given a valid code and a new name, when the person confirms, then everyone in the room sees that name and no account or personal data has been requested.
- **AC7** (US1, US2): Given a started game, when a new person enters the room code, then they do not join and see that the game has started.
- **AC8** (US3): Given a room with no song list, when the host tries to start, then the game does not start and the host is told to create one.
- **AC9** (US3): Given a list with fewer than 20 different songs, when the host tries to start, then the game does not start and the host is told the list needs more songs.
- **AC10** (US3): Given fewer than 3 players, when the host tries to start, then the game does not start and the host is told more players are needed.
- **AC11** (US1, US3): Given a player who is not the host, when they are waiting, then they cannot edit the list or start the game.
- **AC12** (US4): Given a room with enough players and a valid list, when the host starts, then every player, host included, sees a 3x3 card with 9 different songs from the list.
- **AC13** (US4): Given a started round, when all cards are compared, then no two hold the same set of songs.
- **AC14** (US5): Given a round in progress, when the referee records a song from the list, then it counts as drawn and every player sees its title.
- **AC15** (US5): Given a song already drawn in the round, when the referee tries to record it again, then it is not drawn twice.
- **AC16** (US5): Given a person who is not the referee, when a round is in progress, then they cannot record a song.
- **AC17** (US5): Given songs already drawn, when a player checks the draw, then they see all their titles.
- **AC18** (US6): Given a player's marked row or card contains only drawn songs, when their call is checked and no earlier valid call exists, then they win that prize and everyone is told.
- **AC19** (US6): Given a call that includes a song not yet drawn, when it is checked, then no prize is awarded for it, the next call is checked and the player cannot call again until another song is drawn.
- **AC20** (US6): Given several calls for the same prize, when they are checked, then they are taken in the order they were made and the first valid one wins.
- **AC21** (US6): Given no pending call is valid, when the check ends, then the round continues.
- **AC22** (US6): Given the line prize has been won, when another line is completed in the same round, then no further line prize is awarded.
- **AC23** (US6): Given a valid bingo, when it is confirmed, then the round ends.
- **AC24** (US7): Given a player has marked all 3 songs of a row and the line prize is available, when 5 seconds pass without them calling it, then the game calls line for them.
- **AC25** (US7): Given a player has marked all 9 songs, when 5 seconds pass without them calling bingo, then the game calls bingo for them.
- **AC26** (US8): Given a round has ended, when the scoreboard is shown, then it lists every player with their lines, bingos and score, highest score first.
- **AC27** (US8): Given players with the same score, when the scoreboard is shown, then they appear in alphabetical order.
- **AC28** (US8): Given wins from earlier rounds, when a later round ends, then the scoreboard shows the totals of all rounds, counting 1 point per line and 3 per bingo.
- **AC29** (US4, US6): Given a finished round, when the host starts a new one, then every connected player gets a new card, no song counts as drawn and both prizes are available.
- **AC30** (US9): Given a pending call, when the referee reviews it, then they see which of its marked songs have been drawn and the game's verdict, and confirming it applies that verdict.
- **AC31** (US10): Given a player disconnected for more than 30 seconds during a round, when they reconnect before it ends, then they cannot mark or call in that round.
- **AC32** (US10): Given that player, when the next round starts, then they receive a new card and keep their name and score.
- **AC33** (US1, US9): Given a room, when the host tries to be the referee, then they cannot.
- **AC34** (US4, US9): Given a referee in the room, when the game starts, then the referee gets no card, cannot call line or bingo and does not count towards the 3 players.
- **AC35** (US3): Given no referee in the room, when the host tries to start, then the game does not start and the host is told a referee is needed.
- **AC36** (US6): Given a call the game made for a player includes a song not yet drawn, when it is checked, then the player is penalised as for their own false call.
- **AC37** (US6): Given a call is being checked, when the referee tries to draw the next song, then it is not drawn until the check ends.
- **AC38** (US1): Given a game in progress, when the host finishes it, then everyone connected returns to the lobby, new people can join with the code and the host can start a new game.
- **AC39** (US1): Given a room, when the host disconnects and does not return within 60 seconds, then the room is dissolved, everyone is told and its code no longer works.
- **AC40** (US1): Given a host who lost the connection, when they return within 60 seconds, then they are still the host and the game continues as it was.
- **AC41** (US3): Given a list written earlier in the open room, when the host sets up a new game, then they can reuse it without writing it again.
- **AC42** (US8): Given a finished game, when a new one starts in the same room, then every player's lines, bingos and score are zero.
- **AC43** (US9): Given the referee has disconnected, when the game is in progress, then no song is drawn until the referee returns or the host appoints another.
- **AC44** (US9): Given the referee has disconnected during a game, when a person who is not playing joins with the code and the host appoints them, then they become the referee, hold no card and the draw can continue with the songs already drawn.

- **AC45** (US4): Given a marked song, when the player unmarks it, then it is no longer marked.
- **AC46** (US6): Given a player's call is being checked, when they try to unmark a song, then the mark stays.
- **AC47** (US7): Given the game is about to call for a player, when they unmark a song of that row or card within 5 seconds, then no call is made.
- **AC48** (US7): Given the game's call for some marks was rejected, when those marks stay unchanged, then the game does not call them again.
- **AC49** (US9): Given a round with drawn songs and no call being checked, when the referee undoes the last one, then it no longer counts as drawn.
- **AC50** (US10): Given a player disconnected for 30 seconds or less, when they reconnect, then they continue the round with the same card and marks.

## Accessibility and devices

- Fully playable with touch, mouse and keyboard.
- Works from 320px wide phones to desktop screens.
- Meets WCAG 2.2 AA: contrast, visible focus, labelled controls, no information conveyed by color or sound alone.
- Respects `prefers-reduced-motion`.
- Every drawn song is shown as text, so the game can be played without hearing it.
- Marked and winning songs are distinguishable without relying on color, and new draws, calls and results are announced to screen reader users.
- All 9 titles on a card stay readable on a 320px wide screen, including long titles.
- Player names are used only for the game in that room and need not be real names.

## Constitution exceptions

Both come from decisions of the requester and were approved together with this spec.

- **No shared-device play** (principle 2): each player needs a private card and their own calls, so "pass and play" is not supported.

- **No round time limit** (principle 1): a round lasts until its bingo, so long lists can take more than 10 minutes.

## Out of scope

- Playing on a single shared device.
- Playing over the internet; public hosting is a separate, later project.
- Ready-made song lists and keeping lists after the room is closed.
- Player accounts, ads and collection of personal data.
- Camera or microphone use, including recognising songs by sound.
- Real or monetary prizes; prizes are only counted on the scoreboard.
- Spotify or any other music service integration, and playing music inside the game. The Spotify Developer Policy (https://developer.spotify.com/policy) does not allow creating games.
- An automatic narrator that draws songs on a timer (requested for a later version with music: title revealed after 10 seconds, then 5 seconds to react).
- A restriction to Christmas songs: each host decides what the list contains.

## Open questions

None.
