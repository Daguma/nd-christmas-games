import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PendingCall, RoomSnapshot } from '../song-bingo.models';
import { snapshot } from '../testing';
import { RefereeConsole } from './referee-console';

describe('Song Bingo referee console', () => {
  const room = '/api/song-bingo/rooms/ABC234';
  const songs = ['Jingle Bells', 'Noche de paz', 'Campana sobre campana', 'Los peces en el río', 'Rudolph’s Night'].map(
    (title, id) => ({ id, title }),
  );
  const call = (overrides: Partial<PendingCall> = {}): PendingCall => ({
    id: 7,
    player: 'Eva',
    kind: 'LINE',
    songs: [
      { ...songs[0], drawn: true },
      { ...songs[1], drawn: true },
      { ...songs[2], drawn: false },
    ],
    valid: false,
    ...overrides,
  });
  let http: HttpTestingController;
  let fixture: ComponentFixture<RefereeConsole>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const element = () => fixture.nativeElement as HTMLElement;
  const clean = (node: Element | null) => node?.textContent?.replace(/\s+/g, ' ').trim();
  const text = (testid: string) => clean(element().querySelector(`[data-testid="${testid}"]`));
  const items = (label: string) => [...element().querySelectorAll(`[aria-label="${label}"] li`)].map(clean);
  const pending = () => items('Songs to call');
  const songButton = (title: string) =>
    [...element().querySelectorAll<HTMLButtonElement>('[aria-label="Songs to call"] button')].find(
      (b) => clean(b) === title,
    ) as HTMLButtonElement;
  const button = (label: string) =>
    [...element().querySelectorAll('button')].find((b) => clean(b) === label) as HTMLButtonElement;
  const alert = () => clean(element().querySelector('[role="alert"]'));
  const announced = () => clean(element().querySelector('[data-testid="news"]'));

  async function receive(overrides: Partial<RoomSnapshot> = {}) {
    fixture.componentRef.setInput(
      'room',
      snapshot({
        you: { name: 'Marta', host: false },
        referee: 'Marta',
        state: 'ROUND',
        songList: songs,
        refereeAway: false,
        ...overrides,
      }),
    );
    await fixture.whenStable();
  }

  async function open(overrides: Partial<RoomSnapshot> = {}) {
    fixture = TestBed.createComponent(RefereeConsole);
    await receive(overrides);
  }

  async function press(target: HTMLButtonElement) {
    target.focus();
    target.click();
    await fixture.whenStable();
  }

  async function search(value: string) {
    const box = element().querySelector<HTMLInputElement>('input[type="search"]') as HTMLInputElement;
    box.value = value;
    box.dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function refuse(url: string, reason: string) {
    http.expectOne(url).flush({ reason }, { status: 409, statusText: 'Refused' });
    await fixture.whenStable();
  }

  it('lists the songs still to call, and the drawn ones in order (AC15, AC17)', async () => {
    await open();
    expect(element().textContent).toContain('No songs drawn yet.');
    expect(pending()).toEqual(songs.map((song) => song.title));

    await receive({ drawn: [songs[3], songs[0]] });

    expect(pending()).toEqual(['Noche de paz', 'Campana sobre campana', 'Rudolph’s Night']);
    expect(items('Songs drawn')).toEqual(['Los peces en el río', 'Jingle Bells']);
  });

  it('finds a song ignoring accents, case and apostrophe shape', async () => {
    await open();
    expect(element().querySelector('label[for="song-search"]')).not.toBeNull();

    await search('  RIO ');
    expect(pending()).toEqual(['Los peces en el río']);
    expect(text('matches')).toBe('1 song matches.');

    await search("rudolph's");
    expect(pending()).toEqual(['Rudolph’s Night']);

    await search('zambomba');
    expect(pending()).toEqual([]);
    expect(text('matches')).toBe('No song matches.');
  });

  it('records a song with one tap and waits for the stream to show it (AC14)', async () => {
    await open();
    await search('noche');
    await press(songButton('Noche de paz'));
    await press(songButton('Noche de paz'));

    const request = http.expectOne(`${room}/draws`);
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({ songId: 1 });
    request.flush(snapshot({ drawn: [songs[1]] }));
    await fixture.whenStable();
    expect(element().textContent).toContain('No songs drawn yet.');
    expect(element().querySelector<HTMLInputElement>('#song-search')?.value).toBe('');

    await receive({ drawn: [songs[1]] });
    expect(pending()).not.toContain('Noche de paz');
    expect(items('Songs drawn')).toEqual(['Noche de paz']);
    // The tapped button is gone: focus must not fall to the top of the page.
    expect(document.activeElement?.textContent).toContain('Songs to call');
  });

  it('undoes the last drawn song (AC49)', async () => {
    await open();
    expect(button('Undo last song')).toBeUndefined();

    await receive({ drawn: [songs[0], songs[1]] });
    expect(text('last-song')).toBe('Last song: Noche de paz');
    await press(button('Undo last song'));
    await press(button('Undo last song'));

    const request = http.expectOne(`${room}/draws/last`);
    expect(request.request.method).toBe('DELETE');
    request.flush(snapshot());
    await receive({ drawn: [songs[0]] });
    expect(pending()).toContain('Noche de paz');
    expect(items('Songs drawn')).toEqual(['Jingle Bells']);
    expect(announced()).toBe('Noche de paz is no longer drawn.');
  });

  it('shows the pending call with each song flagged by icon and text, and the verdict (AC30, AC36)', async () => {
    await open();
    await receive({ state: 'CHECKING', call: call() });

    expect(text('caller')).toBe('Eva called line.');
    expect(items('Claimed songs')).toEqual([
      '✓ Jingle Bells: drawn',
      '✓ Noche de paz: drawn',
      '✗ Campana sobre campana: not drawn',
    ]);
    expect(text('verdict')).toBe('✗ The game says this call is not valid. Confirming rejects it.');
    expect(document.activeElement?.textContent).toContain('Call to check');

    await receive({ state: 'CHECKING', call: call({ id: 8, kind: 'BINGO', valid: true }) });
    expect(text('caller')).toBe('Eva called bingo.');
    expect(text('verdict')).toBe('✓ The game says this call is valid. Confirming accepts it.');
  });

  it('confirms the call it shows, only once (AC30)', async () => {
    await open({ state: 'CHECKING', call: call() });
    await press(button('Confirm verdict'));
    await press(button('Confirm verdict'));

    const request = http.expectOne(`${room}/calls/current/confirmation`);
    expect(request.request.body).toEqual({ callId: 7 });
    request.flush(snapshot());
    await fixture.whenStable();
    // The stream has not caught up yet: the same call must not go twice.
    await press(button('Confirm verdict'));
    expect(button('Confirm verdict').getAttribute('aria-disabled')).toBe('true');

    await receive({ state: 'CHECKING', call: call({ id: 8 }) });
    await press(button('Confirm verdict'));
    expect(http.expectOne(`${room}/calls/current/confirmation`).request.body).toEqual({ callId: 8 });
  });

  it('lets a refused confirmation be sent again', async () => {
    await open({ state: 'CHECKING', call: call() });
    await press(button('Confirm verdict'));
    await refuse(`${room}/calls/current/confirmation`, 'referee-away');

    expect(alert()).toBe('Wait until the referee is back.');
    await press(button('Confirm verdict'));
    http.expectOne(`${room}/calls/current/confirmation`).flush(snapshot());
  });

  it('draws and undoes nothing while a call is being checked, and says why (AC37)', async () => {
    await open({ state: 'CHECKING', drawn: [songs[0]], call: call() });

    expect(text('paused')).toBe('The draw is paused until the call has been checked.');
    for (const target of [songButton('Noche de paz'), button('Undo last song')]) {
      expect(target.getAttribute('aria-disabled')).toBe('true');
      expect(target.getAttribute('aria-describedby')).toBe('draw-paused');
      await press(target);
    }
    // http.verify() proves nothing was sent.
  });

  it.each([
    ['already-drawn', 'That song has already been drawn.'],
    ['checking-call', 'Wait until the call has been checked.'],
  ])('explains a refused draw until the round moves on: %s', async (reason, message) => {
    await open();
    await search('jingle');
    await press(songButton('Jingle Bells'));
    await refuse(`${room}/draws`, reason);

    expect(alert()).toBe(message);
    expect(element().querySelector<HTMLInputElement>('#song-search')?.value).toBe('jingle');
    await receive({ drawn: [songs[1]] });
    expect(element().querySelector('[role="alert"]')).toBeNull();
  });

  it('explains a refused undo', async () => {
    await open({ drawn: [songs[0]] });
    await press(button('Undo last song'));
    await refuse(`${room}/draws/last`, 'nothing-drawn');

    expect(alert()).toBe('No song has been drawn yet.');
  });

  it('shows that the round is over and offers no draw', async () => {
    await open({ state: 'ROUND_OVER', drawn: [songs[0]] });

    expect(text('round-over')).toBe('The round is over.');
    expect(element().querySelector('[aria-label="Songs to call"]')).toBeNull();
    expect(button('Undo last song')).toBeUndefined();
    expect(items('Songs drawn')).toEqual(['Jingle Bells']);
  });

  it('announces draws, calls, results and rounds politely', async () => {
    await open({ drawn: [songs[0]] });
    expect(element().querySelector('[data-testid="news"]')?.getAttribute('role')).toBe('status');
    expect(element().querySelector('[aria-live="assertive"]')).toBeNull();
    expect(announced()).toBe('');

    const drawn = [songs[0], songs[1]];
    await receive({ drawn });
    expect(announced()).toBe('New song: Noche de paz.');

    await receive({ state: 'CHECKING', drawn, call: call() });
    expect(announced()).toBe("Checking Eva's line call.");

    const lastCall = { id: 7, player: 'Eva', kind: 'LINE' as const, accepted: false, songs: [0, 1, 2] };
    await receive({ drawn, lastCall });
    expect(announced()).toBe("Eva's line call was rejected.");

    await receive({ state: 'ROUND_OVER', drawn, lastCall: { ...lastCall, id: 8, kind: 'BINGO', accepted: true } });
    expect(announced()).toBe("Eva's bingo call was accepted. The round is over.");

    await receive();
    expect(announced()).toBe('A new round has started.');
  });

  it('handles a list of 500 songs', async () => {
    await open({ songList: Array.from({ length: 500 }, (_, id) => ({ id, title: `Song ${id + 1}` })) });
    expect(pending().length).toBe(500);

    await search('song 500');
    expect(pending()).toEqual(['Song 500']);
  });
});
