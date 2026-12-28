package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

class CardGeneratorTests {

    private final List<Integer> songs = IntStream.range(0, 20).boxed().toList();

    @Test
    void everyCardHoldsNineDifferentSongsAndNoTwoHoldTheSameSet() {
        List<List<Integer>> cards = new CardGenerator(new Random(1)).generate(songs, 200);

        assertThat(cards).hasSize(200).allSatisfy(
            card -> assertThat(card).hasSize(9).doesNotHaveDuplicates().isSubsetOf(songs));
        assertThat(cards.stream().map(Set::copyOf).distinct()).hasSize(200);
    }

    @Test
    void aRepeatedSetIsDealtAgain() {
        // Shuffling 20 songs takes 19 draws. Answering bound - 1 swaps each song with itself, so the
        // first two deals leave the deck untouched and repeat the same card.
        Random repeating = new Random(1) {
            private int draws;

            @Override
            public int nextInt(int bound) {
                return draws++ < 38 ? bound - 1 : super.nextInt(bound);
            }
        };

        List<List<Integer>> cards = new CardGenerator(repeating).generate(songs, 2);

        assertThat(Set.copyOf(cards.get(0))).isNotEqualTo(Set.copyOf(cards.get(1)));
    }
}
