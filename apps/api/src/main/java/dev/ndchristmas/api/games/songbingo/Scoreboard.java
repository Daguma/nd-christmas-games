package dev.ndchristmas.api.games.songbingo;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The standings of a game, worked out from its confirmed prizes. */
class Scoreboard {

    private static final int LINE_POINTS = 1;
    private static final int BINGO_POINTS = 3;

    record Score(String player, int lines, int bingos, int score) {
    }

    /** Highest score first; ties in Spanish alphabetical order, ignoring letter case. */
    static List<Score> of(List<String> players, List<CallQueue.Win> wins) {
        Collator alphabetical = Collator.getInstance(Locale.forLanguageTag("es"));
        alphabetical.setStrength(Collator.SECONDARY);
        return players.stream()
            .map(player -> of(player, wins))
            .sorted(Comparator.comparingInt(Score::score).reversed()
                .thenComparing(Score::player, alphabetical::compare))
            .toList();
    }

    private static Score of(String player, List<CallQueue.Win> wins) {
        int lines = count(player, CallQueue.Kind.LINE, wins);
        int bingos = count(player, CallQueue.Kind.BINGO, wins);
        return new Score(player, lines, bingos, lines * LINE_POINTS + bingos * BINGO_POINTS);
    }

    private static int count(String player, CallQueue.Kind kind, List<CallQueue.Win> wins) {
        return (int) wins.stream().filter(win -> win.player().equals(player) && win.kind() == kind).count();
    }
}
