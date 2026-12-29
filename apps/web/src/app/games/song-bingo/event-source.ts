import { InjectionToken } from '@angular/core';

/** The part of the browser's `EventSource` the game uses. */
export interface EventStream {
  readonly readyState: number;
  addEventListener(type: string, listener: (event: MessageEvent<string>) => void): void;
  close(): void;
}

/** Replaced in tests, which have no server and no `EventSource`. */
export const EVENT_SOURCE_FACTORY = new InjectionToken<(url: string) => EventStream>('EVENT_SOURCE_FACTORY', {
  providedIn: 'root',
  factory: () => (url: string) => new EventSource(url),
});
