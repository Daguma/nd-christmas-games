import { ChangeDetectionStrategy, Component, ElementRef, afterNextRender, input, viewChild } from '@angular/core';
import { RoomSnapshot } from '../song-bingo.models';

/** Placeholder until the lobby is built (T11): the code and who is in. */
@Component({
  selector: 'xg-song-bingo-lobby',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <h2 #heading tabindex="-1" class="mb-4 text-card-title font-bold">
      Room code: <span class="break-all tracking-widest select-all">{{ room().code }}</span>
    </h2>
    <p class="mb-2">People in the room:</p>
    <ul class="list-disc pl-6" aria-label="People in the room">
      @for (participant of room().participants; track participant.name) {
        <li class="break-words">
          {{ participant.name }}{{ participant.host ? ' (host)' : '' }}{{
            participant.name === room().you.name && !participant.host ? ' (you)' : ''
          }}
        </li>
      }
    </ul>
  `,
})
export class Lobby {
  readonly room = input.required<RoomSnapshot>();

  private readonly heading = viewChild.required<ElementRef<HTMLHeadingElement>>('heading');

  constructor() {
    // The form that was in use is gone: without this, focus falls back to the top of the page.
    afterNextRender(() => this.heading().nativeElement.focus());
  }
}
