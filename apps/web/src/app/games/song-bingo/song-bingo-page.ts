import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { Card } from './card/card';
import { Entry } from './entry/entry';
import { Lobby } from './lobby/lobby';
import { normaliseCode } from './room-code';
import { SongBingoStore } from './song-bingo.store';

@Component({
  imports: [Card, Entry, Lobby],
  selector: 'xg-song-bingo-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <h1 class="my-page-title text-page-title font-bold">Christmas Song Bingo</h1>

    <!-- Always in the page, so that screen readers hear what appears inside. -->
    <div role="status">
      @if (store.reconnecting()) {
        <p class="mb-4 font-bold">Reconnecting…</p>
      }
    </div>

    @if (store.snapshot(); as room) {
      <!-- Only players in a game get a card. The referee's console is still to come. -->
      @if (room.card) {
        <xg-song-bingo-card [room]="room" />
      } @else {
        <xg-song-bingo-lobby [room]="room" />
      }
    } @else if (store.roomCode(); as code) {
      <p class="mb-4">Returning to room {{ code }}…</p>
      <button type="button" class="min-h-11 rounded-lg border-2 border-text px-4 py-2 font-bold" (click)="store.reset()">
        Back to start
      </button>
    } @else {
      @if (store.notice(); as notice) {
        <p class="mb-4 border-l-4 border-accent pl-3 font-bold" role="alert">{{ notice }}</p>
      }
      <xg-song-bingo-entry />
    }
  `,
})
export class SongBingoPage {
  protected readonly store = inject(SongBingoStore);

  constructor() {
    const invited = inject(ActivatedRoute).snapshot.queryParamMap.get('code');
    this.store.resume(invited ? normaliseCode(invited) : null);
  }
}
