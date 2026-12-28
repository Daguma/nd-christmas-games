import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { appRoutes } from '../../app.routes';
import { EVENT_SOURCE_FACTORY } from './event-source';
import { RoomSnapshot } from './song-bingo.models';
import { FakeEventSource, snapshot } from './testing';

describe('Christmas Song Bingo page when connections drop', () => {
  let source: FakeEventSource;
  let harness: RouterTestingHarness;

  beforeEach(() => {
    sessionStorage.setItem('song-bingo.room', 'ABC234');
    TestBed.configureTestingModule({
      providers: [
        provideRouter(appRoutes),
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: EVENT_SOURCE_FACTORY, useValue: (url: string) => (source = new FakeEventSource(url)) },
      ],
    });
  });

  afterEach(() => TestBed.inject(HttpTestingController).verify());

  const page = () => harness.routeNativeElement as HTMLElement;
  const text = () => page().textContent?.replace(/\s+/g, ' ') ?? '';
  const headings = () => [...page().querySelectorAll('h2')].map((h) => h.textContent?.replace(/\s+/g, ' ').trim());
  const card = [0, 1, 2].map((row) => [0, 1, 2].map((i) => ({ id: row * 3 + i, title: `Song ${row * 3 + i + 1}` })));
  const playing: Partial<RoomSnapshot> = { state: 'ROUND', referee: 'Marta', card, marks: [4], refereeAway: false };
  const candidate: Partial<RoomSnapshot> = {
    state: 'ROUND',
    you: { name: 'Pablo', host: false },
    referee: 'Marta',
    refereeAway: true,
  };

  async function receive(overrides: Partial<RoomSnapshot>) {
    source.emit('snapshot', snapshot(overrides));
    await harness.fixture.whenStable();
  }

  async function open(overrides: Partial<RoomSnapshot>) {
    harness = await RouterTestingHarness.create('/games/christmas-song-bingo');
    await receive(overrides);
  }

  it('keeps the card and marks through a short disconnection (AC40, AC50)', async () => {
    await open(playing);

    source.fail();
    await harness.fixture.whenStable();
    expect(text()).toContain('Reconnecting…');
    expect(page().querySelectorAll('button[aria-pressed]').length).toBe(9);

    await receive(playing);
    expect(text()).not.toContain('Reconnecting');
    expect(page().querySelectorAll('button[aria-pressed="true"]').length).toBe(1);
  });

  it('tells players and the newcomer that the referee is away (AC43)', async () => {
    await open({ ...playing, refereeAway: true });
    expect(text()).toContain('No song can be drawn');

    await receive(candidate);
    expect(text()).toContain('No song can be drawn');
  });

  it('keeps a newcomer waiting, and gives them the console once appointed (AC44)', async () => {
    await open(candidate);
    expect(headings()).toContain('Waiting to stand in');
    expect(text()).toContain('Ask the host to appoint you as the new referee.');
    expect(text()).not.toContain('Room code');
    expect(page().querySelector('button[aria-pressed]')).toBeNull();

    await receive({ ...candidate, referee: 'Pablo', refereeAway: false, songList: [{ id: 0, title: 'Jingle Bells' }] });
    expect(headings()[0]).toBe('Referee console');
    expect(headings()).not.toContain('Waiting to stand in');
  });

  it('gives the replaced referee the waiting screen too', async () => {
    await open({ state: 'ROUND', you: { name: 'Marta', host: false }, referee: 'Pablo', refereeAway: false });

    expect(headings()).toContain('Waiting to stand in');
    expect(text()).toContain('you are not playing in it');
  });

  it('says the room was closed, on the start screen, with the focus on the message (AC39)', async () => {
    await open(playing);

    source.emit('closed', { reason: 'host-gone' });
    await harness.fixture.whenStable();

    const alert = page().querySelector('[role="alert"]');
    expect(alert?.textContent?.trim()).toBe('The host left, so the room was closed.');
    expect(document.activeElement).toBe(alert);
    expect(page().querySelector('#create-form')).not.toBeNull();
    expect(sessionStorage.getItem('song-bingo.room')).toBeNull();
  });
});
