package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import dev.ndchristmas.api.games.songbingo.CallQueue.Kind;
import dev.ndchristmas.api.games.songbingo.CallQueue.Win;
import dev.ndchristmas.api.games.songbingo.Scoreboard.Score;

class ScoreboardTests {

    @Test
    void addsOnePointPerLineAndThreePerBingoHighestFirst() {
        List<Win> wins = List.of(new Win("Luis", Kind.LINE, List.of()), new Win("Marta", Kind.BINGO, List.of()),
            new Win("Luis", Kind.LINE, List.of()), new Win("Ana", Kind.LINE, List.of()), new Win("Ana", Kind.BINGO, List.of()));

        assertThat(Scoreboard.of(List.of("Luis", "Marta", "Ana", "Eva"), wins)).containsExactly(
            new Score("Ana", 1, 1, 4), new Score("Marta", 0, 1, 3), new Score("Luis", 2, 0, 2),
            new Score("Eva", 0, 0, 0));
    }

    @Test
    void tiesAreAlphabeticalIgnoringCaseWithSpanishAccentsInPlace() {
        List<String> players = List.of("Zoe", "Óscar", "bea", "Ñoño", "Álvaro", "Nuria", "Carlos");

        assertThat(Scoreboard.of(players, List.of())).extracting(Score::player)
            .containsExactly("Álvaro", "bea", "Carlos", "Nuria", "Ñoño", "Óscar", "Zoe");
    }
}
