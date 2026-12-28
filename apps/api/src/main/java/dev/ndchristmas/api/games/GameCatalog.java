package dev.ndchristmas.api.games;

import java.util.List;

import org.springframework.stereotype.Component;

/**
 * In-memory registry of available minigames. Each minigame implemented from a spec in
 * {@code specs/minigames} registers its summary here.
 */
@Component
public class GameCatalog {

    private final List<GameSummary> games = List.of();

    public List<GameSummary> all() {
        return games;
    }
}
