import { ChangeDetectionStrategy, Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { errorMessage } from '../messages';
import { SongBingoApi } from '../song-bingo.api';
import { RoomSnapshot } from '../song-bingo.models';

/**
 * Tells everyone that the referee is away, and lets the host appoint somebody who is not playing.
 * Always in the page during the game, so that screen readers hear what appears inside. Action
 * responses are ignored: the new referee arrives through the event stream.
 */
@Component({
  selector: 'xg-song-bingo-referee-away',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <div role="status">
      <!-- Read first on every render, so that it sees the absence it comes after. -->
      @if (returned() && room().state !== 'LOBBY') {
        <p class="sr-only">The referee is back: {{ room().referee }}.</p>
      } @else if (away()) {
        <p class="mb-3 border-l-4 border-accent pl-3 font-bold break-words">
          The referee, {{ room().referee }}, is disconnected. No song can be drawn until they return or the host
          appoints another.
        </p>
      }
    </div>

    @if (away() && room().you.host) {
      <div class="mb-4 rounded-2xl border-2 border-border bg-surface px-4 py-3">
        @if (candidates().length) {
          <form novalidate (submit)="appoint($event)">
            <label for="new-referee" class="mb-1 block font-bold">New referee</label>
            <p id="new-referee-hint" class="mb-2 text-footer">
              Only someone who is not playing. Others can join with the code
              <span class="font-bold break-all select-all">{{ room().code }}</span
              >.
            </p>
            <select
              #refereeSelect
              id="new-referee"
              class="min-h-11 w-full rounded-lg border-2 border-text bg-bg px-3"
              aria-describedby="new-referee-hint"
              (change)="picked.set(refereeSelect.value)"
            >
              <option value="" [selected]="!choice()">Choose someone</option>
              @for (name of candidates(); track name) {
                <option [value]="name" [selected]="name === choice()">{{ name }}</option>
              }
            </select>
            @if (failure(); as message) {
              <p class="mt-3 border-l-4 border-accent pl-3 font-bold" role="alert">{{ message }}</p>
            }
            <button
              type="submit"
              class="mt-3 min-h-11 w-full rounded-lg bg-accent px-4 py-2 font-bold text-on-accent"
              [attr.aria-disabled]="busy()"
            >
              Appoint referee
            </button>
          </form>
        } @else {
          <p>
            Ask someone who is not playing to join with the code
            <span class="font-bold break-all select-all">{{ room().code }}</span
            >.
          </p>
        }
      </div>
    }
  `,
})
export class RefereeAway {
  private readonly api = inject(SongBingoApi);

  readonly room = input.required<RoomSnapshot>();

  protected readonly away = computed(() => this.room().state !== 'LOBBY' && !!this.room().refereeAway);
  /** Whether a referee who was away is here now, the same one or a new one. */
  protected readonly returned = linkedSignal<boolean, boolean>({
    source: this.away,
    computation: (away, previous) => !away && !!previous?.source,
  });
  /** The scoreboard lists who is playing; they cannot stand in, nor can the host. */
  protected readonly candidates = computed(() => {
    const { participants, scoreboard, referee } = this.room();
    const playing = new Set(scoreboard.map((entry) => entry.player));
    return participants
      .filter((person) => !person.host && person.name !== referee && !playing.has(person.name))
      .map((person) => person.name);
  });
  protected readonly picked = signal('');
  protected readonly choice = computed(() => (this.candidates().includes(this.picked()) ? this.picked() : ''));
  protected readonly busy = signal(false);
  /** A refusal stays until something that could have caused it changes. */
  protected readonly failure = linkedSignal<string, string | null>({
    source: () => JSON.stringify([this.away(), this.choice(), this.candidates()]),
    computation: () => null,
  });

  protected appoint(event: Event): void {
    event.preventDefault();
    if (this.busy()) {
      return;
    }
    if (!this.choice()) {
      this.failure.set('Choose someone first.');
      return;
    }
    this.busy.set(true);
    this.failure.set(null);
    this.api.appointReferee(this.room().code, this.choice()).subscribe({
      next: () => this.busy.set(false),
      error: (error: unknown) => {
        this.busy.set(false);
        this.failure.set(errorMessage(error));
      },
    });
  }
}
