package dev.ndchristmas.api.games.songbingo;

/**
 * Runs the writing to one phone somewhere else, so that a slow connection holds up nobody.
 * Deliberately not an {@code Executor}: such a bean would replace Spring Boot's own.
 */
@FunctionalInterface
interface SseDispatcher {

    void dispatch(Runnable writing);
}
