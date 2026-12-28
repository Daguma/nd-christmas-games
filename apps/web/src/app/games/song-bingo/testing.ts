import { RoomSnapshot } from './song-bingo.models';
import { EventStream } from './event-source';

/** A stand-in for `EventSource` that tests drive by hand. */
export class FakeEventSource implements EventStream {
  readyState = 0;
  private readonly listeners = new Map<string, ((event: MessageEvent<string>) => void)[]>();

  constructor(readonly url: string) {}

  addEventListener(type: string, listener: (event: MessageEvent<string>) => void): void {
    this.listeners.set(type, [...(this.listeners.get(type) ?? []), listener]);
  }

  close(): void {
    this.readyState = 2;
  }

  emit(type: string, data?: unknown): void {
    const event = new MessageEvent<string>(type, { data: JSON.stringify(data) });
    this.listeners.get(type)?.forEach((listener) => listener(event));
  }

  /** `closed` is what a refused request does: the browser gives up instead of retrying. */
  fail(closed = false): void {
    this.readyState = closed ? 2 : 0;
    this.emit('error');
  }
}

export function snapshot(overrides: Partial<RoomSnapshot> = {}): RoomSnapshot {
  return {
    code: 'ABC234',
    you: { name: 'Ana', host: true },
    participants: [{ name: 'Ana', host: true }],
    referee: null,
    state: 'LOBBY',
    drawn: [],
    wins: [],
    scoreboard: [],
    ...overrides,
  };
}
