import { HttpErrorResponse } from '@angular/common/http';
import { errorMessage } from './messages';

describe('errorMessage', () => {
  const reasons = `room-not-found not-in-room name-required name-too-long name-taken too-many-attempts not-host
    songs-required title-too-long too-many-songs participant-not-found host-cannot-referee game-started game-running
    round-not-over no-game songs-missing not-enough-songs referee-required not-enough-players not-referee no-round
    song-required song-not-found already-drawn nothing-drawn not-player song-not-on-card own-call-pending
    checking-call call-kind-required line-incomplete bingo-incomplete call-penalised prize-taken already-called
    no-call call-id-required stale-call room-full too-many-rooms out-of-round referee-away
    player-cannot-referee`.split(/\s+/);

  const refusal = (reason: string) => errorMessage(new HttpErrorResponse({ status: 409, error: { reason } }));

  it('has its own message for every reason the API gives', () => {
    const unknown = refusal('something-new');
    const messages = reasons.map(refusal);

    expect(messages).not.toContain(unknown);
    expect(new Set(messages).size).toBe(reasons.length);
    expect(refusal('toString')).toBe(unknown);
  });
});
