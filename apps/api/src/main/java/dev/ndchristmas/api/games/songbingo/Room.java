package dev.ndchristmas.api.games.songbingo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** One Song Bingo room. Every access is synchronized: phones act on it at the same time. */
class Room {

    static final int MAX_NAME_LENGTH = 20;
    static final int MAX_TITLE_LENGTH = 100;
    static final int MAX_SONGS = 500;

    /** {@code token} is secret: it goes only into the participant's own cookie. */
    record Participant(String token, String name, boolean host) {
    }

    static final int MIN_SONGS = 20;
    static final int MIN_PLAYERS = 3;

    enum State {
        LOBBY, ROUND
    }

    /** {@code id} is the song's place in the list, which cannot change while the game runs. */
    record Song(int id, String title) {
    }

    private final String code;
    private final List<Participant> participants = new ArrayList<>();
    private List<String> songs = List.of();
    private Participant referee;
    private State state = State.LOBBY;
    /** Card of each player by token; the referee has none. */
    private Map<String, List<Song>> cards = Map.of();
    /** Songs recorded in this round, oldest first. */
    private final List<Song> drawn = new ArrayList<>();

    Room(String code, String hostName) {
        this.code = code;
        participants.add(new Participant(newToken(), validName(hostName), true));
    }

    String code() {
        return code;
    }

    synchronized Participant join(String requestedName) {
        if (state != State.LOBBY) {
            throw RoomException.gameStarted();
        }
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
        requireLobby();
        if (titles == null) {
            throw RoomException.songsRequired();
        }
        Set<String> seen = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        List<String> cleaned = new ArrayList<>();
        for (String title : titles) {
            String stripped = TypedText.clean(title);
            String compared = TypedText.comparable(title);
            if (stripped.length() > MAX_TITLE_LENGTH) {
                throw RoomException.titleTooLong(MAX_TITLE_LENGTH);
            }
            if (!compared.isEmpty() && seen.add(compared)) {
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
        requireLobby();
        Participant appointed = named(validName(requestedName)).orElseThrow(RoomException::participantNotFound);
        if (appointed.host()) {
            throw RoomException.hostCannotReferee();
        }
        referee = appointed;
    }

    synchronized Optional<Participant> referee() {
        return Optional.ofNullable(referee);
    }

    /** Deals every player a card, or changes nothing when the game cannot start yet. */
    synchronized void start(CardGenerator generator) {
        requireLobby();
        if (songs.isEmpty()) {
            throw RoomException.songsMissing();
        }
        if (songs.size() < MIN_SONGS) {
            throw RoomException.notEnoughSongs(MIN_SONGS);
        }
        if (referee == null) {
            throw RoomException.refereeRequired();
        }
        List<Participant> players = participants.stream().filter(p -> !p.equals(referee)).toList();
        if (players.size() < MIN_PLAYERS) {
            throw RoomException.notEnoughPlayers(MIN_PLAYERS);
        }
        List<List<Song>> dealt = generator.generate(numberedSongs(), players.size());
        cards = IntStream.range(0, players.size())
            .boxed()
            .collect(Collectors.toUnmodifiableMap(i -> players.get(i).token(), dealt::get));
        state = State.ROUND;
    }

    synchronized void draw(Integer songId) {
        requireOpenDraw();
        if (songId == null) {
            throw RoomException.songRequired();
        }
        if (songId < 0 || songId >= songs.size()) {
            throw RoomException.songNotFound();
        }
        Song song = new Song(songId, songs.get(songId));
        if (drawn.contains(song)) {
            throw RoomException.alreadyDrawn();
        }
        drawn.add(song);
    }

    synchronized void undoLastDraw() {
        requireOpenDraw();
        if (drawn.isEmpty()) {
            throw RoomException.nothingDrawn();
        }
        drawn.removeLast();
    }

    synchronized List<Song> drawn() {
        return List.copyOf(drawn);
    }

    /** The list with the ids that cards and draws use. */
    synchronized List<Song> numberedSongs() {
        return IntStream.range(0, songs.size()).mapToObj(i -> new Song(i, songs.get(i))).toList();
    }

    synchronized State state() {
        return state;
    }

    synchronized Optional<List<Song>> card(Participant participant) {
        return Optional.ofNullable(cards.get(participant.token()));
    }

    private void requireLobby() {
        if (state != State.LOBBY) {
            throw RoomException.gameRunning();
        }
    }

    /**
     * The one gate for changing the drawn songs, recording and undoing alike. A pending call must
     * also close it (AC37), with its own reason.
     */
    private void requireOpenDraw() {
        if (state != State.ROUND) {
            throw RoomException.noRound();
        }
    }

    private Optional<Participant> named(String name) {
        String wanted = TypedText.comparable(name);
        return participants.stream()
            .filter(p -> TypedText.comparable(p.name()).equalsIgnoreCase(wanted))
            .findFirst();
    }

    private static String validName(String name) {
        String stripped = TypedText.clean(name);
        if (TypedText.comparable(name).isEmpty()) {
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
