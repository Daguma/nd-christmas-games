import { ChangeDetectionStrategy, Component, ElementRef, inject, signal, viewChild } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { Observable } from 'rxjs';
import { errorMessage, reasonOf } from '../messages';
import { SongBingoApi } from '../song-bingo.api';
import { RoomSnapshot } from '../song-bingo.models';
import { SongBingoStore } from '../song-bingo.store';
import { normaliseCode } from '../room-code';

type Field = 'join-code' | 'join-name' | 'create-name';

interface Failure {
  field: Field;
  message: string;
}

/** Create a room, or join one with its code and a name. */
@Component({
  selector: 'xg-song-bingo-entry',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'block' },
  template: `
    <div class="grid gap-4 md:grid-cols-2">
      <form id="join-form" novalidate class="rounded-2xl border-2 border-border bg-surface px-5 py-4" (submit)="join($event)">
        <h2 class="mb-4 text-card-title font-bold">Join a room</h2>

        <label for="join-code" class="mb-1 block font-bold">Room code</label>
        <input
          #codeInput
          id="join-code"
          class="mb-4 min-h-11 w-full rounded-lg border-2 border-text bg-bg px-3 uppercase tracking-widest"
          autocomplete="off"
          autocapitalize="characters"
          spellcheck="false"
          required
          [value]="code()"
          [attr.aria-invalid]="invalid('join-code')"
          [attr.aria-describedby]="invalid('join-code') ? 'join-error' : null"
          (input)="typeCode(codeInput)"
        />

        <label for="join-name" class="mb-1 block font-bold">Your name</label>
        <input
          #joinNameInput
          id="join-name"
          class="min-h-11 w-full rounded-lg border-2 border-text bg-bg px-3"
          autocomplete="off"
          required
          [attr.aria-invalid]="invalid('join-name')"
          [attr.aria-describedby]="invalid('join-name') ? 'join-name-hint join-error' : 'join-name-hint'"
          (input)="joinName.set(joinNameInput.value)"
        />
        <p id="join-name-hint" class="mt-1 text-footer">Any nickname, up to 20 characters.</p>

        @if (joinFailure(); as failure) {
          <p id="join-error" class="mt-3 border-l-4 border-accent pl-3 font-bold" role="alert">{{ failure.message }}</p>
        }
        <button type="submit" class="mt-4 min-h-11 w-full rounded-lg bg-accent px-4 py-2 font-bold text-on-accent" [attr.aria-disabled]="busy()">
          Join room
        </button>
      </form>

      <form id="create-form" novalidate class="rounded-2xl border-2 border-border bg-surface px-5 py-4" (submit)="create($event)">
        <h2 class="mb-4 text-card-title font-bold">Create a room</h2>

        <label for="create-name" class="mb-1 block font-bold">Your name</label>
        <input
          #createNameInput
          id="create-name"
          class="min-h-11 w-full rounded-lg border-2 border-text bg-bg px-3"
          autocomplete="off"
          required
          [attr.aria-invalid]="invalid('create-name')"
          [attr.aria-describedby]="invalid('create-name') ? 'create-name-hint create-error' : 'create-name-hint'"
          (input)="createName.set(createNameInput.value)"
        />
        <p id="create-name-hint" class="mt-1 text-footer">You will be the host and invite the others.</p>

        @if (createFailure(); as failure) {
          <p id="create-error" class="mt-3 border-l-4 border-accent pl-3 font-bold" role="alert">{{ failure.message }}</p>
        }
        <button type="submit" class="mt-4 min-h-11 w-full rounded-lg bg-accent px-4 py-2 font-bold text-on-accent" [attr.aria-disabled]="busy()">
          Create room
        </button>
      </form>
    </div>
  `,
})
export class Entry {
  private readonly api = inject(SongBingoApi);
  private readonly store = inject(SongBingoStore);

  protected readonly code = signal(
    normaliseCode(inject(ActivatedRoute).snapshot.queryParamMap.get('code') ?? ''),
  );
  protected readonly joinName = signal('');
  protected readonly createName = signal('');
  protected readonly busy = signal(false);
  protected readonly joinFailure = signal<Failure | null>(null);
  protected readonly createFailure = signal<Failure | null>(null);

  private readonly codeInput = viewChild.required<ElementRef<HTMLInputElement>>('codeInput');
  private readonly joinNameInput = viewChild.required<ElementRef<HTMLInputElement>>('joinNameInput');
  private readonly createNameInput = viewChild.required<ElementRef<HTMLInputElement>>('createNameInput');

  protected invalid(field: Field): 'true' | null {
    return this.joinFailure()?.field === field || this.createFailure()?.field === field ? 'true' : null;
  }

  protected typeCode(input: HTMLInputElement): void {
    const code = normaliseCode(input.value);
    input.value = code;
    this.code.set(code);
  }

  protected join(event: Event): void {
    event.preventDefault();
    if (!this.code()) {
      this.fail({ field: 'join-code', message: 'Enter the room code.' });
    } else if (!this.joinName().trim()) {
      this.fail({ field: 'join-name', message: 'Choose a name.' });
    } else {
      this.send(this.api.join(this.code(), this.joinName()), 'join-name');
    }
  }

  protected create(event: Event): void {
    event.preventDefault();
    if (!this.createName().trim()) {
      this.fail({ field: 'create-name', message: 'Choose a name.' });
    } else {
      this.send(this.api.create(this.createName()), 'create-name');
    }
  }

  private send(request: Observable<RoomSnapshot>, nameField: Field): void {
    if (this.busy()) {
      return;
    }
    this.busy.set(true);
    this.joinFailure.set(null);
    this.createFailure.set(null);
    request.subscribe({
      next: (snapshot) => {
        this.busy.set(false);
        this.store.enter(snapshot);
      },
      error: (error: unknown) => {
        this.busy.set(false);
        const aboutCode = ['room-not-found', 'too-many-attempts', 'game-started'].includes(reasonOf(error) ?? '');
        this.fail({ field: aboutCode ? 'join-code' : nameField, message: errorMessage(error) });
      },
    });
  }

  private fail(failure: Failure): void {
    const creating = failure.field === 'create-name';
    this.joinFailure.set(creating ? null : failure);
    this.createFailure.set(creating ? failure : null);
    const inputs = {
      'join-code': this.codeInput,
      'join-name': this.joinNameInput,
      'create-name': this.createNameInput,
    };
    inputs[failure.field]().nativeElement.focus();
  }
}
