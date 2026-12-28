import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  afterNextRender,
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
import { CallKind, ResolvedCall, RoomSnapshot, Song, Win } from '../song-bingo.models';
import { roundWins } from './round-wins';

const KINDS: { kind: CallKind; label: string }[] = [
  { kind: 'LINE', label: 'Line' },
  { kind: 'BINGO', label: 'Bingo' },
];

/**
 * A player's card while a game is on. It only shows what the latest snapshot says: action responses
 * are ignored, and the calls the game makes by itself arrive like any other.
 */
@Component({
  selector: 'xg-song-bingo-card',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <h2 #heading tabindex="-1" class="mb-3 text-card-title font-bold">Your card</h2>

    <!-- The only live region: the texts below would otherwise be read twice. -->
    <p class="sr-only" role="status">{{ news().text }}</p>

    @if (room().state === 'ROUND_OVER') {
      <p class="mb-3 font-bold" data-testid="round-over">The round is over.</p>
    }
    @if (room().out) {
      <p id="out-message" class="mb-3 border-l-4 border-accent pl-3 font-bold" data-testid="out">
        {{ outMessage }}
      </p>
    }
    @if (room().call; as call) {
      <p class="mb-3 font-bold break-words" data-testid="call">{{ checking(call) }}</p>
    }
    @if (room().ownCallPending) {
      <p class="mb-3" data-testid="pending">Your call is waiting to be checked. You cannot unmark until then.</p>
    }
    @if (room().penalised) {
      <p class="mb-3 border-l-4 border-accent pl-3 font-bold" data-testid="penalised">
        Your call was wrong. You can call again after the next song.
      </p>
    }
    @if (room().lastCall; as last) {
      <p class="mb-3 break-words" data-testid="last-call">
        <span aria-hidden="true">{{ last.accepted ? '✓' : '✗' }}</span> {{ result(last) }}
      </p>
    }

    <div class="mb-3 flex flex-col gap-2">
      @for (row of room().card; track $index) {
        <div class="grid grid-cols-3 gap-2" role="group" [attr.aria-label]="'Row ' + ($index + 1)">
          @for (song of row; track song.id) {
            <button
              type="button"
              class="flex min-h-24 min-w-0 flex-col items-center justify-center rounded-lg border-2 px-1 py-2 text-center text-footer wrap-anywhere hyphens-auto motion-safe:transition-transform motion-safe:active:scale-95 aria-disabled:border-dashed"
              [attr.aria-disabled]="!!room().out"
              [attr.aria-describedby]="room().out ? 'out-message' : null"
              [class]="marked().has(song.id) ? 'border-accent bg-accent font-bold text-on-accent' : 'border-text bg-surface'"
              [class.border-double]="winning().has(song.id)"
              [class.border-8]="winning().has(song.id)"
              [attr.aria-pressed]="marked().has(song.id)"
              (click)="toggle(song.id)"
            >
              @if (marked().has(song.id)) {
                <span aria-hidden="true">✓</span>
              }
              <span class="max-w-full">{{ song.title }}</span>
              @if (winning().has(song.id)) {
                <span class="font-bold"><span aria-hidden="true">★</span> Winner</span>
              }
            </button>
          }
        </div>
      }
    </div>

    @if (failure(); as message) {
      <p class="mb-3 border-l-4 border-accent pl-3 font-bold" role="alert">{{ message }}</p>
    }
    <div class="mb-4 grid grid-cols-2 gap-2">
      @for (option of kinds; track option.kind) {
        <button
          type="button"
          class="min-h-12 rounded-lg bg-accent px-4 py-2 font-bold text-on-accent motion-safe:transition-transform motion-safe:active:scale-95"
          [attr.aria-disabled]="!!room().out || sending().has(option.kind)"
          [attr.aria-describedby]="room().out ? 'out-message' : null"
          (click)="claim(option.kind)"
        >
          {{ option.label }}
        </button>
      }
    </div>

    <h3 class="font-bold">Prizes this round</h3>
    <ul class="mb-4 list-disc pl-6 break-words">
      <li data-testid="line-prize">{{ prizes().line }}</li>
      <li data-testid="bingo-prize">{{ prizes().bingo }}</li>
    </ul>

    <h3 class="font-bold">Songs drawn</h3>
    @if (room().drawn.length) {
      <ol class="list-decimal pl-8 break-words" aria-label="Songs drawn">
        @for (song of room().drawn; track song.id) {
          <li>{{ song.title }}</li>
        }
      </ol>
    } @else {
      <p>No songs drawn yet.</p>
    }
  `,
})
export class Card {
  private readonly api = inject(SongBingoApi);

  readonly room = input.required<RoomSnapshot>();

  protected readonly kinds = KINDS;
  protected readonly outMessage = 'You were away too long. You play again in the next round.';
  protected readonly marked = computed(() => new Set(this.room().marks));
  private readonly wins = computed(() => roundWins(this.room().wins, this.room().state));
  protected readonly winning = computed(
    () => new Set(this.wins().filter((win) => win.player === this.room().you.name).flatMap((win) => win.songs)),
  );
  protected readonly prizes = computed(() => ({
    line: this.prize('Line', this.wins().find((win) => win.kind === 'LINE')),
    bingo: this.prize('Bingo', this.wins().find((win) => win.kind === 'BINGO')),
  }));

  /** What changed since the snapshot before, in words. The first one is not news. */
  protected readonly news = linkedSignal<RoomSnapshot, { text: string }>({
    source: this.room,
    computation: (room, previous) => ({
      text: (previous && this.changes(previous.source, room)) || (previous?.value.text ?? ''),
    }),
  });

  /** Song ids and call kinds whose request has not been answered yet. */
  protected readonly sending = signal<ReadonlySet<number | CallKind>>(new Set());
  /** A refusal stays until something that could have caused it changes. */
  protected readonly failure = linkedSignal<string, string | null>({
    source: () => {
      const { state, drawn, marks, call, lastCall, penalised, ownCallPending, out } = this.room();
      return JSON.stringify([state, drawn, marks, call?.id, lastCall?.id, penalised, ownCallPending, out]);
    },
    computation: () => null,
  });

  private readonly heading = viewChild.required<ElementRef<HTMLHeadingElement>>('heading');

  constructor() {
    // The lobby that was in use is gone: without this, focus falls back to the top of the page.
    afterNextRender(() => this.heading().nativeElement.focus());
  }

  protected toggle(songId: number): void {
    const code = this.room().code;
    this.send(songId, this.marked().has(songId) ? this.api.unmark(code, songId) : this.api.mark(code, songId));
  }

  protected claim(kind: CallKind): void {
    this.send(kind, this.api.call(this.room().code, kind));
  }

  protected checking(call: { player: string; kind: CallKind }): string {
    return `Checking ${this.whose(call.player)} ${call.kind.toLowerCase()} call.`;
  }

  protected result(call: ResolvedCall): string {
    const whose = this.whose(call.player);
    const verdict = call.accepted ? 'accepted' : 'rejected';
    return `${whose[0].toUpperCase()}${whose.slice(1)} ${call.kind.toLowerCase()} call was ${verdict}.`;
  }

  private whose(player: string): string {
    return player === this.room().you.name ? 'your' : `${player}'s`;
  }

  private prize(label: string, win: Win | undefined): string {
    const room = this.room();
    if (!win) {
      return `${label}: ${room.state === 'ROUND_OVER' ? 'not won' : 'not won yet'}.`;
    }
    const winner = win.player === room.you.name ? 'you' : win.player;
    // Players do not get the whole list: the titles come from the draw and from their own card.
    const known: Song[] = [...room.drawn, ...(room.card?.flat() ?? [])];
    const titles = win.songs.flatMap((id) => known.find((song) => song.id === id)?.title ?? []);
    // Nine titles would only repeat the list of drawn songs.
    const songs = win.kind === 'LINE' && titles.length ? ` with ${titles.join(', ')}` : '';
    return `${label}: won by ${winner}${songs}.`;
  }

  private changes(before: RoomSnapshot, after: RoomSnapshot): string {
    const news = after.drawn
      .filter((song) => !before.drawn.some((old) => old.id === song.id))
      .map((song) => `New song: ${song.title}.`);
    if (after.out && !before.out) {
      news.push(this.outMessage);
    }
    if (after.lastCall && after.lastCall.id !== before.lastCall?.id) {
      news.push(this.result(after.lastCall));
    }
    if (after.state === 'ROUND_OVER' && before.state !== 'ROUND_OVER') {
      news.push('The round is over.');
    }
    if (after.call && after.call.id !== before.call?.id) {
      news.push(this.checking(after.call));
    }
    return news.join(' ');
  }

  private send(key: number | CallKind, request: Observable<RoomSnapshot>): void {
    if (this.room().out || this.sending().has(key)) {
      return;
    }
    const settle = () => this.sending.update((keys) => new Set([...keys].filter((other) => other !== key)));
    this.sending.update((keys) => new Set([...keys, key]));
    this.failure.set(null);
    request.subscribe({
      next: settle,
      error: (error: unknown) => {
        settle();
        this.failure.set(errorMessage(error));
      },
    });
  }
}
