import { TestBed } from '@angular/core/testing';
import { EVENT_SOURCE_FACTORY } from './event-source';
import { SongBingoStore } from './song-bingo.store';
import { FakeEventSource, snapshot } from './testing';

describe('SongBingoStore', () => {
  let sources: FakeEventSource[];
  let store: SongBingoStore;

  beforeEach(() => {
    vi.useFakeTimers();
    sessionStorage.clear();
    sources = [];
    TestBed.configureTestingModule({
      providers: [
        {
          provide: EVENT_SOURCE_FACTORY,
          useValue: (url: string) => {
            const source = new FakeEventSource(url);
            sources.push(source);
            return source;
          },
        },
      ],
    });
    store = TestBed.inject(SongBingoStore);
  });

  afterEach(() => vi.useRealTimers());

  const last = () => sources[sources.length - 1];

  it('keeps the latest snapshot of the stream and remembers the room', () => {
    store.enter(snapshot());

    expect(last().url).toBe('/api/song-bingo/rooms/ABC234/events');
    expect(store.connection()).toBe('connecting');
    last().emit('open');
    last().emit('snapshot', snapshot({ participants: [{ name: 'Ana', host: true }, { name: 'Luis', host: false }] }));

    expect(store.connection()).toBe('open');
    expect(store.snapshot()?.participants.map((p) => p.name)).toEqual(['Ana', 'Luis']);
    expect(sessionStorage.getItem('song-bingo.room')).toBe('ABC234');
  });

  it('reports a lost connection until the browser gets it back', () => {
    store.enter(snapshot());
    last().fail();
    expect(store.connection()).toBe('reconnecting');

    last().emit('snapshot', snapshot());

    expect(store.connection()).toBe('open');
    expect(sources.length).toBe(1);
  });

  it('opens a new stream when heartbeats stop arriving', () => {
    store.enter(snapshot());
    last().emit('snapshot', snapshot());
    vi.advanceTimersByTime(10_000);
    last().emit('heartbeat', {});
    vi.advanceTimersByTime(10_000);
    expect(sources.length).toBe(1);

    vi.advanceTimersByTime(2_000);

    expect(sources.length).toBe(2);
    expect(sources[0].readyState).toBe(2);
    expect(store.connection()).toBe('reconnecting');
    // Whatever the old stream still delivers is ignored.
    sources[0].emit('closed', { reason: 'host-gone' });
    expect(store.snapshot()).not.toBeNull();
  });

  it('forgets everything when the room is closed', () => {
    store.enter(snapshot());

    last().emit('closed', { reason: 'host-gone' });

    expect(store.snapshot()).toBeNull();
    expect(store.roomCode()).toBeNull();
    expect(store.connection()).toBe('idle');
    expect(store.notice()).toContain('the room was closed');
    expect(last().readyState).toBe(2);
    expect(sessionStorage.getItem('song-bingo.room')).toBeNull();
    vi.advanceTimersByTime(60_000);
    expect(sources.length).toBe(1);
  });

  it('reconnects to the remembered room, unless an invitation names another', () => {
    sessionStorage.setItem('song-bingo.room', 'ABC234');
    store.resume('XYZ789');
    expect(sources.length).toBe(0);

    store.resume('ABC234');

    expect(last().url).toBe('/api/song-bingo/rooms/ABC234/events');
    store.resume(null);
    expect(sources.length).toBe(1);
  });

  it('gives up on a room that keeps refusing the stream', () => {
    sessionStorage.setItem('song-bingo.room', 'ABC234');
    store.resume(null);

    for (let attempt = 0; attempt < 4; attempt++) {
      last().fail(true);
      vi.advanceTimersByTime(2_000);
    }

    expect(sources.length).toBe(4);
    expect(store.roomCode()).toBeNull();
    expect(store.notice()).toContain('no longer in that room');
    expect(sessionStorage.getItem('song-bingo.room')).toBeNull();
  });
});
