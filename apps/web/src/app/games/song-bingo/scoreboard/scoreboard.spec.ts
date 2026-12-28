import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RoomSnapshot, Score } from '../song-bingo.models';
import { snapshot } from '../testing';
import { Scoreboard } from './scoreboard';

describe('Song Bingo scoreboard', () => {
  const room = '/api/song-bingo/rooms/ABC234';
  const scores: Score[] = [
    { player: 'Luis', lines: 2, bingos: 1, score: 5 },
    { player: 'Ana', lines: 0, bingos: 1, score: 3 },
    { player: 'Eva', lines: 0, bingos: 1, score: 3 },
  ];
  let http: HttpTestingController;
  let fixture: ComponentFixture<Scoreboard>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const element = () => fixture.nativeElement as HTMLElement;
  const clean = (node: Element | null | undefined) => node?.textContent?.replace(/\s+/g, ' ').trim();
  const rows = () =>
    [...element().querySelectorAll('tbody tr')].map((row) => [...row.querySelectorAll('th, td')].map(clean));
  const button = (label: string) =>
    [...element().querySelectorAll('button')].find((b) => clean(b) === label) as HTMLButtonElement;
  const buttons = () => [...element().querySelectorAll('button')].map(clean);
  const alert = () => clean(element().querySelector('[role="alert"]'));

  async function receive(overrides: Partial<RoomSnapshot> = {}) {
    fixture.componentRef.setInput('room', snapshot({ state: 'ROUND_OVER', scoreboard: scores, ...overrides }));
    await fixture.whenStable();
  }

  async function open(overrides: Partial<RoomSnapshot> = {}) {
    fixture = TestBed.createComponent(Scoreboard);
    await receive(overrides);
  }

  async function press(label: string) {
    button(label).focus();
    button(label).click();
    await fixture.whenStable();
  }

  const guest = { you: { name: 'Eva', host: false } };

  it('lists every player with lines, bingos and score in a labelled table (AC26, AC28)', async () => {
    await open(guest);

    expect(clean(element().querySelector('caption'))).toContain('1 point per line, 3 per bingo');
    expect([...element().querySelectorAll('thead th[scope="col"]')].map(clean)).toEqual([
      'Player',
      'Lines',
      'Bingos',
      'Score',
    ]);
    expect(element().querySelectorAll('tbody th[scope="row"]').length).toBe(3);
    expect(rows()).toEqual([
      ['Luis', '2', '1', '5'],
      ['Ana', '0', '1', '3'],
      ['Eva (you)', '0', '1', '3'],
    ]);
  });

  it('keeps the order of the server, which breaks ties by name (AC27)', async () => {
    await open({ scoreboard: [scores[2], scores[0]] });

    expect(rows().map((row) => row[0])).toEqual(['Eva', 'Luis']);
  });

  it('stands out once the round is over (AC26)', async () => {
    await open({ state: 'ROUND' });
    expect(clean(element().querySelector('h2'))).toBe('Scoreboard');

    await receive();
    expect(clean(element().querySelector('h2'))).toBe('Round over: scoreboard');
  });

  it('gives no controls to anyone but the host', async () => {
    await open(guest);

    expect(buttons()).toEqual([]);
  });

  it('offers the next round only once the round is over (AC29)', async () => {
    await open({ state: 'ROUND' });
    expect(buttons()).toEqual(['Finish game']);
    await receive({ state: 'CHECKING' });
    expect(buttons()).toEqual(['Finish game']);

    await receive();
    expect(buttons()).toEqual(['Next round', 'Finish game']);
    await press('Next round');
    await press('Next round');

    const request = http.expectOne(`${room}/rounds`);
    expect(request.request.method).toBe('POST');
  });

  it('asks in the page before finishing the game (AC38)', async () => {
    const confirm = vi.spyOn(window, 'confirm');
    await open();
    await press('Finish game');

    expect(element().textContent).toContain('Everyone returns to the lobby and the scores are cleared.');
    expect(document.activeElement).toBe(button('Keep playing'));
    http.expectNone(`${room}/games/current`);

    await press('Keep playing');
    expect(document.activeElement).toBe(button('Finish game'));

    await press('Finish game');
    await press('Yes, finish');
    await press('Yes, finish');
    const request = http.expectOne(`${room}/games/current`);
    expect(request.request.method).toBe('DELETE');
    expect(confirm).not.toHaveBeenCalled();
    confirm.mockRestore();
  });

  it('does not apply the response of an action', async () => {
    await open();
    await press('Next round');
    http.expectOne(`${room}/rounds`).flush(snapshot({ state: 'ROUND', scoreboard: [] }));
    await fixture.whenStable();

    expect(rows().length).toBe(3);
    expect(buttons()).toContain('Next round');
  });

  it('says why an action was refused, until the game moves on', async () => {
    await open();
    await press('Next round');
    http.expectOne(`${room}/rounds`).flush({ reason: 'round-not-over' }, { status: 409, statusText: 'Refused' });
    await fixture.whenStable();
    expect(alert()).toBe('This round has not finished yet.');

    await receive({ state: 'ROUND' });
    expect(alert()).toBeUndefined();
  });
});
