package dev.ndchristmas.api.games;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/games")
public class GameCatalogController {

    private final GameCatalog catalog;

    public GameCatalogController(GameCatalog catalog) {
        this.catalog = catalog;
    }

    @GetMapping
    public List<GameSummary> list() {
        return catalog.all();
    }
}
