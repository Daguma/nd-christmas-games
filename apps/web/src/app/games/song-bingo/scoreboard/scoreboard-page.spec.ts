import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { appRoutes } from '../../../app.routes';
import { EVENT_SOURCE_FACTORY } from '../event-source';
import { RoomSnapshot } from '../song-bingo.models';
import { FakeEventSource, snapshot } from '../testing';

describe('Christmas Song Bingo page scoreboard', () => {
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
  const headings = () => [...page().querySelectorAll('h2')].map((h) => h.textContent?.replace(/\s+/g, ' ').trim());
  const card = [0, 1, 2].map((row) => [0, 1, 2].map((i) => ({ id: row * 3 + i, title: `Song ${row * 3 + i + 1}` })));
  const scoreboard = [{ player: 'Ana', lines: 1, bingos: 0, score: 1 }];
  const playing: Partial<RoomSnapshot> = { state: 'ROUND', referee: 'Marta', card, marks: [], scoreboard };

  async function receive(overrides: Partial<RoomSnapshot>) {
    source.emit('snapshot', snapshot(overrides));
    await harness.fixture.whenStable();
  }

  async function open(overrides: Partial<RoomSnapshot>) {
    harness = await RouterTestingHarness.create('/games/christmas-song-bingo');
    await receive(overrides);
  }

  it('shows the scoreboard below the card, and above it once the round is over (AC26)', async () => {
    await open(playing);
    expect(headings()).toEqual(['Your card', 'Scoreboard']);

    await receive({ ...playing, state: 'ROUND_OVER' });
    expect(headings()).toEqual(['Round over: scoreboard', 'Your card']);
  });

  it('shows the scoreboard to the referee too (AC26)', async () => {
    await open({ state: 'ROUND', you: { name: 'Marta', host: false }, referee: 'Marta', songList: [], scoreboard });

    expect(headings()).toEqual(['Referee console', 'Scoreboard']);
  });

  it('returns to the lobby without a scoreboard when the game is finished (AC38, AC42)', async () => {
    await open({ ...playing, state: 'ROUND_OVER' });
    await receive({ scoreboard: [{ player: 'Ana', lines: 0, bingos: 0, score: 0 }] });

    expect(page().querySelector('table')).toBeNull();
    expect(page().textContent).toContain('Room code');
  });

  it('does not lose the focus when the next round takes its button away (AC29)', async () => {
    await open({ ...playing, state: 'ROUND_OVER' });
    const next = [...page().querySelectorAll('button')].find((b) => b.textContent?.trim() === 'Next round');
    next?.focus();
    expect(document.activeElement).toBe(next);

    await receive(playing);

    expect(document.activeElement?.textContent?.trim()).toBe('Your card');
  });
});
