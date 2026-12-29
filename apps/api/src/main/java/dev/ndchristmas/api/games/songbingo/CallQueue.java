package dev.ndchristmas.api.games.songbingo;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * The line and bingo calls of one round, checked in the order they arrive, with their penalties
 * and prizes. It also calls for a player who leaves a complete row or card uncalled for
 * {@link #AUTO_CALL_DELAY}. Not thread safe: its room guards it, countdowns included.
 */
class CallQueue {

    private static final int ROW_SIZE = 3;
    static final Duration AUTO_CALL_DELAY = Duration.ofSeconds(5);

    enum Kind {
        LINE, BINGO
    }

    record CalledSong(int id, String title, boolean drawn) {
    }

    /**
     * The songs are those marked when the call was made; {@code valid} is the game's verdict.
     * {@code claimed} holds every complete row, or card, that the call stood for.
     */
    record Call(int id, Room.Participant caller, Kind kind, List<CalledSong> songs, boolean valid,
            List<Claim> claimed) {
    }

    /** One player's row, or card, identified by its songs. */
    record Claim(Room.Participant player, Kind kind, List<Room.Song> songs) {
    }

    /** The time a fully marked claim has been left uncalled. */
    private static class Countdown {

        private Runnable cancel;
        private boolean over;
    }

    /** {@code songs} are the ids of the row, or card, that won. */
    record Win(String player, Kind kind, List<Integer> songs) {
    }

    /** {@code songs} are the ids of the row, or card, that was claimed. */
    record Resolved(int id, String player, Kind kind, boolean accepted, List<Integer> songs) {
    }

    private final List<Call> pending = new ArrayList<>();
    private final Set<Room.Participant> penalised = new HashSet<>();
    private final Set<Kind> won = EnumSet.noneOf(Kind.class);
    /** One per fully marked claim. A task whose countdown is no longer here does nothing. */
    private final Map<Claim, Countdown> countdowns = new LinkedHashMap<>();
    /** Claims rejected in this round: the game never calls them again. */
    private final Set<Claim> rejected = new HashSet<>();
    private final DelayedTasks tasks;
    private Resolved lastResolved;
    /** Survives new rounds, so an old confirmation can never match a later call. */
    private int lastId;

    CallQueue(DelayedTasks tasks) {
        this.tasks = tasks;
    }

    /** Starts or cancels the countdowns of a player whose marks changed. */
    void marked(Room.Participant player, List<Room.Song> card, Set<Integer> marks, List<Room.Song> drawn) {
        for (Kind kind : Kind.values()) {
            for (Claim claim : claims(player, kind, card)) {
                if (!isMarked(claim, marks)) {
                    stop(claim);
                } else if (!countdowns.containsKey(claim)) {
                    countDown(claim, drawn);
                }
            }
        }
    }

    /** {@code drawn} is read when the countdown ends, not when it starts. */
    private void countDown(Claim claim, List<Room.Song> drawn) {
        Countdown countdown = new Countdown();
        countdowns.put(claim, countdown);
        countdown.cancel = tasks.schedule(AUTO_CALL_DELAY, () -> {
            if (countdowns.get(claim) == countdown) {
                countdown.over = true;
                callFor(claim.player(), claim.kind(), drawn);
            }
        });
    }

    private void callFor(Room.Participant player, Kind kind, List<Room.Song> drawn) {
        if (penalised.contains(player) || won.contains(kind) || isPending(player, kind)) {
            return;
        }
        List<Claim> due = countdowns.entrySet().stream()
            .filter(entry -> entry.getValue().over && !rejected.contains(entry.getKey()))
            .map(Map.Entry::getKey)
            .filter(claim -> claim.player().equals(player) && claim.kind() == kind)
            .toList();
        if (!due.isEmpty()) {
            add(player, kind, due, drawn);
        }
    }

    private void stop(Claim claim) {
        Countdown countdown = countdowns.remove(claim);
        if (countdown != null) {
            countdown.cancel.run();
        }
    }

    private void stopAll() {
        List.copyOf(countdowns.keySet()).forEach(this::stop);
    }

    /** Refuses, without penalty, a call that claims nothing: no row, or card, is fully marked. */
    void call(Room.Participant caller, Kind kind, List<Room.Song> card, Set<Integer> marks, List<Room.Song> drawn) {
        if (penalised.contains(caller)) {
            throw RoomException.callPenalised();
        }
        if (won.contains(kind)) {
            throw RoomException.prizeTaken();
        }
        if (isPending(caller, kind)) {
            throw RoomException.alreadyCalled();
        }
        List<Claim> complete = claims(caller, kind, card).stream().filter(claim -> isMarked(claim, marks)).toList();
        if (complete.isEmpty()) {
            throw kind == Kind.LINE ? RoomException.lineIncomplete() : RoomException.bingoIncomplete();
        }
        add(caller, kind, complete, drawn);
    }

    private void add(Room.Participant caller, Kind kind, List<Claim> claimed, List<Room.Song> drawn) {
        List<List<CalledSong>> songs = claimed.stream()
            .map(claim -> claim.songs().stream()
                .map(song -> new CalledSong(song.id(), song.title(), drawn.contains(song)))
                .toList())
            .toList();
        // With several complete rows, one that is fully drawn is enough.
        Optional<List<CalledSong>> good = songs.stream()
            .filter(row -> row.stream().allMatch(CalledSong::drawn))
            .findFirst();
        pending.add(new Call(++lastId, caller, kind, good.orElse(songs.getFirst()), good.isPresent(), claimed));
    }

    private static List<Claim> claims(Room.Participant player, Kind kind, List<Room.Song> card) {
        int size = kind == Kind.LINE ? ROW_SIZE : card.size();
        return IntStream.range(0, card.size() / size)
            .mapToObj(i -> new Claim(player, kind, List.copyOf(card.subList(i * size, (i + 1) * size))))
            .toList();
    }

    private static boolean isMarked(Claim claim, Set<Integer> marks) {
        return claim.songs().stream().allMatch(song -> marks.contains(song.id()));
    }

    private boolean isPending(Room.Participant caller, Kind kind) {
        return pending.stream().anyMatch(call -> call.caller().equals(caller) && call.kind() == kind);
    }

    /**
     * Applies the verdict of the oldest pending call, which the referee names so that nothing is
     * confirmed unseen. A bingo leaves nothing pending.
     */
    Optional<Win> confirm(int callId) {
        if (pending.isEmpty()) {
            throw RoomException.noCall();
        }
        if (pending.getFirst().id() != callId) {
            throw RoomException.staleCall();
        }
        Call call = pending.removeFirst();
        List<Integer> songs = call.songs().stream().map(CalledSong::id).toList();
        lastResolved = new Resolved(call.id(), call.caller().name(), call.kind(), call.valid(), songs);
        if (!call.valid()) {
            penalised.add(call.caller());
            rejected.addAll(call.claimed());
            return Optional.empty();
        }
        won.add(call.kind());
        if (call.kind() == Kind.BINGO) {
            pending.clear();
            stopAll();
        } else {
            pending.removeIf(other -> other.kind() == Kind.LINE);
        }
        return Optional.of(new Win(call.caller().name(), call.kind(), songs));
    }

    Optional<Call> current() {
        return pending.stream().findFirst();
    }

    Optional<Resolved> lastResolved() {
        return Optional.ofNullable(lastResolved);
    }

    /** Withdraws the calls and countdowns of a player who is out of the round. */
    void drop(Room.Participant player) {
        List.copyOf(countdowns.keySet()).stream()
            .filter(claim -> claim.player().equals(player))
            .forEach(this::stop);
        pending.removeIf(call -> call.caller().equals(player));
    }

    /** Forgets the calls, countdowns, penalties and prizes of the round that ended. */
    void newRound() {
        stopAll();
        rejected.clear();
        pending.clear();
        penalised.clear();
        won.clear();
        lastResolved = null;
    }

    boolean isEmpty() {
        return pending.isEmpty();
    }

    boolean isPending(Room.Participant caller) {
        return pending.stream().anyMatch(call -> call.caller().equals(caller));
    }

    /** The id of the newest call, so that the room can tell whether a countdown made one. */
    int lastId() {
        return lastId;
    }

    boolean isPenalised(Room.Participant player) {
        return penalised.contains(player);
    }

    /**
     * A new song gives penalised players their voice back. Their complete rows and cards get a
     * whole new countdown, so that they have time to unmark before the game calls again.
     */
    void songDrawn(List<Room.Song> drawn) {
        List<Claim> waiting = countdowns.keySet().stream()
            .filter(claim -> penalised.contains(claim.player()))
            .toList();
        penalised.clear();
        waiting.forEach(claim -> {
            stop(claim);
            countDown(claim, drawn);
        });
    }
}
