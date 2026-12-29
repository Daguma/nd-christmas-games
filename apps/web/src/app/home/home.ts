import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { GameCatalogService, GameSummary } from '../games/game-catalog.service';

type LoadState = 'loading' | 'ready' | 'error';

@Component({
  imports: [RouterLink],
  selector: 'xg-home',
  changeDetection: ChangeDetectionStrategy.OnPush,
  // Custom elements are inline by default; the page content needs a block box.
  host: { class: 'block' },
  template: `
    <h1 class="my-page-title text-page-title font-bold">Family minigames</h1>
    <p class="my-paragraph text-lead">Pick a game and play together on any phone, tablet or computer.</p>

    @switch (state()) {
      @case ('loading') {
        <p class="my-4" role="status">Loading minigames…</p>
      }
      @case ('error') {
        <p class="my-4" role="alert">Could not load the minigames. Please try again later.</p>
      }
      @default {
        @if (games().length === 0) {
          <p class="my-4" role="status">No minigames yet. They are on Santa's list!</p>
        } @else {
          <!-- One column on phones, more as space allows (tablet/desktop). -->
          <ul
            class="mt-6 grid grid-cols-[repeat(auto-fill,minmax(min(100%,16rem),1fr))] gap-4"
            aria-label="Minigames"
          >
            @for (game of games(); track game.id) {
              <li class="relative rounded-2xl border-2 border-border bg-surface px-5 py-4">
                <h2 class="mb-2 text-card-title font-bold">
                  <!-- The link stretches over the card, so the whole card can be tapped. -->
                  <a class="underline after:absolute after:inset-0" [routerLink]="['/games', game.slug]">{{ game.title }}</a>
                </h2>
                <p>
                  {{ game.maxPlayers === null ? game.minPlayers + '+' : game.minPlayers + '–' + game.maxPlayers }} players
                </p>
              </li>
            }
          </ul>
        }
      }
    }
  `,
})
export class Home {
  private readonly catalog = inject(GameCatalogService);

  protected readonly state = signal<LoadState>('loading');
  protected readonly games = signal<GameSummary[]>([]);

  constructor() {
    this.catalog.list().subscribe({
      next: (games) => {
        this.games.set(games);
        this.state.set('ready');
      },
      error: () => this.state.set('error'),
    });
  }
}
