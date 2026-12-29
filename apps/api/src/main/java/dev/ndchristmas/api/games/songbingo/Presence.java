package dev.ndchristmas.api.games.songbingo;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Who in one room has a phone listening, and how long the absent ones have left. Somebody is
 * connected while at least one of their event streams is open. Not thread safe: its room guards
 * it, grace periods included.
 */
class Presence {

    /** One millisecond over the limit: coming back right on it is still in time. */
    static final Duration PLAYER_GRACE = Duration.ofSeconds(30).plusMillis(1);
    static final Duration HOST_GRACE = Duration.ofSeconds(60).plusMillis(1);

    private record Absence(Room.Participant participant, Duration grace) {
    }

    /** A task whose countdown is no longer here does nothing, even if cancelling it came too late. */
    private static class Countdown {

        private Runnable cancel;
    }

    private final Set<Room.Participant> connected = new HashSet<>();
    private final Map<Absence, Countdown> countdowns = new HashMap<>();
    private final DelayedTasks tasks;

    Presence(DelayedTasks tasks) {
        this.tasks = tasks;
    }

    boolean isConnected(Room.Participant participant) {
        return connected.contains(participant);
    }

    void connected(Room.Participant participant) {
        connected.add(participant);
        List.copyOf(countdowns.keySet()).stream()
            .filter(absence -> absence.participant().equals(participant))
            .forEach(this::stop);
    }

    void disconnected(Room.Participant participant) {
        connected.remove(participant);
    }

    /** Runs {@code gone} if the participant, absent now, does not come back within the grace period. */
    void await(Room.Participant participant, Duration grace, Runnable gone) {
        Absence absence = new Absence(participant, grace);
        if (isConnected(participant) || countdowns.containsKey(absence)) {
            return;
        }
        Countdown countdown = new Countdown();
        countdowns.put(absence, countdown);
        countdown.cancel = tasks.schedule(grace, () -> {
            if (countdowns.remove(absence, countdown)) {
                gone.run();
            }
        });
    }

    /** Stops every countdown of one grace period. */
    void stopAll(Duration grace) {
        List.copyOf(countdowns.keySet()).stream()
            .filter(absence -> absence.grace().equals(grace))
            .forEach(this::stop);
    }

    private void stop(Absence absence) {
        countdowns.remove(absence).cancel.run();
    }
}
