import { ChangeDetectionStrategy, Component, ElementRef, afterNextRender, input, viewChild } from '@angular/core';
import { RoomSnapshot } from '../song-bingo.models';

/** For someone in the room during a game who has no card and is not the referee. */
@Component({
  selector: 'xg-song-bingo-waiting-screen',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <h2 #heading tabindex="-1" class="mb-3 text-card-title font-bold">Waiting to stand in</h2>
    <p>
      {{
        room().refereeAway
          ? 'Ask the host to appoint you as the new referee.'
          : 'The game has started and you are not playing in it. If the referee disconnects, the host can appoint you to stand in.'
      }}
    </p>
  `,
})
export class WaitingScreen {
  readonly room = input.required<RoomSnapshot>();

  private readonly heading = viewChild.required<ElementRef<HTMLHeadingElement>>('heading');

  constructor() {
    // The form that was in use is gone: without this, focus falls back to the top of the page.
    afterNextRender(() => this.heading().nativeElement.focus());
  }
}
