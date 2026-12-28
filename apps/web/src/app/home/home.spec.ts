import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { Home } from './home';

describe('Home', () => {
  let http: HttpTestingController;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [Home],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists the minigames returned by the catalog API', async () => {
    const fixture = TestBed.createComponent(Home);
    fixture.detectChanges();
    http.expectOne('/api/games').flush([
      { id: 'MG-001', slug: 'gift-hunt', title: 'Gift hunt', minPlayers: 2, maxPlayers: 6 },
    ]);
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    const items = el.querySelectorAll('ul[aria-label="Minigames"] li');
    expect(items.length).toBe(1);
    expect(items[0].textContent).toContain('Gift hunt');
    expect(items[0].textContent).toContain('2–6 players');
  });

  it('links each card to its game and shows an open-ended player count', async () => {
    const fixture = TestBed.createComponent(Home);
    fixture.detectChanges();
    http.expectOne('/api/games').flush([
      { id: 'MG-001', slug: 'christmas-song-bingo', title: 'Christmas Song Bingo', minPlayers: 3, maxPlayers: null },
    ]);
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    const link = el.querySelector('ul[aria-label="Minigames"] a');
    expect(link?.getAttribute('href')).toBe('/games/christmas-song-bingo');
    expect(link?.textContent?.trim()).toBe('Christmas Song Bingo');
    expect(el.querySelector('li p')?.textContent?.trim()).toBe('3+ players');
  });

  it('shows an empty state when no minigames exist yet', async () => {
    const fixture = TestBed.createComponent(Home);
    fixture.detectChanges();
    http.expectOne('/api/games').flush([]);
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(el.querySelector('[role="status"]')?.textContent).toContain('No minigames yet');
  });

  it('announces an error when the catalog cannot be loaded', async () => {
    const fixture = TestBed.createComponent(Home);
    fixture.detectChanges();
    http.expectOne('/api/games').flush('down', { status: 503, statusText: 'Unavailable' });
    await fixture.whenStable();
    fixture.detectChanges();
    const el = fixture.nativeElement as HTMLElement;

    expect(el.querySelector('[role="alert"]')?.textContent).toContain('Could not load the minigames');
  });
});
