import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { RoomSnapshot } from '../song-bingo.models';
import { snapshot } from '../testing';
import { RefereeAway } from './referee-away';

describe('Song Bingo absent referee', () => {
  const url = '/api/song-bingo/rooms/ABC234/referee';
  const people = ['Ana', 'Luis', 'Eva', 'Marta', 'Pablo', 'Sara'].map((name) => ({ name, host: name === 'Ana' }));
  const scoreboard = ['Ana', 'Luis', 'Eva'].map((player) => ({ player, lines: 0, bingos: 0, score: 0 }));
  let http: HttpTestingController;
  let fixture: ComponentFixture<RefereeAway>;

  beforeEach(() => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  const element = () => fixture.nativeElement as HTMLElement;
  const clean = (node: Element | null | undefined) => node?.textContent?.replace(/\s+/g, ' ').trim();
  const status = () => clean(element().querySelector('[role="status"]'));
  const alert = () => clean(element().querySelector('[role="alert"]'));
  const select = () => element().querySelector('select') as HTMLSelectElement;
  const options = () => [...select().options].map(clean);
  const appoint = () => element().querySelector('button') as HTMLButtonElement;

  async function receive(overrides: Partial<RoomSnapshot> = {}) {
    fixture.componentRef.setInput(
      'room',
      snapshot({
        state: 'ROUND',
        participants: people,
        scoreboard,
        referee: 'Marta',
        refereeAway: true,
        ...overrides,
      }),
    );
    await fixture.whenStable();
  }

  async function open(overrides: Partial<RoomSnapshot> = {}) {
    fixture = TestBed.createComponent(RefereeAway);
    await receive(overrides);
  }

  async function choose(name: string) {
    select().value = name;
    select().dispatchEvent(new Event('change'));
    await fixture.whenStable();
  }

  async function press() {
    appoint().click();
    await fixture.whenStable();
  }

  const guest = { you: { name: 'Luis', host: false } };

  it('tells everyone that no song can be drawn while the referee is away (AC43)', async () => {
    await open({ ...guest, refereeAway: false });
    expect(status()).toBe('');

    await receive(guest);
    expect(status()).toBe(
      'The referee, Marta, is disconnected. No song can be drawn until they return or the host appoints another.',
    );
    expect(element().querySelector('select')).toBeNull();
    expect(element().querySelector('button')).toBeNull();

    await receive({ ...guest, refereeAway: false });
    expect(status()).toBe('The referee is back: Marta.');
  });

  it('offers the host only those who are not playing nor refereeing (AC44)', async () => {
    await open();

    expect(clean(element().querySelector(`label[for="${select().id}"]`))).toBe('New referee');
    expect(options()).toEqual(['Choose someone', 'Pablo', 'Sara']);
    expect(element().textContent).toContain('ABC234');
  });

  it('asks the host to invite someone when nobody can stand in (AC44)', async () => {
    await open({ participants: people.slice(0, 4) });

    expect(element().querySelector('select')).toBeNull();
    expect(element().textContent).toContain('Ask someone who is not playing to join with the code ABC234.');
  });

  it('appoints the chosen person, once, without applying the response (AC44)', async () => {
    await open();
    await press();
    expect(alert()).toBe('Choose someone first.');

    await choose('Sara');
    await press();
    await press();
    const request = http.expectOne(url);
    expect(request.request.method).toBe('PUT');
    expect(request.request.body).toEqual({ name: 'Sara' });
    request.flush(snapshot({ refereeAway: false }));
    await fixture.whenStable();

    expect(select().value).toBe('Sara');
  });

  it('says why the appointment was refused', async () => {
    await open();
    await choose('Pablo');
    await press();
    http.expectOne(url).flush({ reason: 'player-cannot-referee' }, { status: 409, statusText: 'Refused' });
    await fixture.whenStable();

    expect(alert()).toBe('Someone who is playing cannot become the referee.');
  });
});
