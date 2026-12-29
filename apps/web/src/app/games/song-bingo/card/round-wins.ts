import { RoomState, Win } from '../song-bingo.models';

/**
 * The prizes of the current round. `wins` holds those of the whole game, oldest first, and every
 * round before the current one ended with its bingo.
 */
export function roundWins(wins: Win[], state: RoomState): Win[] {
  const bingos = wins.flatMap((win, index) => (win.kind === 'BINGO' ? [index] : []));
  // A finished round has its own bingo at the end; the one before closed the previous round.
  const previous = bingos[bingos.length - (state === 'ROUND_OVER' ? 2 : 1)] ?? -1;
  return wins.slice(previous + 1);
}
