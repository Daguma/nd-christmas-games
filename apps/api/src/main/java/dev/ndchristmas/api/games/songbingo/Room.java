package dev.ndchristmas.api.games.songbingo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** One Song Bingo room. Every access is synchronized: phones act on it at the same time. */
class Room {

    static final int MAX_NAME_LENGTH = 20;
    static final int MAX_TITLE_LENGTH = 100;
    static final int MAX_SONGS = 500;
    /** The game has no player limit; this one only protects the server. */
    static final int MAX_PARTICIPANTS = 100;

    /** {@code token} is secret: it goes only into the participant's own cookie. */
    record Participant(String token, String name, boolean host) {
    }

    static final int MIN_SONGS = 20;
    static final int MIN_PLAYERS = 3;

    enum State {
        LOBBY, ROUND, CHECKING, ROUND_OVER
    }

    /**
     * {@code id} is the song's place in the list, which cannot change while the game runs, after
     * the ids used by the room's earlier games.
     */
    record Song(int id, String title) {
    }

    private final String code;
    private final List<Participant> participants = new ArrayList<>();
    private List<String> songs = List.of();
    /** Moves past the list when a game finishes, so that a late request cannot name a new song. */
    private int firstSongId;
    private Participant referee;
    private State state = State.LOBBY;
    /** Card of each player by token; the referee has none. */
    private Map<String, List<Song>> cards = Map.of();
    /** Songs recorded in this round, oldest first. */
    private final List<Song> drawn = new ArrayList<>();
    /** Ids marked by each player, by token. */
    private final Map<String, Set<Integer>> marks = new HashMap<>();
    private final CallQueue calls;
    private final Presence presence;
    /** Tokens of those playing the current game; empty in the lobby. */
    private Set<String> roster = Set.of();
    /** Tokens of the players who were away too long to go on with this round. */
    private final Set<String> out = new HashSet<>();
    /** Dissolved: the host did not come back. */
    private boolean closed;
    /** Whether a task that is running changed what the phones see. */
    private boolean dirty;
    /** Tells the room's phones about what changed without a request from any of them. */
    private final Consumer<Room> changed;
    /** Prizes confirmed in this game, oldest first. */
    private final List<CallQueue.Win> wins = new ArrayList<>();

    Room(String code, String hostName, DelayedTasks tasks, Consumer<Room> changed) {
        this.code = code;
        this.changed = changed;
        DelayedTasks guarded = (delay, task) -> tasks.schedule(delay, () -> runTimed(task));
        this.calls = new CallQueue(guarded);
        this.presence = new Presence(guarded);
        Participant host = new Participant(newToken(), validName(hostName), true);
        participants.add(host);
        // A room whose host never listens expires like one whose host left.
        presence.await(host, Presence.HOST_GRACE, this::dissolve);
    }

    String code() {
        return code;
    }

    /**
     * A join repeated by a phone that already holds the seat of that name gets the same seat back.
     * Only the secret token proves that: a name alone never takes a seat.
     */
    synchronized Participant join(String requestedName, String token) {
        String wanted = TypedText.comparable(requestedName);
        return participant(token)
            .filter(seat -> !closed && TypedText.comparable(seat.name()).equalsIgnoreCase(wanted))
            .orElseGet(() -> join(requestedName));
    }

    /** During a game somebody can only join to stand in for a referee who is away. */
    synchronized Participant join(String requestedName) {
        if (closed) {
            throw RoomException.roomNotFound();
        }
        if (state != State.LOBBY && !isRefereeAway()) {
            throw RoomException.gameStarted();
        }
        String name = validName(requestedName);
        if (named(name).isPresent()) {
            throw RoomException.nameTaken();
        }
        if (participants.size() >= MAX_PARTICIPANTS) {
            throw RoomException.roomFull(MAX_PARTICIPANTS);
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

    /** In the lobby anyone but the host; during a game only a stand-in for an absent referee. */
    synchronized void appointReferee(String requestedName) {
        if (state != State.LOBBY && !isRefereeAway()) {
            throw RoomException.gameRunning();
        }
        Participant appointed = named(validName(requestedName)).orElseThrow(RoomException::participantNotFound);
        if (appointed.host()) {
            throw RoomException.hostCannotReferee();
        }
        if (roster.contains(appointed.token())) {
            throw RoomException.playerCannotReferee();
        }
        referee = appointed;
    }

    synchronized boolean isRefereeAway() {
        return referee != null && !presence.isConnected(referee);
    }

    /** A first stream opened. Returns whether that changes what the others see. */
    synchronized boolean connected(Participant participant) {
        boolean back = isRefereeDuringGame(participant) && !presence.isConnected(participant);
        presence.connected(participant);
        return back;
    }

    /** The last stream closed. Returns whether that changes what the others see. */
    synchronized boolean disconnected(Participant participant) {
        if (closed || !presence.isConnected(participant)) {
            return false;
        }
        presence.disconnected(participant);
        if (participant.host()) {
            presence.await(participant, Presence.HOST_GRACE, this::dissolve);
        }
        if (state == State.ROUND && cards.containsKey(participant.token())) {
            awaitPlayer(participant);
        }
        return isRefereeDuringGame(participant);
    }

    synchronized boolean isOut(Participant player) {
        return out.contains(player.token());
    }

    synchronized boolean isClosed() {
        return closed;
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
        if (players().size() < MIN_PLAYERS) {
            throw RoomException.notEnoughPlayers(MIN_PLAYERS);
        }
        roster = players().stream().map(Participant::token).collect(Collectors.toUnmodifiableSet());
        deal(generator);
    }

    /** Another round of the same game: new cards, nothing drawn or marked, both prizes back. */
    synchronized void newRound(CardGenerator generator) {
        if (state != State.ROUND_OVER) {
            throw RoomException.roundNotOver();
        }
        clearRound();
        deal(generator);
    }

    /** Ends the game, whatever its round is doing. The list and the referee stay. */
    synchronized void finish() {
        if (state == State.LOBBY) {
            throw RoomException.noGame();
        }
        clearRound();
        cards = Map.of();
        roster = Set.of();
        wins.clear();
        firstSongId += songs.size();
        state = State.LOBBY;
    }

    /** Totals of the game for everyone who is not the referee. */
    synchronized List<Scoreboard.Score> scoreboard() {
        return Scoreboard.of(players().stream().map(Participant::name).toList(), wins);
    }

    /** In a game, those it started with; in the lobby, everyone who would play the next one. */
    private List<Participant> players() {
        return participants.stream()
            .filter(p -> roster.isEmpty() ? !p.equals(referee) : roster.contains(p.token()))
            .toList();
    }

    private void clearRound() {
        drawn.clear();
        marks.clear();
        out.clear();
        presence.stopAll(Presence.PLAYER_GRACE);
        calls.newRound();
    }

    private void deal(CardGenerator generator) {
        List<Participant> players = players();
        List<List<Song>> dealt = generator.generate(numberedSongs(), players.size());
        cards = IntStream.range(0, players.size())
            .boxed()
            .collect(Collectors.toUnmodifiableMap(i -> players.get(i).token(), dealt::get));
        state = State.ROUND;
        // Whoever is away gets a card too, and as long as anyone else to come back for it.
        players.forEach(this::awaitPlayer);
    }

    private void awaitPlayer(Participant player) {
        presence.await(player, Presence.PLAYER_GRACE, () -> {
            if (state == State.ROUND) {
                out.add(player.token());
                calls.drop(player);
                dirty = true;
            }
        });
    }

    private void dissolve() {
        closed = true;
        calls.newRound();
        presence.stopAll(Presence.PLAYER_GRACE);
        dirty = true;
    }

    private boolean isRefereeDuringGame(Participant participant) {
        return state != State.LOBBY && participant.equals(referee);
    }

    synchronized void draw(Integer songId) {
        requireOpenDraw();
        if (songId == null) {
            throw RoomException.songRequired();
        }
        if (songId < firstSongId || songId >= firstSongId + songs.size()) {
            throw RoomException.songNotFound();
        }
        Song song = new Song(songId, songs.get(songId - firstSongId));
        if (drawn.contains(song)) {
            throw RoomException.alreadyDrawn();
        }
        drawn.add(song);
        calls.songDrawn(drawn);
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
        return IntStream.range(0, songs.size()).mapToObj(i -> new Song(firstSongId + i, songs.get(i))).toList();
    }

    synchronized void mark(Participant player, int songId) {
        requireOwnSong(player, songId);
        marks.computeIfAbsent(player.token(), token -> new LinkedHashSet<>()).add(songId);
        marksChanged(player);
    }

    /** Marks stay put while their owner's call is being checked. */
    synchronized void unmark(Participant player, int songId) {
        requireOwnSong(player, songId);
        if (calls.isPending(player)) {
            throw RoomException.ownCallPending();
        }
        marks.getOrDefault(player.token(), new LinkedHashSet<>()).remove(songId);
        marksChanged(player);
    }

    synchronized List<Integer> marks(Participant player) {
        return List.copyOf(marks.getOrDefault(player.token(), Set.of()));
    }

    synchronized void call(Participant player, CallQueue.Kind kind) {
        List<Song> card = requireCard(player);
        calls.call(player, kind, card, Set.copyOf(marks(player)), drawn);
    }

    synchronized void confirmCall(Integer callId) {
        if (callId == null) {
            throw RoomException.callIdRequired();
        }
        requireReferee();
        calls.confirm(callId).ifPresent(win -> {
            wins.add(win);
            if (win.kind() == CallQueue.Kind.BINGO) {
                state = State.ROUND_OVER;
            }
        });
    }

    synchronized Optional<CallQueue.Call> currentCall() {
        return calls.current();
    }

    synchronized Optional<CallQueue.Resolved> lastCall() {
        return calls.lastResolved();
    }

    /** Whether any call of this player is queued or being checked. */
    synchronized boolean isCallPending(Participant player) {
        return calls.isPending(player);
    }

    synchronized boolean isPenalised(Participant player) {
        return calls.isPenalised(player);
    }

    synchronized List<CallQueue.Win> wins() {
        return List.copyOf(wins);
    }

    synchronized State state() {
        return state == State.ROUND && !calls.isEmpty() ? State.CHECKING : state;
    }

    synchronized Optional<List<Song>> card(Participant participant) {
        return Optional.ofNullable(cards.get(participant.token()));
    }

    private void marksChanged(Participant player) {
        calls.marked(player, cards.get(player.token()), Set.copyOf(marks(player)), drawn);
    }

    /** Publishes outside the lock: snapshots are taken channel first, room second. */
    private void runTimed(Runnable task) {
        boolean publish;
        synchronized (this) {
            if (closed) {
                return;
            }
            dirty = false;
            int before = calls.lastId();
            task.run();
            publish = dirty || calls.lastId() != before;
        }
        if (publish) {
            changed.accept(this);
        }
    }

    private void requireLobby() {
        if (state != State.LOBBY) {
            throw RoomException.gameRunning();
        }
    }

    /** The one gate for changing the drawn songs, recording and undoing alike. */
    private void requireOpenDraw() {
        requireRound();
        requireReferee();
        if (!calls.isEmpty()) {
            throw RoomException.checkingCall();
        }
    }

    private void requireReferee() {
        if (isRefereeAway()) {
            throw RoomException.refereeAway();
        }
    }

    private void requireRound() {
        if (state != State.ROUND) {
            throw RoomException.noRound();
        }
    }

    private List<Song> requireCard(Participant player) {
        requireRound();
        List<Song> card = card(player).orElseThrow(RoomException::notPlayer);
        if (isOut(player)) {
            throw RoomException.outOfRound();
        }
        return card;
    }

    private void requireOwnSong(Participant player, int songId) {
        if (requireCard(player).stream().noneMatch(song -> song.id() == songId)) {
            throw RoomException.songNotOnCard();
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
