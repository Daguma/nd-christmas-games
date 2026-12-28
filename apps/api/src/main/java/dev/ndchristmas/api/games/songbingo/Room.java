package dev.ndchristmas.api.games.songbingo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** One Song Bingo room. Every access is synchronized: phones act on it at the same time. */
class Room {

    static final int MAX_NAME_LENGTH = 20;

    /** {@code token} is secret: it goes only into the participant's own cookie. */
    record Participant(String token, String name, boolean host) {
    }

    private final String code;
    private final List<Participant> participants = new ArrayList<>();

    Room(String code, String hostName) {
        this.code = code;
        participants.add(new Participant(newToken(), validName(hostName), true));
    }

    String code() {
        return code;
    }

    synchronized Participant join(String requestedName) {
        String name = validName(requestedName);
        if (participants.stream().anyMatch(p -> p.name().equalsIgnoreCase(name))) {
            throw RoomException.nameTaken();
        }
        Participant participant = new Participant(newToken(), name, false);
        participants.add(participant);
        return participant;
    }

    synchronized Optional<Participant> participant(String token) {
        return participants.stream().filter(p -> p.token().equals(token)).findFirst();
    }

    synchronized List<Participant> participants() {
        return List.copyOf(participants);
    }

    private static String validName(String name) {
        String stripped = name == null ? "" : name.strip();
        if (stripped.isEmpty()) {
            throw RoomException.nameRequired();
        }
        if (stripped.length() > MAX_NAME_LENGTH) {
            throw RoomException.nameTooLong(MAX_NAME_LENGTH);
        }
        return stripped;
    }

    private static String newToken() {
        return UUID.randomUUID().toString();
    }
}
