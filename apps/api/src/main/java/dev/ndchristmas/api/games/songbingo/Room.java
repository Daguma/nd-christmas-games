package dev.ndchristmas.api.games.songbingo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/** One Song Bingo room. Every access is synchronized: phones act on it at the same time. */
class Room {

    static final int MAX_NAME_LENGTH = 20;
    static final int MAX_TITLE_LENGTH = 100;
    static final int MAX_SONGS = 500;

    /** {@code token} is secret: it goes only into the participant's own cookie. */
    record Participant(String token, String name, boolean host) {
    }

    private final String code;
    private final List<Participant> participants = new ArrayList<>();
    private List<String> songs = List.of();
    private Participant referee;

    Room(String code, String hostName) {
        this.code = code;
        participants.add(new Participant(newToken(), validName(hostName), true));
    }

    String code() {
        return code;
    }

    synchronized Participant join(String requestedName) {
        String name = validName(requestedName);
        if (named(name).isPresent()) {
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

    /** Replaces the list, or leaves it untouched when the new one is over a limit. */
    synchronized void saveSongs(List<String> titles) {
        if (titles == null) {
            throw RoomException.songsRequired();
        }
        Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        List<String> cleaned = new ArrayList<>();
        for (String title : titles) {
            String stripped = title == null ? "" : title.strip();
            if (stripped.length() > MAX_TITLE_LENGTH) {
                throw RoomException.titleTooLong(MAX_TITLE_LENGTH);
            }
            if (!stripped.isEmpty() && seen.add(stripped)) {
                cleaned.add(stripped);
            }
        }
        if (cleaned.size() > MAX_SONGS) {
            throw RoomException.tooManySongs(MAX_SONGS);
        }
        songs = List.copyOf(cleaned);
    }

    synchronized List<String> songs() {
        return songs;
    }

    synchronized void appointReferee(String requestedName) {
        Participant appointed = named(validName(requestedName)).orElseThrow(RoomException::participantNotFound);
        if (appointed.host()) {
            throw RoomException.hostCannotReferee();
        }
        referee = appointed;
    }

    synchronized Optional<Participant> referee() {
        return Optional.ofNullable(referee);
    }

    private Optional<Participant> named(String name) {
        return participants.stream().filter(p -> p.name().equalsIgnoreCase(name)).findFirst();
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
