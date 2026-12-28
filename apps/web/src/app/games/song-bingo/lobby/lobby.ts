import { PlatformLocation } from '@angular/common';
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
import { RoomSnapshot } from '../song-bingo.models';
import { differentSongs } from './song-list';

const MIN_SONGS = 20;
/** Names that mean "this same device", useless on any other. */
const LOCAL_HOST = /^(localhost|.+\.localhost|127(\.\d+){3}|\[::1\]|::1|0\.0\.0\.0)$/;

type Action = 'songs' | 'referee' | 'start';

/**
 * The room before a game: who is in, and for the host the song list, the referee and the start.
 * Action responses are ignored: what changed arrives through the event stream.
 */
@Component({
  selector: 'xg-song-bingo-lobby',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <h2 #heading tabindex="-1" class="mb-4 text-card-title font-bold">
      Room code: <span class="break-all tracking-widest select-all">{{ room().code }}</span>
    </h2>

    @if (setup()) {
      @if (link(); as invitation) {
        <p class="mb-1">Invite your family with this link:</p>
        <p class="mb-4 break-all rounded-lg border-2 border-border bg-surface px-3 py-2 select-all" data-testid="invitation-link">
          {{ invitation }}
        </p>
      } @else {
        <!-- The host's seat belongs to this address, so the room has to be created again. -->
        <p class="mb-4 border-l-4 border-accent pl-3 font-bold" data-testid="local-address">
          Phones cannot open a localhost link. Open the game with this computer's network address (for example
          http://192.168.1.20:4200) and create the room again there.
        </p>
      }
    }

    <p class="mb-2">People in the room:</p>
    <ul class="mb-4 list-disc pl-6" aria-label="People in the room">
      @for (participant of room().participants; track participant.name) {
        <li class="break-words">
          {{ participant.name }}{{ participant.host ? ' (host)' : '' }}{{
            participant.name === room().you.name && !participant.host ? ' (you)' : ''
          }}{{ participant.name === room().referee ? ' (referee)' : '' }}
        </li>
      }
    </ul>
    <p role="status" class="mb-4 break-words font-bold" data-testid="referee">
      {{ room().referee ? 'Referee: ' + room().referee : 'No referee yet.' }}
    </p>

    @if (room().state !== 'LOBBY') {
      <p>The game has started.</p>
    } @else if (setup()) {
      <form novalidate class="mb-4 rounded-2xl border-2 border-border bg-surface px-5 py-4" (submit)="appoint($event)">
        <label for="referee" class="mb-1 block font-bold">Referee</label>
        <p id="referee-hint" class="mb-2 text-footer">
          The referee calls the songs and has no card. It cannot be you, the host.
        </p>
        <select
          #refereeSelect
          id="referee"
          class="min-h-11 w-full rounded-lg border-2 border-text bg-bg px-3"
          aria-describedby="referee-hint"
          (change)="picked.set(refereeSelect.value)"
        >
          <option value="" [selected]="!choice()">Choose someone</option>
          @for (name of candidates(); track name) {
            <option [value]="name" [selected]="name === choice()">{{ name }}</option>
          }
        </select>
        @if (failure()?.action === 'referee') {
          <p class="mt-3 border-l-4 border-accent pl-3 font-bold" role="alert">{{ failure()?.message }}</p>
        }
        <button type="submit" class="mt-3 min-h-11 w-full rounded-lg border-2 border-text px-4 py-2 font-bold" [attr.aria-disabled]="busy()">
          Set referee
        </button>
      </form>

      <form novalidate class="mb-4 rounded-2xl border-2 border-border bg-surface px-5 py-4" (submit)="save($event)">
        <label for="songs" class="mb-1 block font-bold">Song list, one title per line</label>
        <textarea
          #songsInput
          id="songs"
          rows="10"
          class="w-full rounded-lg border-2 border-text bg-bg px-3 py-2"
          spellcheck="false"
          aria-describedby="songs-count"
          [value]="text()"
          (input)="draft.set(songsInput.value)"
        ></textarea>
        <p id="songs-count" class="mt-1">{{ countText() }}</p>
        <p class="sr-only" role="status">{{ enough() ? 'The list has enough songs.' : '' }}</p>
        <p class="mt-1 font-bold" role="status" data-testid="save-state">{{ saveState() }}</p>
        @if (failure()?.action === 'songs') {
          <p class="mt-3 border-l-4 border-accent pl-3 font-bold" role="alert">{{ failure()?.message }}</p>
        }
        <button type="submit" class="mt-3 min-h-11 w-full rounded-lg border-2 border-text px-4 py-2 font-bold" [attr.aria-disabled]="busy()">
          Save list
        </button>
      </form>

      @if (failure()?.action === 'start') {
        <p class="mb-3 border-l-4 border-accent pl-3 font-bold" role="alert">{{ failure()?.message }}</p>
      }
      <button type="button" class="min-h-11 w-full rounded-lg bg-accent px-4 py-2 font-bold text-on-accent" [attr.aria-disabled]="busy()" (click)="start()">
        Start game
      </button>
    } @else {
      <p>Waiting for the host to start the game.</p>
    }
  `,
})
export class Lobby {
  private readonly api = inject(SongBingoApi);
  private readonly location = inject(PlatformLocation);

  readonly room = input.required<RoomSnapshot>();

  protected readonly setup = computed(() => this.room().you.host && this.room().state === 'LOBBY');
  /** `null` when the page's own address would not work on another device. */
  protected readonly link = computed(() => {
    const { protocol, hostname, port } = this.location;
    if (LOCAL_HOST.test(hostname)) {
      return null;
    }
    const origin = `${protocol}//${hostname}${port ? `:${port}` : ''}`;
    return `${origin}/games/christmas-song-bingo?code=${this.room().code}`;
  });

  /** What the host typed; snapshots never overwrite it. Until then the saved list shows. */
  protected readonly draft = signal<string | null>(null);
  private readonly saved = computed(() => (this.room().songs ?? []).join('\n'));
  protected readonly text = computed(() => this.draft() ?? this.saved());
  private readonly different = computed(() => differentSongs(this.text().split('\n')));
  private readonly unsaved = computed(() => this.different().join('\n') !== this.saved());
  protected readonly enough = computed(() => this.different().length >= MIN_SONGS);
  protected readonly countText = computed(() => {
    const count = this.different().length;
    const counted = `${count} different ${count === 1 ? 'song' : 'songs'}.`;
    return count < MIN_SONGS ? `${counted} ${MIN_SONGS - count} more needed.` : counted;
  });
  protected readonly saveState = computed(() => {
    if (this.unsaved()) {
      return 'You have unsaved changes.';
    }
    return this.saved() ? 'List saved.' : '';
  });

  protected readonly candidates = computed(() =>
    this.room()
      .participants.filter((participant) => !participant.host)
      .map((participant) => participant.name),
  );
  protected readonly picked = signal<string | null>(null);
  protected readonly choice = computed(() => this.picked() ?? this.room().referee ?? '');

  protected readonly busy = signal(false);
  /** A refusal stays until something that could have caused it changes. */
  protected readonly failure = linkedSignal<string, { action: Action; message: string } | null>({
    source: () =>
      JSON.stringify([this.text(), this.saved(), this.room().referee, this.choice(), this.candidates()]),
    computation: () => null,
  });

  private readonly heading = viewChild.required<ElementRef<HTMLHeadingElement>>('heading');

  constructor() {
    // The form that was in use is gone: without this, focus falls back to the top of the page.
    afterNextRender(() => this.heading().nativeElement.focus());
  }

  protected appoint(event: Event): void {
    event.preventDefault();
    if (!this.choice()) {
      this.failure.set({ action: 'referee', message: 'Choose someone first.' });
    } else {
      this.send('referee', this.api.appointReferee(this.room().code, this.choice()));
    }
  }

  protected save(event: Event): void {
    event.preventDefault();
    // Blank and repeated lines go as typed: the server is the one that drops them.
    this.send('songs', this.api.saveSongs(this.room().code, this.text().split('\n')));
  }

  protected start(): void {
    // The server would start with the saved list, not with what is on screen.
    if (this.unsaved()) {
      this.failure.set({ action: 'start', message: 'Save your song list first.' });
    } else {
      this.send('start', this.api.startGame(this.room().code));
    }
  }

  private send(action: Action, request: Observable<RoomSnapshot>): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.failure.set(null);
    request.subscribe({
      next: () => this.busy.set(false),
      error: (error: unknown) => {
        this.busy.set(false);
        this.failure.set({ action, message: errorMessage(error) });
      },
    });
  }
}
