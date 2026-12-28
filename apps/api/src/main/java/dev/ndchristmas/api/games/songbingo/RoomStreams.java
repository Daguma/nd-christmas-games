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
 * reconnects needs no history. Sends of one room are serialized: an older snapshot can never
 * arrive after a newer one.
 */
@Component
class RoomStreams {

    private record Subscriber(Room.Participant participant, SseEmitter emitter) {
    }

    private final Map<String, List<Subscriber>> channels = new ConcurrentHashMap<>();

    SseEmitter subscribe(Room room, Room.Participant participant) {
        // No timeout: the stream lives as long as the phone stays connected.
        SseEmitter emitter = new SseEmitter(0L);
        subscribe(room, participant, emitter);
        return emitter;
    }

    void subscribe(Room room, Room.Participant participant, SseEmitter emitter) {
        List<Subscriber> channel = channels.computeIfAbsent(room.code(), code -> new ArrayList<>());
        Subscriber subscriber = new Subscriber(participant, emitter);
        Runnable forget = () -> {
            synchronized (channel) {
                channel.remove(subscriber);
            }
        };
        emitter.onCompletion(forget);
        emitter.onTimeout(forget);
        emitter.onError(error -> forget.run());
        synchronized (channel) {
            channel.add(subscriber);
            send(channel, subscriber, snapshot(room, participant));
        }
    }

    void publish(Room room) {
        List<Subscriber> channel = channels.get(room.code());
        if (channel == null) {
            return;
        }
        synchronized (channel) {
            for (Subscriber subscriber : List.copyOf(channel)) {
                send(channel, subscriber, snapshot(room, subscriber.participant()));
            }
        }
    }

    /** A comment line: invisible to the page, but it reveals phones that silently went away. */
    @Scheduled(fixedRate = 5_000)
    void heartbeat() {
        for (List<Subscriber> channel : channels.values()) {
            synchronized (channel) {
                for (Subscriber subscriber : List.copyOf(channel)) {
                    send(channel, subscriber, SseEmitter.event().comment("heartbeat"));
                }
            }
        }
    }

    /** Open streams would otherwise hold up a graceful shutdown. */
    @EventListener(ContextClosedEvent.class)
    void closeAll() {
        for (List<Subscriber> channel : channels.values()) {
            synchronized (channel) {
                List.copyOf(channel).forEach(subscriber -> subscriber.emitter().complete());
                channel.clear();
            }
        }
    }

    private static SseEmitter.SseEventBuilder snapshot(Room room, Room.Participant participant) {
        return SseEmitter.event().name("snapshot").data(RoomView.of(room, participant));
    }

    private static void send(List<Subscriber> channel, Subscriber subscriber, SseEmitter.SseEventBuilder event) {
        try {
            subscriber.emitter().send(event);
        } catch (IOException | IllegalStateException gone) {
            channel.remove(subscriber);
        }
    }
}
