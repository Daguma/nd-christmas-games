import { DestroyRef, Injectable, computed, inject, signal } from '@angular/core';
import { EVENT_SOURCE_FACTORY, EventStream } from './event-source';
import { SongBingoApi } from './song-bingo.api';
import { RoomSnapshot } from './song-bingo.models';

export type ConnectionStatus = 'idle' | 'connecting' | 'open' | 'reconnecting';

const ROOM_KEY = 'song-bingo.room';
/** The server beats every 5 s; after this long in silence the stream is taken for dead. */
const SILENCE_LIMIT_MS = 12_000;
const RETRY_DELAY_MS = 2_000;
/** Refusals in a row before giving the room up: a restarting server also refuses for a moment. */
const MAX_REFUSALS = 4;
/** `EventSource.CLOSED`: the browser will not retry by itself. */
const CLOSED = 2;

/**
 * The room this phone is in: the latest snapshot and the event stream that brings it. It outlives
 * the page, so that visiting another one does not count as leaving the game.
 */
@Injectable({ providedIn: 'root' })
export class SongBingoStore {
  private readonly api = inject(SongBingoApi);
  private readonly open = inject(EVENT_SOURCE_FACTORY);

  private readonly latest = signal<RoomSnapshot | null>(null);
  private readonly status = signal<ConnectionStatus>('idle');
  private readonly code = signal<string | null>(null);
  private readonly message = signal<string | null>(null);

  readonly snapshot = this.latest.asReadonly();
  readonly connection = this.status.asReadonly();
  /** Set from the moment the phone is in a room, before its first snapshot after a reload. */
  readonly roomCode = this.code.asReadonly();
  /** Why the last room was left without asking. */
  readonly notice = this.message.asReadonly();
  readonly reconnecting = computed(() => this.status() === 'reconnecting');

  private source: EventStream | null = null;
  private watchdog?: ReturnType<typeof setTimeout>;
  private retry?: ReturnType<typeof setTimeout>;
  private refusals = 0;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.disconnect());
  }

  /** Follows the room this phone has just created or joined. */
  enter(snapshot: RoomSnapshot): void {
    this.disconnect();
    this.latest.set(snapshot);
    this.follow(snapshot.code);
  }

  /**
   * Goes back to the room of before a reload. An invitation to another room wins over it, and
   * leaves it remembered until that one is joined.
   */
  resume(invitedCode: string | null): void {
    const current = this.code();
    if (current) {
      if (invitedCode && invitedCode !== current) {
        this.disconnect();
      }
      return;
    }
    const remembered = storage()?.getItem(ROOM_KEY);
    if (remembered && (!invitedCode || invitedCode === remembered)) {
      this.follow(remembered);
    }
  }

  /** Leaves the room on this phone and forgets it. */
  reset(notice: string | null = null): void {
    this.disconnect();
    storage()?.removeItem(ROOM_KEY);
    this.message.set(notice);
  }

  private follow(code: string): void {
    this.code.set(code);
    this.message.set(null);
    this.refusals = 0;
    storage()?.setItem(ROOM_KEY, code);
    this.status.set('connecting');
    this.connect(code);
  }

  private disconnect(): void {
    this.drop();
    clearTimeout(this.retry);
    this.code.set(null);
    this.latest.set(null);
    this.status.set('idle');
  }

  private drop(): void {
    clearTimeout(this.watchdog);
    this.source?.close();
    this.source = null;
  }

  private connect(code: string): void {
    const source = this.open(this.api.eventsUrl(code));
    this.source = source;
    // A replaced stream may still deliver what was already on its way.
    const on = (type: string, handle: (event: MessageEvent<string>) => void) =>
      source.addEventListener(type, (event) => {
        if (source === this.source) {
          handle(event);
        }
      });
    const alive = () => {
      this.status.set('open');
      this.watch(code);
    };
    on('open', alive);
    on('heartbeat', alive);
    on('snapshot', (event) => {
      this.refusals = 0;
      this.latest.set(JSON.parse(event.data) as RoomSnapshot);
      alive();
    });
    on('closed', () => this.reset('The host left, so the room was closed.'));
    on('error', () => this.failed(code));
    this.watch(code);
  }

  private watch(code: string): void {
    clearTimeout(this.watchdog);
    this.watchdog = setTimeout(() => {
      this.drop();
      this.status.set('reconnecting');
      this.connect(code);
    }, SILENCE_LIMIT_MS);
  }

  private failed(code: string): void {
    this.status.set('reconnecting');
    if (this.source?.readyState !== CLOSED) {
      return;
    }
    this.drop();
    if (++this.refusals >= MAX_REFUSALS) {
      this.reset('You are no longer in that room. Join it again with its code.');
      return;
    }
    this.retry = setTimeout(() => this.connect(code), RETRY_DELAY_MS);
  }
}

/** Some privacy modes refuse storage; the game then only fails to survive a reload. */
function storage(): Storage | null {
  try {
    return sessionStorage;
  } catch {
    return null;
  }
}
