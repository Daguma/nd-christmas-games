import { HttpErrorResponse } from '@angular/common/http';

/** What to tell the person for each `reason` code of the API's problem responses. */
const MESSAGES = new Map<string, string>(
  Object.entries({
    'room-not-found': 'There is no room with that code. Check it and try again.',
    'not-in-room': 'You are no longer in this room. Join it again with its code.',
    'name-required': 'Choose a name.',
    'name-too-long': 'That name is too long. Use up to 20 characters.',
    'name-taken': 'Someone in this room already uses that name. Choose another.',
    'too-many-attempts': 'Too many wrong codes. Wait a minute and try again.',
    'not-host': 'Only the host can do that.',
    'songs-required': 'Write the song list first.',
    'title-too-long': 'A song title is too long. Use up to 100 characters.',
    'too-many-songs': 'The list is too long. Use up to 500 songs.',
    'participant-not-found': 'Nobody in the room has that name.',
    'host-cannot-referee': 'The host cannot be the referee. Choose someone else.',
    'game-started': 'The game has already started, so nobody else can join.',
    'game-running': 'Wait until the game has finished.',
    'round-not-over': 'This round has not finished yet.',
    'no-game': 'There is no game to finish.',
    'songs-missing': 'Create a song list first.',
    'not-enough-songs': 'The list needs at least 20 different songs.',
    'referee-required': 'Choose a referee first.',
    'not-enough-players': 'At least 3 players are needed, besides the referee.',
    'not-referee': 'Only the referee can do that.',
    'no-round': 'There is no round in progress.',
    'song-required': 'Choose a song.',
    'song-not-found': 'That song is not on the list.',
    'already-drawn': 'That song has already been drawn.',
    'nothing-drawn': 'No song has been drawn yet.',
    'not-player': 'Only players with a card can do that.',
    'song-not-on-card': 'That song is not on your card.',
    'own-call-pending': 'Your marks stay while your call is being checked.',
    'checking-call': 'Wait until the call has been checked.',
    'call-kind-required': 'Call line or bingo.',
    'line-incomplete': 'Mark a whole row first.',
    'bingo-incomplete': 'Mark the whole card first.',
    'call-penalised': 'Wait for the next song before calling again.',
    'prize-taken': 'That prize has already been won.',
    'already-called': 'You have already called that.',
    'no-call': 'No call is waiting.',
    'call-id-required': 'Choose the call to confirm.',
    'stale-call': 'That call has already been checked.',
    'room-full': 'This room is full.',
    'too-many-rooms': 'There are too many open rooms. Try again in a minute.',
    'out-of-round': 'You were away too long. You play again in the next round.',
    'referee-away': 'Wait until the referee is back.',
    'player-cannot-referee': 'Someone who is playing cannot become the referee.',
  }),
);

export function reasonOf(error: unknown): string | null {
  return error instanceof HttpErrorResponse ? (error.error?.reason ?? null) : null;
}

export function errorMessage(error: unknown): string {
  return (
    MESSAGES.get(reasonOf(error) ?? '') ?? 'Could not reach the game. Check your connection and try again.'
  );
}
