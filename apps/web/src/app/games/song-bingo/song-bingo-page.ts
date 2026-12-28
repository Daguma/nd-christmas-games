import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  afterRenderEffect,
  inject,
  viewChild,
} from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { Card } from './card/card';
import { Entry } from './entry/entry';
import { Lobby } from './lobby/lobby';
import { RefereeAway } from './referee-away/referee-away';
import { RefereeConsole } from './referee-console/referee-console';
import { normaliseCode } from './room-code';
import { Scoreboard } from './scoreboard/scoreboard';
import { SongBingoStore } from './song-bingo.store';
import { WaitingScreen } from './waiting-screen/waiting-screen';

@Component({
  imports: [Card, Entry, Lobby, RefereeAway, RefereeConsole, Scoreboard, WaitingScreen],
  selector: 'xg-song-bingo-page',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block', '(focusin)': 'focused = $event.target' },
  template: `
    <h1 tabindex="-1" class="my-page-title text-page-title font-bold">Christmas Song Bingo</h1>

    <!-- Always in the page, so that screen readers hear what appears inside. -->
    <div role="status">
      @if (store.reconnecting()) {
        <p class="mb-4 font-bold">Reconnecting…</p>
      }
    </div>

    @if (store.snapshot(); as room) {
      <xg-song-bingo-referee-away [room]="room" />
      <!-- Once a round is over the result comes first; until then what there is to play. -->
      @if (room.state === 'ROUND_OVER') {
        <xg-song-bingo-scoreboard class="mb-4" [room]="room" />
      }
      <!-- In a game only players get a card, and only the referee gets the numbered song list. -->
      @if (room.card) {
        <xg-song-bingo-card [room]="room" />
      } @else if (room.songList) {
        <xg-song-bingo-referee-console [room]="room" />
      } @else if (room.state !== 'LOBBY' && room.referee !== room.you.name) {
        <xg-song-bingo-waiting-screen [room]="room" />
      } @else {
        <xg-song-bingo-lobby [room]="room" />
      }
      @if (room.state === 'ROUND' || room.state === 'CHECKING') {
        <xg-song-bingo-scoreboard class="mt-6" [room]="room" />
      }
    } @else if (store.roomCode(); as code) {
      <p class="mb-4">Returning to room {{ code }}…</p>
      <button type="button" class="min-h-11 rounded-lg border-2 border-text px-4 py-2 font-bold" (click)="store.reset()">
        Back to start
      </button>
    } @else {
      @if (store.notice(); as notice) {
        <p #noticeText tabindex="-1" class="mb-4 border-l-4 border-accent pl-3 font-bold" role="alert">
          {{ notice }}
        </p>
      }
      <xg-song-bingo-entry />
    }
  `,
})
export class SongBingoPage {
  protected readonly store = inject(SongBingoStore);

  /** The last element of the page that had the focus. */
  protected focused: EventTarget | null = null;
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  private readonly notice = viewChild<ElementRef<HTMLElement>>('noticeText');

  constructor() {
    // The room is gone from under the person: take them to the reason, above the start screen.
    afterRenderEffect(() => this.notice()?.nativeElement.focus());
    const invited = inject(ActivatedRoute).snapshot.queryParamMap.get('code');
    this.store.resume(invited ? normaliseCode(invited) : null);
    afterRenderEffect(() => {
      this.store.snapshot();
      // A control that a snapshot took away would leave the focus at the top of the document.
      if (this.focused instanceof Node && !this.focused.isConnected && document.activeElement === document.body) {
        const page = this.host.nativeElement;
        (page.querySelector<HTMLElement>('h2[tabindex]') ?? page.querySelector('h1'))?.focus({ preventScroll: true });
      }
    });
  }
}
