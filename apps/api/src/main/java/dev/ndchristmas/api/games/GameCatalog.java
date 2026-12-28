package dev.ndchristmas.api.games;

import java.util.List;

import org.springframework.stereotype.Component;

/**
 * In-memory registry of available minigames. Each minigame implemented from a spec in
 * {@code specs/minigames} registers its summary here.
 */
@Component
public class GameCatalog {

    private final List<GameSummary> games = List.of(
        // The game has no player maximum.
        new GameSummary("MG-001", "christmas-song-bingo", "Christmas Song Bingo", 3, null));

    public List<GameSummary> all() {
        return games;
    }
}
