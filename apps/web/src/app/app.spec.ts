import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { App } from './app';

describe('App shell', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()],
    }).compileComponents();
  });

  it('exposes a skip link and the banner, main and contentinfo landmarks', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;

    const skip = el.querySelector('a.skip-link');
    expect(skip?.getAttribute('href')).toBe('#main');
    expect(skip?.textContent).toBe('Skip to content');
    expect(el.querySelector('header')).not.toBeNull();
    expect(el.querySelector('main#main')?.getAttribute('tabindex')).toBe('-1');
    expect(el.querySelector('footer')).not.toBeNull();
    expect(el.querySelector('header')?.textContent).toContain('Christmas Games');
  });
});
