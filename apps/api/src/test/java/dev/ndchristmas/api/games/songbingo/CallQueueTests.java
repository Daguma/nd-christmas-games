package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

import dev.ndchristmas.api.games.songbingo.CallQueue.Kind;

class CallQueueTests {

    private static final List<Room.Song> CARD = IntStream.range(0, 9).mapToObj(i -> new Room.Song(i, "Song " + i))
        .toList();
    private static final Room.Participant LUIS = new Room.Participant("l", "Luis", false);
    private static final Room.Participant MARTA = new Room.Participant("m", "Marta", false);

    private final CallQueue calls = new CallQueue();

    @Test
    void anyCompleteRowWhoseSongsAreAllDrawnMakesTheLineValid() {
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2, 6, 7, 8), CARD.subList(6, 9));

        assertThat(calls.current()).hasValueSatisfying(call -> {
            assertThat(call.valid()).isTrue();
            assertThat(call.songs()).extracting(CallQueue.CalledSong::id).containsExactly(6, 7, 8);
        });
        assertThat(calls.confirm(1)).contains(new CallQueue.Win("Luis", Kind.LINE));
    }

    @Test
    void theVerdictIsFixedWhenTheCallIsMade() {
        Set<Integer> marks = new java.util.HashSet<>(Set.of(0, 1, 2));
        calls.call(LUIS, Kind.LINE, CARD, marks, CARD.subList(3, 6));
        marks.addAll(Set.of(3, 4, 5));

        assertThat(calls.confirm(1)).isEmpty();
        assertThat(calls.isPenalised(LUIS)).isTrue();
        calls.songDrawn();
        assertThat(calls.isPenalised(LUIS)).isFalse();
    }

    @Test
    void theLinePrizeDropsPendingLinesButKeepsBingos() {
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2), CARD);
        calls.call(MARTA, Kind.LINE, CARD, Set.of(0, 1, 2), CARD);
        calls.call(MARTA, Kind.BINGO, CARD, Set.of(0, 1, 2, 3, 4, 5, 6, 7, 8), CARD);
        calls.confirm(1);

        assertThat(calls.current()).hasValueSatisfying(call -> assertThat(call.kind()).isEqualTo(Kind.BINGO));
        assertThatThrownBy(() -> calls.call(MARTA, Kind.LINE, CARD, Set.of(0, 1, 2), CARD))
            .hasMessageContaining("already been won");
        assertThat(calls.confirm(3)).contains(new CallQueue.Win("Marta", Kind.BINGO));
        assertThat(calls.isEmpty()).isTrue();
    }

    @Test
    void aNewRoundForgetsTheCallsButNeverReusesAnId() {
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2), List.of());
        calls.confirm(1);
        assertThat(calls.lastResolved()).contains(new CallQueue.Resolved(1, "Luis", Kind.LINE, false));
        calls.call(MARTA, Kind.LINE, CARD, Set.of(0, 1, 2), CARD);

        calls.newRound();

        assertThat(calls.lastResolved()).isEmpty();
        assertThat(calls.isEmpty()).isTrue();
        assertThat(calls.isPenalised(LUIS)).isFalse();
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2), CARD);
        assertThat(calls.current()).hasValueSatisfying(call -> assertThat(call.id()).isEqualTo(3));
    }
}
