package dev.ndchristmas.api.games.songbingo;

import java.time.Duration;

/** Runs a task later. Injected, so that tests move time themselves instead of sleeping. */
@FunctionalInterface
interface DelayedTasks {

    /** Returns the action that cancels the task. */
    Runnable schedule(Duration delay, Runnable task);
}
