import { provideHttpClient } from '@angular/common/http';
import { MOCK_PLATFORM_LOCATION_CONFIG } from '@angular/common/testing';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RoomSnapshot } from '../song-bingo.models';
import { snapshot } from '../testing';
import { Lobby } from './lobby';

describe('Song Bingo lobby', () => {
  const room = '/api/song-bingo/rooms/ABC234';
  const ana = { name: 'Ana', host: true };
  const luis = { name: 'Luis', host: false };
  const marta = { name: 'Marta', host: false };
  const titles = (count: number) => Array.from({ length: count }, (_, i) => `Song ${i + 1}`);
  let http: HttpTestingController;
  let fixture: ComponentFixture<Lobby>;

  /** Where the page was opened; read when the component is created. */
  let address: string;

  beforeEach(() => {
    address = 'http://192.168.1.20:4200/';
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        { provide: MOCK_PLATFORM_LOCATION_CONFIG, useFactory: () => ({ startUrl: address }) },
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const element = () => fixture.nativeElement as HTMLElement;
  const find = <T extends Element = HTMLElement>(selector: string) => element().querySelector(selector) as T;
  const textarea = () => find<HTMLTextAreaElement>('textarea');
  const text = (selector: string) => find(selector)?.textContent?.replace(/\s+/g, ' ').trim();
  const button = (label: string) =>
    [...element().querySelectorAll('button')].find((b) => b.textContent?.trim() === label) as HTMLButtonElement;

  async function receive(overrides: Partial<RoomSnapshot> = {}) {
    fixture.componentRef.setInput('room', snapshot({ participants: [ana, luis, marta], songs: [], ...overrides }));
    await fixture.whenStable();
  }

  async function open(overrides: Partial<RoomSnapshot> = {}) {
    fixture = TestBed.createComponent(Lobby);
    await receive(overrides);
  }

  async function write(value: string) {
    textarea().value = value;
    textarea().dispatchEvent(new Event('input'));
    await fixture.whenStable();
  }

  async function press(label: string) {
    button(label).click();
    await fixture.whenStable();
  }

  async function choose(name: string) {
    const select = find<HTMLSelectElement>('select');
    select.value = name;
    select.dispatchEvent(new Event('change'));
    await fixture.whenStable();
  }

  it('shows the code and the invitation link as selectable text', async () => {
    await open();

    expect(text('h2')).toBe('Room code: ABC234');
    const link = find('[data-testid="invitation-link"]');
    expect(link.textContent?.trim()).toBe('http://192.168.1.20:4200/games/christmas-song-bingo?code=ABC234');
    expect(link.classList).toContain('select-all');
  });

  it.each(['http://localhost:4200/', 'http://127.0.0.1:4200/', 'http://[::1]:4200/'])(
    'asks for the network address instead of giving a link that only works here: %s',
    async (url) => {
      address = url;
      await open();

      expect(find('[data-testid="invitation-link"]')).toBeNull();
      expect(text('[data-testid="local-address"]')).toBe(
        "Phones cannot open a localhost link. Open the game with this computer's network address " +
          '(for example http://192.168.1.20:4200) and create the room again there.',
      );
    },
  );

  it('shows a player only who is in and who the referee is (AC11)', async () => {
    await open({ you: luis, referee: 'Marta', songs: undefined });

    const names = [...element().querySelectorAll('ul li')].map((li) => li.textContent?.trim());
    expect(names).toEqual(['Ana (host)', 'Luis (you)', 'Marta (referee)']);
    expect(text('[data-testid="referee"]')).toBe('Referee: Marta');
    expect(element().querySelectorAll('textarea, select, button, input').length).toBe(0);
    expect(find('[data-testid="invitation-link"]')).toBeNull();
  });

  it('counts the different songs as the host types', async () => {
    await open();
    expect(find('label[for="songs"]').textContent).toContain('one title per line');

    await write('Jingle Bells\n\n  jingle   bells \nSilent\u200B Night\nSilent Night\n   ');
    expect(text('#songs-count')).toBe('2 different songs. 18 more needed.');

    await write(titles(20).join('\n'));
    expect(text('#songs-count')).toBe('20 different songs.');
    expect(textarea().getAttribute('aria-describedby')).toContain('songs-count');
  });

  it('saves the typed lines and waits for the stream to show the list', async () => {
    await open();
    await write('Jingle Bells\n\nSilent Night');
    await press('Save list');

    const request = http.expectOne(`${room}/songs`);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ songs: ['Jingle Bells', '', 'Silent Night'] });
    request.flush(snapshot({ songs: ['Something else'] }));
    await fixture.whenStable();
    expect(textarea().value).toBe('Jingle Bells\n\nSilent Night');
    expect(text('[data-testid="save-state"]')).toBe('You have unsaved changes.');

    await receive({ songs: ['Jingle Bells', 'Silent Night'] });
    expect(text('[data-testid="save-state"]')).toBe('List saved.');
  });

  it('explains why the list was not saved', async () => {
    await open();
    await write('x'.repeat(101));
    await press('Save list');
    http.expectOne(`${room}/songs`).flush({ reason: 'title-too-long' }, { status: 400, statusText: 'Bad' });
    await fixture.whenStable();

    expect(text('[role="alert"]')).toBe('A song title is too long. Use up to 100 characters.');
    expect(textarea().value).toBe('x'.repeat(101));
  });

  it('keeps unsaved edits when a snapshot arrives', async () => {
    await open({ songs: ['Old song'] });
    await write('Old song\nNew song');

    await receive({ songs: ['Old song'], participants: [ana, luis, marta, { name: 'Eva', host: false }] });

    expect(textarea().value).toBe('Old song\nNew song');
  });

  it('offers the list saved earlier in the room (AC41)', async () => {
    await open({ songs: ['Jingle Bells', 'Silent Night'] });

    expect(textarea().value).toBe('Jingle Bells\nSilent Night');
    expect(text('#songs-count')).toBe('2 different songs. 18 more needed.');
  });

  it('lets the host choose anyone else as referee (AC33)', async () => {
    await open();
    const options = [...element().querySelectorAll('option')].map((o) => o.value);
    expect(options).toEqual(['', 'Luis', 'Marta']);
    expect(text('[data-testid="referee"]')).toBe('No referee yet.');

    await choose('Marta');
    await press('Set referee');
    const request = http.expectOne(`${room}/referee`);
    expect(request.request.body).toEqual({ name: 'Marta' });
    request.flush(snapshot({ referee: 'Marta' }));
    await fixture.whenStable();
    expect(text('[data-testid="referee"]')).toBe('No referee yet.');

    await receive({ referee: 'Marta' });
    expect(text('[data-testid="referee"]')).toBe('Referee: Marta');
    expect(find<HTMLSelectElement>('select').value).toBe('Marta');
  });

  it('asks who before appointing a referee', async () => {
    await open();
    await press('Set referee');

    expect(text('[role="alert"]')).toBe('Choose someone first.');
  });

  it.each([
    ['songs-missing', 'Create a song list first.'],
    ['not-enough-songs', 'The list needs at least 20 different songs.'],
    ['not-enough-players', 'At least 3 players are needed, besides the referee.'],
    ['referee-required', 'Choose a referee first.'],
  ])('says why the game does not start: %s (AC8, AC9, AC10, AC35)', async (reason, message) => {
    await open();
    await press('Start game');
    const request = http.expectOne(`${room}/games`);
    expect(request.request.method).toBe('POST');
    request.flush({ reason }, { status: 409, statusText: 'Refused' });
    await fixture.whenStable();

    expect(text('[role="alert"]')).toBe(message);
  });

  it('drops a refusal once the room changes', async () => {
    await open();
    await press('Start game');
    http.expectOne(`${room}/games`).flush({ reason: 'referee-required' }, { status: 409, statusText: 'Refused' });
    await fixture.whenStable();

    await receive({ referee: 'Luis' });

    expect(find('[role="alert"]')).toBeNull();
  });

  it('does not start with unsaved changes to the list', async () => {
    await open({ songs: titles(20) });
    await write('Another song');
    await press('Start game');

    expect(text('[role="alert"]')).toBe('Save your song list first.');
    // http.verify() proves nothing was sent.
  });

  it('hides the setup once the game has started', async () => {
    await open({ state: 'ROUND' });

    expect(element().querySelectorAll('textarea, select, button').length).toBe(0);
    expect(element().textContent).toContain('The game has started.');
  });
});
