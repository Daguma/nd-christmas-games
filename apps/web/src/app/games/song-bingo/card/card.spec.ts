import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RoomSnapshot, Win } from '../song-bingo.models';
import { snapshot } from '../testing';
import { Card } from './card';

describe('Song Bingo card', () => {
  const room = '/api/song-bingo/rooms/ABC234';
  const luis = { name: 'Luis', host: false };
  const longTitle = 'Supercalifragilisticexpialidocious Christmas Extravaganza';
  const songs = Array.from({ length: 9 }, (_, id) => ({ id, title: id === 4 ? longTitle : `Song ${id + 1}` }));
  const rows = [songs.slice(0, 3), songs.slice(3, 6), songs.slice(6, 9)];
  const line = (player: string, ids = [0, 1, 2]): Win => ({ player, kind: 'LINE', songs: ids });
  const bingo = (player: string): Win => ({ player, kind: 'BINGO', songs: songs.map((song) => song.id) });
  let http: HttpTestingController;
  let fixture: ComponentFixture<Card>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const element = () => fixture.nativeElement as HTMLElement;
  const clean = (node: Element | null) => node?.textContent?.replace(/\s+/g, ' ').trim();
  const text = (testid: string) => clean(element().querySelector(`[data-testid="${testid}"]`));
  const cells = () => [...element().querySelectorAll<HTMLButtonElement>('button[aria-pressed]')];
  const cell = (id: number) => cells()[id];
  const pressed = () => cells().map((button) => button.getAttribute('aria-pressed') === 'true');
  const button = (label: string) =>
    [...element().querySelectorAll('button')].find((b) => clean(b) === label) as HTMLButtonElement;
  const alert = () => clean(element().querySelector('[role="alert"]'));
  const announced = () => clean(element().querySelector('[role="status"]'));

  async function receive(overrides: Partial<RoomSnapshot> = {}) {
    fixture.componentRef.setInput(
      'room',
      snapshot({
        you: luis,
        referee: 'Marta',
        state: 'ROUND',
        card: rows,
        marks: [],
        penalised: false,
        ownCallPending: false,
        out: false,
        ...overrides,
      }),
    );
    await fixture.whenStable();
  }

  async function open(overrides: Partial<RoomSnapshot> = {}) {
    fixture = TestBed.createComponent(Card);
    await receive(overrides);
  }

  async function press(target: HTMLButtonElement) {
    target.click();
    await fixture.whenStable();
  }

  async function refuse(url: string, reason: string) {
    http.expectOne(url).flush({ reason }, { status: 409, statusText: 'Refused' });
    await fixture.whenStable();
  }

  it('shows the nine full titles in three rows that wrap (AC12)', async () => {
    await open();

    expect(cells().map(clean)).toEqual(songs.map((song) => song.title));
    const groups = [...element().querySelectorAll('[role="group"]')];
    expect(groups.map((group) => group.getAttribute('aria-label'))).toEqual(['Row 1', 'Row 2', 'Row 3']);
    expect(groups.map((group) => group.querySelectorAll('button').length)).toEqual([3, 3, 3]);
    expect(cell(4).className).toContain('wrap-anywhere');
    expect(cell(4).className).not.toContain('truncate');
    expect(document.activeElement).toBe(element().querySelector('h2'));
  });

  it('marks a song and shows it only once the stream says so, with an icon', async () => {
    await open();
    await press(cell(0));

    const request = http.expectOne(`${room}/marks/0`);
    expect(request.request.method).toBe('PUT');
    request.flush(snapshot({ marks: [0] }));
    await fixture.whenStable();
    expect(pressed()[0]).toBe(false);

    await receive({ marks: [0] });
    expect(pressed()).toEqual([true, false, false, false, false, false, false, false, false]);
    expect(cell(0).querySelector('[aria-hidden="true"]')?.textContent).toContain('✓');
    expect(cell(1).textContent).not.toContain('✓');
  });

  it('unmarks a marked song (AC45)', async () => {
    await open({ marks: [0] });
    await press(cell(0));

    const request = http.expectOne(`${room}/marks/0`);
    expect(request.request.method).toBe('DELETE');
    request.flush(snapshot());
    await receive({ marks: [] });
    expect(pressed()[0]).toBe(false);
  });

  it('does not send the same song twice while the request is on its way', async () => {
    await open();
    await press(cell(0));
    await press(cell(0));
    await press(cell(1));

    http.expectOne(`${room}/marks/0`).flush(snapshot());
    http.expectOne(`${room}/marks/1`).flush(snapshot());
  });

  it('keeps the mark while its call is being checked and says why (AC46)', async () => {
    await open({
      state: 'CHECKING',
      marks: [0, 1, 2],
      ownCallPending: true,
      call: { id: 1, player: 'Luis', kind: 'LINE' },
    });
    expect(text('call')).toBe('Checking your line call.');
    expect(text('pending')).toBe('Your call is waiting to be checked. You cannot unmark until then.');

    await press(cell(0));
    await refuse(`${room}/marks/0`, 'own-call-pending');

    expect(alert()).toBe('Your marks stay while your call is being checked.');
    expect(pressed()[0]).toBe(true);
  });

  it.each([
    ['Line', 'LINE'],
    ['Bingo', 'BINGO'],
  ])('calls %s', async (label, kind) => {
    await open();
    await press(button(label));
    await press(button(label));

    const request = http.expectOne(`${room}/calls`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ kind });
    request.flush(snapshot());
  });

  it.each([
    ['line-incomplete', 'Mark a whole row first.'],
    ['call-penalised', 'Wait for the next song before calling again.'],
    ['prize-taken', 'That prize has already been won.'],
  ])('explains a refused call: %s', async (reason, message) => {
    await open();
    await press(button('Line'));
    await refuse(`${room}/calls`, reason);

    expect(alert()).toBe(message);
  });

  it('drops a refusal once the round moves on', async () => {
    await open();
    await press(button('Line'));
    await refuse(`${room}/calls`, 'line-incomplete');

    await receive({ marks: [0] });

    expect(element().querySelector('[role="alert"]')).toBeNull();
  });

  it("leaves automatic calls to the game and shows them (AC24, AC25, AC47, AC48)", async () => {
    await open({ marks: songs.map((song) => song.id) });
    expect(element().querySelector('[data-testid="call"]')).toBeNull();
    // http.verify() proves the card calls nothing by itself.

    await receive({
      state: 'CHECKING',
      marks: songs.map((song) => song.id),
      ownCallPending: true,
      call: { id: 1, player: 'Luis', kind: 'BINGO' },
    });
    expect(text('call')).toBe('Checking your bingo call.');
  });

  it('shows whose call is being checked, in the order the server takes them (AC20)', async () => {
    await open({ state: 'CHECKING', call: { id: 1, player: 'Eva', kind: 'LINE' } });
    expect(text('call')).toBe("Checking Eva's line call.");

    await receive({ state: 'CHECKING', call: { id: 2, player: 'Ana', kind: 'LINE' } });
    expect(text('call')).toBe("Checking Ana's line call.");
  });

  it('tells an accepted line and tells winning songs apart without color (AC18)', async () => {
    await open({
      drawn: songs.slice(0, 3),
      marks: [0, 1, 2],
      wins: [line('Luis')],
      lastCall: { id: 1, player: 'Luis', kind: 'LINE', accepted: true, songs: [0, 1, 2] },
    });

    expect(text('last-call')).toBe('✓ Your line call was accepted.');
    expect(text('line-prize')).toBe('Line: won by you with Song 1, Song 2, Song 3.');
    expect(text('bingo-prize')).toBe('Bingo: not won yet.');
    expect(cells().map((b) => b.textContent?.includes('Winner'))).toEqual(
      songs.map((song) => song.id < 3),
    );
  });

  it("names the winner of another player's line without flagging this card", async () => {
    await open({ drawn: songs.slice(0, 3), wins: [line('Eva')] });

    expect(text('line-prize')).toBe('Line: won by Eva with Song 1, Song 2, Song 3.');
    expect(element().textContent).not.toContain('Winner');
  });

  it('says a false call was rejected, penalised and the round goes on (AC19, AC21)', async () => {
    await open({
      penalised: true,
      lastCall: { id: 1, player: 'Luis', kind: 'LINE', accepted: false, songs: [0, 1, 2] },
    });

    expect(text('last-call')).toBe('✗ Your line call was rejected.');
    expect(text('penalised')).toBe('Your call was wrong. You can call again after the next song.');
    expect(element().querySelector('[data-testid="round-over"]')).toBeNull();

    await receive({ penalised: false });
    expect(element().querySelector('[data-testid="penalised"]')).toBeNull();
  });

  it('counts only the prizes of this round (AC22)', async () => {
    const earlier = [line('Eva'), bingo('Eva')];
    await open({ wins: earlier });
    expect(text('line-prize')).toBe('Line: not won yet.');
    expect(text('bingo-prize')).toBe('Bingo: not won yet.');
    expect(element().textContent).not.toContain('Winner');

    await receive({ wins: [...earlier, line('Ana')] });
    expect(text('line-prize')).toContain('won by Ana');
    expect(text('bingo-prize')).toBe('Bingo: not won yet.');
  });

  it('ends the round with its bingo (AC23)', async () => {
    const earlier = [line('Eva'), bingo('Eva')];
    await open({ state: 'ROUND_OVER', drawn: songs, wins: [...earlier, bingo('Luis')] });

    expect(text('round-over')).toBe('The round is over.');
    expect(text('line-prize')).toBe('Line: not won.');
    expect(text('bingo-prize')).toContain('won by you');
  });

  it('says when this player is out of the round', async () => {
    await open({ out: true });

    expect(text('out')).toBe('You were away too long. You play again in the next round.');
  });

  it('lists the drawn songs as text', async () => {
    await open();
    expect(element().textContent).toContain('No songs drawn yet.');

    await receive({ drawn: [{ id: 30, title: 'Jingle Bells' }, songs[0]] });
    const items = [...element().querySelectorAll('ol[aria-label="Songs drawn"] li')];
    expect(items.map(clean)).toEqual(['Jingle Bells', 'Song 1']);
  });

  it('announces new draws, calls and results in one polite live region', async () => {
    await open({ drawn: [songs[0]] });
    expect(element().querySelectorAll('[role="status"], [aria-live]').length).toBe(1);
    expect(announced()).toBe('');

    await receive({ drawn: [songs[0], songs[1]] });
    expect(announced()).toBe('New song: Song 2.');

    await receive({ drawn: [songs[0], songs[1]], marks: [1] });
    expect(announced()).toBe('New song: Song 2.');

    const checking = { drawn: [songs[0], songs[1]], call: { id: 1, player: 'Eva', kind: 'LINE' as const } };
    await receive({ state: 'CHECKING', ...checking });
    expect(announced()).toBe("Checking Eva's line call.");

    await receive({
      drawn: checking.drawn,
      lastCall: { id: 1, player: 'Eva', kind: 'LINE', accepted: false, songs: [0, 1, 2] },
    });
    expect(announced()).toBe("Eva's line call was rejected.");

    await receive({
      state: 'ROUND_OVER',
      drawn: checking.drawn,
      lastCall: { id: 2, player: 'Eva', kind: 'BINGO', accepted: true, songs: [] },
    });
    expect(announced()).toBe("Eva's bingo call was accepted. The round is over.");
  });

  it('blocks marking and calling, and says why, after too long away (AC31)', async () => {
    await open({ marks: [0] });
    await receive({ marks: [0], out: true });

    expect(text('out')).toBe('You were away too long. You play again in the next round.');
    expect(announced()).toBe('You were away too long. You play again in the next round.');
    for (const control of [cell(0), cell(1), button('Line'), button('Bingo')]) {
      expect(control.getAttribute('aria-disabled')).toBe('true');
      expect(control.getAttribute('aria-describedby')).toBe('out-message');
      await press(control);
    }
    // http.verify() proves nothing was sent.
  });

  it('lets a player back in with the new card of the next round (AC32)', async () => {
    await open({ out: true });
    const fresh = rows.map((row) => row.map((song) => ({ id: song.id + 9, title: `New ${song.title}` })));
    await receive({ card: fresh, out: false });

    expect(text('out')).toBeUndefined();
    expect(cell(0).getAttribute('aria-disabled')).toBe('false');
    await press(cell(0));
    http.expectOne(`${room}/marks/9`);
  });

  it('animates only when motion is welcome', async () => {
    await open();

    const animated = cell(0).className.split(' ').filter((name) => /transition|animate|scale/.test(name));
    expect(animated.every((name) => name.startsWith('motion-safe:'))).toBe(true);
  });
});
