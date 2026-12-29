package dev.ndchristmas.api.games.songbingo;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * The line and bingo calls of one round, checked in the order they arrive, with their penalties
 * and prizes. Not thread safe: its room guards it.
 */
class CallQueue {

    private static final int ROW_SIZE = 3;

    enum Kind {
        LINE, BINGO
    }

    record CalledSong(int id, String title, boolean drawn) {
    }

    /** The songs are those marked when the call was made; {@code valid} is the game's verdict. */
    record Call(int id, Room.Participant caller, Kind kind, List<CalledSong> songs, boolean valid) {
    }

    record Win(String player, Kind kind) {
    }

    record Resolved(int id, String player, Kind kind, boolean accepted) {
    }

    private final List<Call> pending = new ArrayList<>();
    private final Set<Room.Participant> penalised = new HashSet<>();
    private final Set<Kind> won = EnumSet.noneOf(Kind.class);
    private Resolved lastResolved;
    /** Survives new rounds, so an old confirmation can never match a later call. */
    private int lastId;

    /** Refuses, without penalty, a call that claims nothing: no row, or card, is fully marked. */
    void call(Room.Participant caller, Kind kind, List<Room.Song> card, Set<Integer> marks, List<Room.Song> drawn) {
        if (penalised.contains(caller)) {
            throw RoomException.callPenalised();
        }
        if (won.contains(kind)) {
            throw RoomException.prizeTaken();
        }
        if (pending.stream().anyMatch(call -> call.caller().equals(caller) && call.kind() == kind)) {
            throw RoomException.alreadyCalled();
        }
        int size = kind == Kind.LINE ? ROW_SIZE : card.size();
        List<List<CalledSong>> claims = IntStream.range(0, card.size() / size)
            .mapToObj(i -> card.subList(i * size, (i + 1) * size))
            .filter(songs -> songs.stream().allMatch(song -> marks.contains(song.id())))
            .map(songs -> songs.stream()
                .map(song -> new CalledSong(song.id(), song.title(), drawn.contains(song)))
                .toList())
            .toList();
        if (claims.isEmpty()) {
            throw kind == Kind.LINE ? RoomException.lineIncomplete() : RoomException.bingoIncomplete();
        }
        // With several complete rows, one that is fully drawn is enough.
        Optional<List<CalledSong>> good = claims.stream()
            .filter(songs -> songs.stream().allMatch(CalledSong::drawn))
            .findFirst();
        pending.add(new Call(++lastId, caller, kind, good.orElse(claims.getFirst()), good.isPresent()));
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
        lastResolved = new Resolved(call.id(), call.caller().name(), call.kind(), call.valid());
        if (!call.valid()) {
            penalised.add(call.caller());
            return Optional.empty();
        }
        won.add(call.kind());
        if (call.kind() == Kind.BINGO) {
            pending.clear();
        } else {
            pending.removeIf(other -> other.kind() == Kind.LINE);
        }
        return Optional.of(new Win(call.caller().name(), call.kind()));
    }

    Optional<Call> current() {
        return pending.stream().findFirst();
    }

    Optional<Resolved> lastResolved() {
        return Optional.ofNullable(lastResolved);
    }

    /** Forgets the calls, penalties and prizes of the round that ended. */
    void newRound() {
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

    boolean isPenalised(Room.Participant player) {
        return penalised.contains(player);
    }

    /** A new song gives penalised players their voice back. */
    void songDrawn() {
        penalised.clear();
    }
}
