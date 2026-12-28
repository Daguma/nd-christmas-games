package dev.ndchristmas.api.games.songbingo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.random.RandomGenerator;

/** Deals cards of different songs, never the same set twice in one deal. */
class CardGenerator {

    static final int CARD_SIZE = 9;

    private final RandomGenerator random;

    CardGenerator(RandomGenerator random) {
        this.random = random;
    }

    /** Needs more songs than a card holds; the order of each card is its layout, row by row. */
    <T> List<List<T>> generate(List<T> songs, int count) {
        Set<Set<T>> dealt = new HashSet<>();
        List<List<T>> cards = new ArrayList<>(count);
        List<T> deck = new ArrayList<>(songs);
        while (cards.size() < count) {
            Collections.shuffle(deck, random);
            List<T> card = List.copyOf(deck.subList(0, CARD_SIZE));
            if (dealt.add(Set.copyOf(card))) {
                cards.add(card);
            }
        }
        return cards;
    }
}
