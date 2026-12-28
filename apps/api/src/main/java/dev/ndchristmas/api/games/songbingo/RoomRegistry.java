package dev.ndchristmas.api.games.songbingo;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.random.RandomGenerator;

import org.springframework.stereotype.Component;

/** In-memory rooms by code. */
@Component
class RoomRegistry {

    /** No look-alikes (0/O, 1/I), so a code can be read aloud and typed without doubts. */
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    /** Only protects the server: a room nobody hosts expires within a minute. */
    static final int MAX_ROOMS = 100;

    private final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private final RandomGenerator random = new SecureRandom();

    private final DelayedTasks tasks;
    private final RoomStreams streams;

    RoomRegistry(DelayedTasks tasks, RoomStreams streams) {
        this.tasks = tasks;
        this.streams = streams;
    }

    synchronized Room create(String hostName) {
        if (rooms.size() >= MAX_ROOMS) {
            throw RoomException.tooManyRooms();
        }
        String code = newCode();
        while (rooms.containsKey(code)) {
            code = newCode();
        }
        Room room = new Room(code, hostName, tasks, this::changed);
        rooms.put(code, room);
        return room;
    }

    Room find(String code) {
        Room room = rooms.get(code.toUpperCase(Locale.ROOT));
        if (room == null) {
            throw RoomException.roomNotFound();
        }
        return room;
    }

    /** A dissolved room frees its code before its phones are told. */
    private void changed(Room room) {
        if (room.isClosed()) {
            rooms.remove(room.code(), room);
            streams.close(room);
        } else {
            streams.publish(room);
        }
    }

    private String newCode() {
        StringBuilder code = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
