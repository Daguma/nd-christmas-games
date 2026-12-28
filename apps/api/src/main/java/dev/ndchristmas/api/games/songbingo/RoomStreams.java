package dev.ndchristmas.api.games.songbingo;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Live connections of each room. Every change is pushed as a full snapshot, so a phone that
 * reconnects needs no history. Snapshots of one room are queued under its channel's lock, so an
 * older one can never arrive after a newer one; the writing itself happens elsewhere, one writer
 * per phone, and a slow phone only misses the snapshots that newer ones replaced.
 */
@Component
class RoomStreams {

    /** Room for a second tab and for a connection not yet known to be dead. */
    static final int MAX_STREAMS = 3;

    /** One stream and what is waiting to be written to it. */
    private static class Subscriber {

        private final Room room;
        private final List<Subscriber> channel;
        private final Room.Participant participant;
        private final SseEmitter emitter;
        private SseEmitter.SseEventBuilder snapshot;
        private SseEmitter.SseEventBuilder farewell;
        private boolean heartbeat;
        private boolean ending;
        private boolean writing;

        Subscriber(Room room, List<Subscriber> channel, Room.Participant participant, SseEmitter emitter) {
            this.room = room;
            this.channel = channel;
            this.participant = participant;
            this.emitter = emitter;
        }
    }

    private final Map<String, List<Subscriber>> channels = new ConcurrentHashMap<>();
    private final SseDispatcher dispatcher;
    private volatile boolean shutDown;

    RoomStreams(SseDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    SseEmitter subscribe(Room room, Room.Participant participant) {
        // No timeout: the stream lives as long as the phone stays connected.
        SseEmitter emitter = new SseEmitter(0L);
        subscribe(room, participant, emitter);
        return emitter;
    }

    void subscribe(Room room, Room.Participant participant, SseEmitter emitter) {
        List<Subscriber> channel = channels.computeIfAbsent(room.code(), code -> new ArrayList<>());
        Subscriber subscriber = new Subscriber(room, channel, participant, emitter);
        Runnable forget = () -> forget(subscriber);
        emitter.onCompletion(forget);
        emitter.onTimeout(forget);
        emitter.onError(error -> forget.run());
        List<Subscriber> due = new ArrayList<>();
        synchronized (channel) {
            if (shutDown || room.isClosed()) {
                channels.remove(room.code(), channel);
                end(subscriber, null, due);
            } else {
                channel.add(subscriber);
                List<Subscriber> own = channel.stream().filter(s -> s.participant.equals(participant)).toList();
                if (own.size() > MAX_STREAMS) {
                    channel.remove(own.getFirst());
                    end(own.getFirst(), null, due);
                }
                if (room.connected(participant)) {
                    channel.forEach(each -> offerSnapshot(each, due));
                } else {
                    offerSnapshot(subscriber, due);
                }
            }
        }
        write(due);
    }

    void publish(Room room) {
        List<Subscriber> channel = channels.get(room.code());
        if (channel == null) {
            return;
        }
        List<Subscriber> due = new ArrayList<>();
        synchronized (channel) {
            channel.forEach(subscriber -> offerSnapshot(subscriber, due));
        }
        write(due);
    }

    /** Tells everyone that the room is gone and closes their streams. */
    void close(Room room) {
        List<Subscriber> channel = channels.remove(room.code());
        if (channel == null) {
            return;
        }
        List<Subscriber> due = new ArrayList<>();
        synchronized (channel) {
            channel.forEach(subscriber -> end(subscriber,
                SseEmitter.event().name("closed").data(Map.of("reason", "host-gone")), due));
            channel.clear();
        }
        write(due);
    }

    /**
     * Reveals phones that silently went away. A named event rather than a comment, so that the
     * page can tell a silent connection from a quiet room.
     */
    @Scheduled(fixedRateString = "${song-bingo.heartbeat:5s}", initialDelayString = "${song-bingo.heartbeat:5s}")
    void heartbeat() {
        channels.forEach((code, channel) -> {
            List<Subscriber> due = new ArrayList<>();
            synchronized (channel) {
                channel.forEach(subscriber -> offer(subscriber, due, () -> subscriber.heartbeat = true));
            }
            write(due);
        });
    }

    /** Open streams would otherwise hold up a graceful shutdown. */
    @EventListener(ContextClosedEvent.class)
    void closeAll() {
        shutDown = true;
        channels.values().forEach(channel -> {
            List<Subscriber> due = new ArrayList<>();
            synchronized (channel) {
                channel.forEach(subscriber -> end(subscriber, null, due));
                channel.clear();
            }
            write(due);
        });
        channels.clear();
    }

    /** A stream closed or a write to it failed. Safe to repeat. */
    private void forget(Subscriber subscriber) {
        List<Subscriber> channel = subscriber.channel;
        Room room = subscriber.room;
        List<Subscriber> due = new ArrayList<>();
        synchronized (channel) {
            boolean last = channel.remove(subscriber)
                && channel.stream().noneMatch(s -> s.participant.equals(subscriber.participant));
            if (last && room.disconnected(subscriber.participant)) {
                channel.forEach(each -> offerSnapshot(each, due));
            }
        }
        write(due);
    }

    private static void offerSnapshot(Subscriber subscriber, List<Subscriber> due) {
        SseEmitter.SseEventBuilder snapshot =
            SseEmitter.event().name("snapshot").data(RoomView.of(subscriber.room, subscriber.participant));
        offer(subscriber, due, () -> subscriber.snapshot = snapshot);
    }

    private static void end(Subscriber subscriber, SseEmitter.SseEventBuilder farewell, List<Subscriber> due) {
        offer(subscriber, due, () -> {
            subscriber.snapshot = null;
            subscriber.heartbeat = false;
            subscriber.farewell = farewell;
            subscriber.ending = true;
        });
    }

    /** Adds to {@code due} the subscribers that need a writer started. */
    private static void offer(Subscriber subscriber, List<Subscriber> due, Runnable change) {
        synchronized (subscriber) {
            change.run();
            if (!subscriber.writing) {
                subscriber.writing = true;
                due.add(subscriber);
            }
        }
    }

    /** Never called while holding a lock. */
    private void write(List<Subscriber> due) {
        due.forEach(subscriber -> dispatcher.dispatch(() -> drain(subscriber)));
    }

    /**
     * Writes until nothing is waiting. Closing happens here too: completing an emitter waits for
     * a write in progress.
     */
    private void drain(Subscriber subscriber) {
        while (true) {
            SseEmitter.SseEventBuilder event;
            boolean complete = false;
            synchronized (subscriber) {
                if (subscriber.snapshot != null) {
                    event = subscriber.snapshot;
                    subscriber.snapshot = null;
                } else if (subscriber.heartbeat) {
                    // EventSource drops an event without data.
                    event = SseEmitter.event().name("heartbeat").data("{}");
                    subscriber.heartbeat = false;
                } else if (subscriber.farewell != null) {
                    event = subscriber.farewell;
                    subscriber.farewell = null;
                } else if (subscriber.ending) {
                    event = null;
                    complete = true;
                } else {
                    subscriber.writing = false;
                    return;
                }
            }
            if (complete) {
                subscriber.emitter.complete();
                // Still marked as writing, so nothing is ever written to it again.
                return;
            }
            try {
                subscriber.emitter.send(event);
            } catch (IOException | RuntimeException gone) {
                forget(subscriber);
                return;
            }
        }
    }
}
