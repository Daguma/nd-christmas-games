package dev.ndchristmas.api.games;

/**
 * Public summary of a minigame shown in the catalog.
 *
 * @param id         stable spec identifier, e.g. "MG-001"
 * @param slug       URL-friendly name, matches the spec folder slug
 * @param title      display title
 * @param minPlayers minimum number of players
 * @param maxPlayers maximum number of players, or {@code null} when the game has none
 */
public record GameSummary(String id, String slug, String title, int minPlayers, Integer maxPlayers) {
}
