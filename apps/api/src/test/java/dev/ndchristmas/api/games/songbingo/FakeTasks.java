package dev.ndchristmas.api.games.songbingo;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Delayed tasks on a clock that only moves when a test says so. */
class FakeTasks implements DelayedTasks {

    private record Task(Duration due, Runnable action) {
    }

    private final List<Task> tasks = new ArrayList<>();
    private Duration now = Duration.ZERO;
    /** Imitates a task that was already running when it was cancelled. */
    boolean ignoreCancel;

    @Override
    public Runnable schedule(Duration delay, Runnable action) {
        Task task = new Task(now.plus(delay), action);
        tasks.add(task);
        return () -> {
            if (!ignoreCancel) {
                tasks.removeIf(other -> other == task);
            }
        };
    }

    void advance(long millis) {
        Duration end = now.plusMillis(millis);
        while (true) {
            Task next = tasks.stream()
                .filter(task -> task.due().compareTo(end) <= 0)
                .min(Comparator.comparing(Task::due))
                .orElse(null);
            if (next == null) {
                break;
            }
            tasks.removeIf(task -> task == next);
            now = next.due();
            next.action().run();
        }
        now = end;
    }
}
