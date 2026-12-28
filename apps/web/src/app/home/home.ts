import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { GameCatalogService, GameSummary } from '../games/game-catalog.service';

type LoadState = 'loading' | 'ready' | 'error';

@Component({
  selector: 'xg-home',
  changeDetection: ChangeDetectionStrategy.OnPush,
  styleUrl: './home.scss',
  template: `
    <h1>Family minigames</h1>
    <p class="lead">Pick a game and play together on any phone, tablet or computer.</p>

    @switch (state()) {
      @case ('loading') {
        <p role="status">Loading minigames…</p>
      }
      @case ('error') {
        <p role="alert">Could not load the minigames. Please try again later.</p>
      }
      @default {
        @if (games().length === 0) {
          <p role="status">No minigames yet. They are on Santa's list!</p>
        } @else {
          <ul class="game-grid" aria-label="Minigames">
            @for (game of games(); track game.id) {
              <li class="game-card">
                <h2>{{ game.title }}</h2>
                <p>{{ game.minPlayers }}–{{ game.maxPlayers }} players</p>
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
