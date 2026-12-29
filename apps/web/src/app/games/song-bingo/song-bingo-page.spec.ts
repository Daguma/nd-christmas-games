import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { appRoutes } from '../../app.routes';
import { EVENT_SOURCE_FACTORY } from './event-source';
import { FakeEventSource, snapshot } from './testing';

describe('Christmas Song Bingo page', () => {
  const rooms = '/api/song-bingo/rooms';
  let sources: FakeEventSource[];
  let http: HttpTestingController;
  let harness: RouterTestingHarness;

  beforeEach(() => {
    sessionStorage.clear();
    sources = [];
    TestBed.configureTestingModule({
      providers: [
        provideRouter(appRoutes),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: EVENT_SOURCE_FACTORY,
          useValue: (url: string) => {
            const source = new FakeEventSource(url);
            sources.push(source);
            return source;
          },
        },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const page = () => harness.routeNativeElement as HTMLElement;
  const input = (id: string) => page().querySelector<HTMLInputElement>(`#${id}`) as HTMLInputElement;

  async function open(url = '/games/christmas-song-bingo') {
    harness = await RouterTestingHarness.create(url);
    await harness.fixture.whenStable();
  }

  async function type(id: string, value: string) {
    input(id).value = value;
    input(id).dispatchEvent(new Event('input'));
    await harness.fixture.whenStable();
  }

  async function submit(form: 'join' | 'create') {
    page().querySelector<HTMLButtonElement>(`#${form}-form button[type="submit"]`)?.click();
    await harness.fixture.whenStable();
  }

  async function refuseJoin(status: number, reason: string) {
    await type('join-code', 'abc234');
    await type('join-name', 'Luis');
    await submit('join');
    http.expectOne(`${rooms}/ABC234/participants`).flush({ reason }, { status, statusText: 'Refused' });
    await harness.fixture.whenStable();
  }

  const alert = () => page().querySelector('[role="alert"]')?.textContent?.trim();

  it('labels every field and asks for no personal data beyond a name', async () => {
    await open();

    const fields = [...page().querySelectorAll('input')];
    expect(fields.map((field) => field.id)).toEqual(['join-code', 'join-name', 'create-name']);
    for (const field of fields) {
      expect(page().querySelector(`label[for="${field.id}"]`)?.textContent?.trim()).toBeTruthy();
    }
  });

  it('creates a room and shows its code to the new host (AC1)', async () => {
    await open();
    await type('create-name', 'Ana');
    await submit('create');
    const request = http.expectOne(rooms);
    expect(request.request.body).toEqual({ name: 'Ana' });
    request.flush(snapshot());
    await harness.fixture.whenStable();

    expect(page().textContent).toContain('ABC234');
    expect(page().textContent).toContain('Ana (host)');
    expect(sources[0].url).toBe(`${rooms}/ABC234/events`);
  });

  it('prefills the code of an invitation link and asks for a name (AC2)', async () => {
    await open('/games/christmas-song-bingo?code=abc234');

    expect(input('join-code').value).toBe('ABC234');
    expect(page().querySelector('label[for="join-name"]')?.textContent).toContain('Your name');
  });

  it('explains that no room has that code (AC3)', async () => {
    await open();
    await refuseJoin(404, 'room-not-found');

    expect(alert()).toBe('There is no room with that code. Check it and try again.');
    expect(input('join-code').getAttribute('aria-invalid')).toBe('true');
    expect(input('join-code').getAttribute('aria-describedby')).toContain('join-error');
    expect(document.activeElement).toBe(input('join-code'));
    expect(sources.length).toBe(0);
  });

  it('asks for a name instead of sending a blank one (AC4)', async () => {
    await open();
    await type('join-code', 'ABC234');
    await type('join-name', '   ');
    await submit('join');

    expect(alert()).toBe('Choose a name.');
    expect(input('join-name').getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(input('join-name'));

    await submit('create');
    expect(page().querySelector('#create-error')?.textContent?.trim()).toBe('Choose a name.');
    // http.verify() proves nothing was sent.
  });

  it('asks for the code when it is missing', async () => {
    await open();
    await type('join-name', 'Luis');
    await submit('join');

    expect(alert()).toBe('Enter the room code.');
  });

  it('asks for another name when it is taken (AC5)', async () => {
    await open();
    await refuseJoin(409, 'name-taken');

    expect(alert()).toBe('Someone in this room already uses that name. Choose another.');
    expect(input('join-name').getAttribute('aria-invalid')).toBe('true');
  });

  it('says that the game has started (AC7)', async () => {
    await open();
    await refuseJoin(409, 'game-started');

    expect(alert()).toBe('The game has already started, so nobody else can join.');
  });

  it('says when the server cannot be reached', async () => {
    await open();
    await type('create-name', 'Ana');
    await submit('create');
    http.expectOne(rooms).error(new ProgressEvent('error'));
    await harness.fixture.whenStable();

    expect(alert()).toBe('Could not reach the game. Check your connection and try again.');
  });

  it('shows everyone the names that join, and says while reconnecting (AC6)', async () => {
    await open();
    await type('join-code', ' abc 234 ');
    await type('join-name', 'Luis');
    await submit('join');
    const ana = { name: 'Ana', host: true };
    const luis = { name: 'Luis', host: false };
    http.expectOne(`${rooms}/ABC234/participants`).flush(snapshot({ you: luis, participants: [ana, luis] }));
    await harness.fixture.whenStable();

    sources[0].emit('snapshot', snapshot({ you: luis, participants: [ana, luis, { name: 'Marta', host: false }] }));
    await harness.fixture.whenStable();

    const names = [...page().querySelectorAll('ul[aria-label="People in the room"] li')];
    expect(names.map((item) => item.textContent?.trim())).toEqual(['Ana (host)', 'Luis (you)', 'Marta']);
    expect(document.activeElement).toBe(page().querySelector('h2'));

    sources[0].fail();
    await harness.fixture.whenStable();
    expect(page().querySelector('[role="status"]')?.textContent).toContain('Reconnecting');
  });

  it('reconnects after a reload', async () => {
    sessionStorage.setItem('song-bingo.room', 'ABC234');
    await open();
    expect(page().querySelector('form')).toBeNull();

    sources[0].emit('snapshot', snapshot());
    await harness.fixture.whenStable();

    expect(page().textContent).toContain('ABC234');
  });

  it('returns to the start and says why when the room is closed', async () => {
    sessionStorage.setItem('song-bingo.room', 'ABC234');
    await open();

    sources[0].emit('closed', { reason: 'host-gone' });
    await harness.fixture.whenStable();

    expect(page().querySelector('#join-form')).not.toBeNull();
    expect(alert()).toBe('The host left, so the room was closed.');
  });

  async function rejoin(overrides: Parameters<typeof snapshot>[0]) {
    sessionStorage.setItem('song-bingo.room', 'ABC234');
    await open();
    sources[0].emit('snapshot', snapshot(overrides));
    await harness.fixture.whenStable();
  }

  it('shows a player their card while a game is on (AC12)', async () => {
    const card = [0, 1, 2].map((row) => [0, 1, 2].map((i) => ({ id: row * 3 + i, title: `Song ${row * 3 + i + 1}` })));
    await rejoin({ state: 'ROUND', referee: 'Marta', card, marks: [] });

    expect(page().querySelectorAll('button[aria-pressed]').length).toBe(9);
    expect(page().textContent).not.toContain('Room code');
  });

  it('gives the referee the console while a game is on (AC16, AC17)', async () => {
    const songList = [{ id: 0, title: 'Jingle Bells' }];
    await rejoin({ state: 'ROUND', you: { name: 'Marta', host: false }, referee: 'Marta', songList });

    expect(page().querySelector('[aria-label="Songs to call"]')?.textContent).toContain('Jingle Bells');
    expect(page().textContent).not.toContain('Room code');
  });

  it('offers no way to record a song to anyone else (AC16)', async () => {
    const card = [0, 1, 2].map((row) => [0, 1, 2].map((i) => ({ id: row * 3 + i, title: `Song ${row * 3 + i + 1}` })));
    await rejoin({ state: 'ROUND', referee: 'Marta', card, marks: [] });

    expect(page().querySelector('[aria-label="Songs to call"]')).toBeNull();
  });

  it('keeps the referee out of the card while a game is on', async () => {
    await rejoin({ state: 'ROUND', you: { name: 'Marta', host: false }, referee: 'Marta' });

    expect(page().querySelector('button[aria-pressed]')).toBeNull();
    expect(page().textContent).toContain('The game has started.');
  });
});
