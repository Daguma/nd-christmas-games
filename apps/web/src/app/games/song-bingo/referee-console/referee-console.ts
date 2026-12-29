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
import { PendingCall, ResolvedCall, RoomSnapshot } from '../song-bingo.models';
import { searchable } from './song-search';

type Action = 'draw' | 'undo' | 'confirm';

/**
 * What the referee does during a game: record the songs, undo the last one and confirm the calls.
 * It only shows what the latest snapshot says: action responses are ignored.
 */
@Component({
  selector: 'xg-song-bingo-referee-console',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block', '(focusin)': 'focused = $event.target' },
  template: `
    <h2 #heading tabindex="-1" class="mb-3 text-card-title font-bold">Referee console</h2>

    <p class="sr-only" role="status" data-testid="news">{{ news().text }}</p>

    @if (room().state === 'ROUND_OVER') {
      <p class="mb-3 font-bold" data-testid="round-over">The round is over.</p>
    }
    @if (room().lastCall; as last) {
      <p class="mb-3 break-words" data-testid="last-call">
        <span aria-hidden="true">{{ last.accepted ? '✓' : '✗' }}</span> {{ result(last) }}
      </p>
    }

    @if (room().call; as call) {
      <section class="mb-4 rounded-2xl border-4 border-accent bg-surface px-4 py-3" aria-labelledby="call-title">
        <h3 #callHeading id="call-title" tabindex="-1" class="font-bold">Call to check</h3>
        <p class="mb-2 break-words" data-testid="caller">{{ call.player }} called {{ call.kind.toLowerCase() }}.</p>
        <ul class="mb-2" aria-label="Claimed songs">
          @for (song of call.songs; track song.id) {
            <li class="wrap-anywhere" [class.font-bold]="!song.drawn">
              <span aria-hidden="true">{{ song.drawn ? '✓' : '✗' }}</span>
              {{ song.title }}: {{ song.drawn ? 'drawn' : 'not drawn' }}
            </li>
          }
        </ul>
        <p class="mb-3 font-bold" data-testid="verdict">
          <span aria-hidden="true">{{ call.valid ? '✓' : '✗' }}</span>
          {{
            call.valid
              ? 'The game says this call is valid. Confirming accepts it.'
              : 'The game says this call is not valid. Confirming rejects it.'
          }}
        </p>
        @if (failure()?.action === 'confirm') {
          <p class="mb-3 border-l-4 border-accent pl-3 font-bold" role="alert">{{ failure()?.message }}</p>
        }
        <button
          type="button"
          class="min-h-12 w-full rounded-lg bg-accent px-4 py-2 font-bold text-on-accent"
          [attr.aria-disabled]="confirmed() === call.id"
          (click)="confirm(call)"
        >
          Confirm verdict
        </button>
      </section>
    }

    @if (paused()) {
      <p id="draw-paused" class="mb-3 border-l-4 border-accent pl-3 font-bold" data-testid="paused">
        The draw is paused until the call has been checked.
      </p>
    }

    @if (room().state !== 'ROUND_OVER') {
      @if (room().drawn[room().drawn.length - 1]; as last) {
        <p class="mb-2 wrap-anywhere" data-testid="last-song">Last song: {{ last.title }}</p>
        @if (failure()?.action === 'undo') {
          <p class="mb-2 border-l-4 border-accent pl-3 font-bold" role="alert">{{ failure()?.message }}</p>
        }
        <button
          type="button"
          class="mb-4 min-h-11 w-full rounded-lg border-2 border-text px-4 py-2 font-bold aria-disabled:border-dashed"
          [attr.aria-disabled]="paused() || undoing()"
          [attr.aria-describedby]="paused() ? 'draw-paused' : null"
          (click)="undo()"
        >
          Undo last song
        </button>
      }

      <h3 #pendingHeading tabindex="-1" class="font-bold">Songs to call ({{ pending().length }})</h3>
      <label for="song-search" class="mt-2 mb-1 block">Search by title</label>
      <input
        #searchInput
        id="song-search"
        type="search"
        autocomplete="off"
        class="min-h-11 w-full rounded-lg border-2 border-text bg-bg px-3"
        [value]="query()"
        (input)="query.set(searchInput.value)"
      />
      <p class="my-1" role="status" data-testid="matches">{{ matchesText() }}</p>
      @if (failure()?.action === 'draw') {
        <p class="mb-2 border-l-4 border-accent pl-3 font-bold" role="alert">{{ failure()?.message }}</p>
      }
      <!-- Scrolls by itself, so that 500 songs do not push the drawn ones out of reach. -->
      <ul class="mb-4 flex max-h-[60vh] flex-col gap-2 overflow-y-auto p-1" aria-label="Songs to call">
        @for (song of matches(); track song.id) {
          <li>
            <button
              type="button"
              class="min-h-11 w-full rounded-lg border-2 border-text bg-surface px-3 py-2 text-left wrap-anywhere aria-disabled:border-dashed"
              [attr.aria-disabled]="paused() || sending().has(song.id)"
              [attr.aria-describedby]="paused() ? 'draw-paused' : null"
              (click)="draw(song.id)"
            >
              {{ song.title }}
            </button>
          </li>
        }
      </ul>
    }

    <h3 class="font-bold">Songs drawn ({{ room().drawn.length }})</h3>
    @if (room().drawn.length) {
      <ol class="list-decimal pl-10 wrap-anywhere" aria-label="Songs drawn">
        @for (song of room().drawn; track song.id) {
          <li>{{ song.title }}</li>
        }
      </ol>
    } @else {
      <p>No songs drawn yet.</p>
    }
  `,
})
export class RefereeConsole {
  private readonly api = inject(SongBingoApi);

  readonly room = input.required<RoomSnapshot>();

  protected readonly paused = computed(() => this.room().state === 'CHECKING');
  protected readonly query = signal('');
  protected readonly pending = computed(() => {
    const drawn = new Set(this.room().drawn.map((song) => song.id));
    return (this.room().songList ?? []).filter((song) => !drawn.has(song.id));
  });
  protected readonly matches = computed(() => {
    const wanted = searchable(this.query());
    return this.pending().filter((song) => searchable(song.title).includes(wanted));
  });
  protected readonly matchesText = computed(() => {
    if (!searchable(this.query())) {
      return '';
    }
    const count = this.matches().length;
    if (!count) {
      return 'No song matches.';
    }
    return count === 1 ? '1 song matches.' : `${count} songs match.`;
  });

  /** What changed since the snapshot before, in words. The first one is not news. */
  protected readonly news = linkedSignal<RoomSnapshot, { text: string }>({
    source: this.room,
    computation: (room, previous) => ({
      text: (previous && this.changes(previous.source, room)) || (previous?.value.text ?? ''),
    }),
  });

  /** Songs whose draw has not been answered yet. */
  protected readonly sending = signal<ReadonlySet<number>>(new Set());
  protected readonly undoing = signal(false);
  /** The call already sent. It stays until refused: the stream may lag behind the response. */
  protected readonly confirmed = signal<number | null>(null);
  /** A refusal stays until something that could have caused it changes. */
  protected readonly failure = linkedSignal<string, { action: Action; message: string } | null>({
    source: () => {
      const { state, drawn, call, lastCall, refereeAway } = this.room();
      return JSON.stringify([state, drawn, call?.id, lastCall?.id, refereeAway]);
    },
    computation: () => null,
  });

  /** The last element of the console that had the focus. */
  protected focused: EventTarget | null = null;
  private shownCall?: number;
  private readonly heading = viewChild.required<ElementRef<HTMLHeadingElement>>('heading');
  private readonly callHeading = viewChild<ElementRef<HTMLHeadingElement>>('callHeading');
  private readonly pendingHeading = viewChild<ElementRef<HTMLHeadingElement>>('pendingHeading');

  constructor() {
    let shown = false;
    afterRenderEffect(() => {
      const call = this.room().call?.id;
      const callHeading = this.callHeading()?.nativeElement;
      this.pending();
      if (call !== this.shownCall && callHeading) {
        // A new call stops the game: bring it into view, however far down the list the referee is.
        callHeading.focus();
      } else if (!shown) {
        // The lobby that was in use is gone: without this, focus falls back to the top of the page.
        this.heading().nativeElement.focus();
      } else if (this.focused instanceof Node && !this.focused.isConnected) {
        // The button just used is gone with the change it made.
        (this.pendingHeading() ?? this.heading()).nativeElement.focus({ preventScroll: true });
      }
      this.shownCall = call;
      shown = true;
    });
  }

  protected draw(songId: number): void {
    if (this.paused() || this.sending().has(songId)) {
      return;
    }
    const query = this.query();
    const settle = () => this.sending.update((ids) => new Set([...ids].filter((id) => id !== songId)));
    this.sending.update((ids) => new Set([...ids, songId]));
    this.send('draw', this.api.draw(this.room().code, songId), settle, () => {
      settle();
      // Ready for the next song, unless the referee is already typing it.
      if (this.query() === query) {
        this.query.set('');
      }
    });
  }

  protected undo(): void {
    if (this.paused() || this.undoing()) {
      return;
    }
    const settle = () => this.undoing.set(false);
    this.undoing.set(true);
    this.send('undo', this.api.undoLastDraw(this.room().code), settle, settle);
  }

  protected confirm(call: PendingCall): void {
    if (this.confirmed() === call.id) {
      return;
    }
    this.confirmed.set(call.id);
    this.send('confirm', this.api.confirmCall(this.room().code, call.id), () => this.confirmed.set(null));
  }

  protected result(call: ResolvedCall): string {
    const verdict = call.accepted ? 'accepted' : 'rejected';
    return `${call.player}'s ${call.kind.toLowerCase()} call was ${verdict}.`;
  }

  private changes(before: RoomSnapshot, after: RoomSnapshot): string {
    const news: string[] = [];
    if (before.state === 'ROUND_OVER' && after.state !== 'ROUND_OVER') {
      news.push('A new round has started.');
    } else {
      const missing = (from: RoomSnapshot, other: RoomSnapshot) =>
        from.drawn.filter((song) => !other.drawn.some((match) => match.id === song.id));
      news.push(...missing(after, before).map((song) => `New song: ${song.title}.`));
      news.push(...missing(before, after).map((song) => `${song.title} is no longer drawn.`));
    }
    if (after.lastCall && after.lastCall.id !== before.lastCall?.id) {
      news.push(this.result(after.lastCall));
    }
    if (after.state === 'ROUND_OVER' && before.state !== 'ROUND_OVER') {
      news.push('The round is over.');
    }
    if (after.call && after.call.id !== before.call?.id) {
      news.push(`Checking ${after.call.player}'s ${after.call.kind.toLowerCase()} call.`);
    }
    return news.join(' ');
  }

  private send(action: Action, request: Observable<RoomSnapshot>, refused: () => void, sent?: () => void): void {
    this.failure.set(null);
    request.subscribe({
      next: () => sent?.(),
      error: (error: unknown) => {
        refused();
        this.failure.set({ action, message: errorMessage(error) });
      },
    });
  }
}
