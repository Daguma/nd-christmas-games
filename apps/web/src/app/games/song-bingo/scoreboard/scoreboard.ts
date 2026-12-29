import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  afterRenderEffect,
  computed,
  inject,
  input,
  linkedSignal,
  signal,
  viewChild,
} from '@angular/core';
import { Observable } from 'rxjs';
import { errorMessage } from '../messages';
import { SongBingoApi } from '../song-bingo.api';
import { RoomSnapshot } from '../song-bingo.models';

/**
 * The totals of the game, in the order the server gives them, and the host's controls over it.
 * Action responses are ignored: what changed arrives through the event stream.
 */
@Component({
  selector: 'xg-song-bingo-scoreboard',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <section
      class="rounded-2xl bg-surface px-3 py-3"
      [class]="over() ? 'border-4 border-accent' : 'border-2 border-border'"
      aria-labelledby="scoreboard-title"
    >
      <h2 id="scoreboard-title" class="mb-2 text-card-title font-bold">
        {{ over() ? 'Round over: scoreboard' : 'Scoreboard' }}
      </h2>
      <table class="w-full text-left">
        <caption class="mb-2 text-left text-footer">
          Totals of this game: 1 point per line, 3 per bingo.
        </caption>
        <thead>
          <tr class="border-b-2 border-text">
            <th scope="col" class="py-1 pr-2">Player</th>
            <th scope="col" class="px-1 py-1 text-right">Lines</th>
            <th scope="col" class="px-1 py-1 text-right">Bingos</th>
            <th scope="col" class="py-1 pl-1 text-right">Score</th>
          </tr>
        </thead>
        <tbody>
          @for (entry of room().scoreboard; track entry.player) {
            <tr class="border-b border-border">
              <th scope="row" class="py-1 pr-2 font-normal wrap-anywhere">
                {{ entry.player }}{{ entry.player === room().you.name ? ' (you)' : '' }}
              </th>
              <td class="px-1 py-1 text-right">{{ entry.lines }}</td>
              <td class="px-1 py-1 text-right">{{ entry.bingos }}</td>
              <td class="py-1 pl-1 text-right font-bold">{{ entry.score }}</td>
            </tr>
          }
        </tbody>
      </table>

      @if (room().you.host) {
        @if (failure(); as message) {
          <p class="mt-3 border-l-4 border-accent pl-3 font-bold" role="alert">{{ message }}</p>
        }
        <div class="mt-3 flex flex-col gap-2">
          @if (over()) {
            <button
              type="button"
              class="min-h-12 w-full rounded-lg bg-accent px-4 py-2 font-bold text-on-accent"
              [attr.aria-disabled]="busy()"
              (click)="next()"
            >
              Next round
            </button>
          }
          @if (confirming()) {
            <div class="flex flex-col gap-2" role="group" aria-labelledby="finish-question">
              <p id="finish-question" class="font-bold">
                Finish the game? Everyone returns to the lobby and the scores are cleared.
              </p>
              <button
                #keepButton
                type="button"
                class="min-h-11 w-full rounded-lg border-2 border-text px-4 py-2 font-bold"
                aria-describedby="finish-question"
                (click)="confirming.set(false)"
              >
                Keep playing
              </button>
              <button
                type="button"
                class="min-h-11 w-full rounded-lg border-2 border-accent px-4 py-2 font-bold"
                [attr.aria-disabled]="busy()"
                (click)="finish()"
              >
                Yes, finish
              </button>
            </div>
          } @else {
            <button
              #finishButton
              type="button"
              class="min-h-11 w-full rounded-lg border-2 border-text px-4 py-2 font-bold"
              (click)="confirming.set(true)"
            >
              Finish game
            </button>
          }
        </div>
      }
    </section>
  `,
})
export class Scoreboard {
  private readonly api = inject(SongBingoApi);

  readonly room = input.required<RoomSnapshot>();

  protected readonly over = computed(() => this.room().state === 'ROUND_OVER');
  protected readonly confirming = signal(false);
  protected readonly busy = signal(false);
  /** A refusal stays until the game moves on. */
  protected readonly failure = linkedSignal<string, string | null>({
    source: () => this.room().state,
    computation: () => null,
  });

  private readonly keepButton = viewChild<ElementRef<HTMLButtonElement>>('keepButton');
  private readonly finishButton = viewChild<ElementRef<HTMLButtonElement>>('finishButton');

  constructor() {
    let asked = false;
    afterRenderEffect(() => {
      // The button just pressed is replaced: move to the safe choice, and back again.
      const keep = this.keepButton()?.nativeElement;
      const finish = this.finishButton()?.nativeElement;
      if (keep) {
        keep.focus();
        asked = true;
      } else if (asked && finish) {
        finish.focus();
        asked = false;
      }
    });
  }

  protected next(): void {
    this.send(this.api.newRound(this.room().code));
  }

  protected finish(): void {
    this.send(this.api.finishGame(this.room().code));
  }

  private send(request: Observable<RoomSnapshot>): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.failure.set(null);
    request.subscribe({
      next: () => this.busy.set(false),
      error: (error: unknown) => {
        this.busy.set(false);
        this.failure.set(errorMessage(error));
      },
    });
  }
}
