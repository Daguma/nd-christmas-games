package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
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

    private final FakeTasks time = new FakeTasks();
    private final CallQueue calls = new CallQueue(time);

    @Test
    void aCompleteRowIsCalledFiveSecondsAfterItsLastMark() {
        mark(LUIS, CARD, 0, 1, 2);
        time.advance(3_000);
        mark(LUIS, CARD, 0, 1, 2, 4);
        time.advance(1_999);
        assertThat(calls.isEmpty()).isTrue();

        time.advance(1);

        assertThat(calls.current()).hasValueSatisfying(call -> {
            assertThat(call.kind()).isEqualTo(Kind.LINE);
            assertThat(call.caller()).isEqualTo(LUIS);
            assertThat(call.valid()).isTrue();
        });
    }

    @Test
    void aFullCardCallsBingo() {
        mark(LUIS, CARD, 0, 1, 2, 3, 4, 5, 6, 7, 8);
        time.advance(5_000);

        // The line was noticed too, and both are checked in order.
        assertThat(calls.confirm(1)).contains(new CallQueue.Win("Luis", Kind.LINE, List.of(0, 1, 2)));
        assertThat(calls.current()).hasValueSatisfying(call -> assertThat(call.kind()).isEqualTo(Kind.BINGO));
    }

    @Test
    void unmarkingInTimeCancelsTheCallAndMarkingAgainStartsOver() {
        mark(LUIS, CARD, 0, 1, 2);
        time.advance(4_999);
        mark(LUIS, CARD, 0, 1);
        time.advance(10_000);
        assertThat(calls.isEmpty()).isTrue();

        mark(LUIS, CARD, 0, 1, 2);
        time.advance(4_999);
        assertThat(calls.isEmpty()).isTrue();
        time.advance(1);
        assertThat(calls.isEmpty()).isFalse();
    }

    @Test
    void aRejectedAutomaticCallPenalisesAndThoseMarksAreNeverCalledAgain() {
        List<Room.Song> drawn = new ArrayList<>();
        calls.marked(LUIS, CARD, Set.of(0, 1, 2), drawn);
        time.advance(5_000);
        assertThat(calls.confirm(1)).isEmpty();
        assertThat(calls.isPenalised(LUIS)).isTrue();

        // Even once they are right, and after being unmarked and marked again.
        drawn.addAll(CARD);
        calls.songDrawn(drawn);
        calls.marked(LUIS, CARD, Set.of(0, 1), drawn);
        calls.marked(LUIS, CARD, Set.of(0, 1, 2), drawn);
        time.advance(60_000);
        assertThat(calls.isEmpty()).isTrue();

        calls.marked(LUIS, CARD, Set.of(0, 1, 2, 3, 4, 5), drawn);
        time.advance(5_000);
        assertThat(calls.current()).hasValueSatisfying(call ->
            assertThat(call.songs()).extracting(CallQueue.CalledSong::id).containsExactly(3, 4, 5));
    }

    @Test
    void theRowsOfARejectedManualCallAreNotCalledByTheGame() {
        mark(LUIS, List.of(), 0, 1, 2, 3, 4, 5);
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2, 3, 4, 5), List.of());
        calls.confirm(1);
        calls.songDrawn(CARD);
        time.advance(60_000);

        assertThat(calls.isEmpty()).isTrue();
    }

    @Test
    void aPenaltyHoldsAutomaticCallsAndLiftingItStartsTheFiveSecondsAgain() {
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2), List.of());
        calls.confirm(1);
        mark(LUIS, CARD, 3, 4, 5);
        time.advance(60_000);
        assertThat(calls.isEmpty()).isTrue();

        calls.songDrawn(CARD);
        time.advance(4_999);
        assertThat(calls.isEmpty()).isTrue();
        time.advance(1);
        assertThat(calls.current()).hasValueSatisfying(call -> assertThat(call.valid()).isTrue());
    }

    @Test
    void thereIsNoAutomaticCallForATakenPrizeOrOneAlreadyCalled() {
        mark(LUIS, CARD, 0, 1, 2);
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2), CARD);
        time.advance(5_000);
        calls.confirm(1);
        assertThat(calls.isEmpty()).isTrue();

        mark(MARTA, CARD, 0, 1, 2);
        time.advance(5_000);
        assertThat(calls.isEmpty()).isTrue();
    }

    @Test
    void countdownsDieWithTheirRound() {
        time.ignoreCancel = true;
        mark(LUIS, CARD, 0, 1, 2);
        calls.newRound();
        time.advance(5_000);
        assertThat(calls.isEmpty()).isTrue();

        mark(MARTA, CARD, 3, 4, 5);
        calls.call(LUIS, Kind.BINGO, CARD, Set.of(0, 1, 2, 3, 4, 5, 6, 7, 8), CARD);
        calls.confirm(1);
        time.advance(5_000);
        assertThat(calls.isEmpty()).isTrue();
    }

    private void mark(Room.Participant player, List<Room.Song> drawn, Integer... songs) {
        calls.marked(player, CARD, Set.of(songs), drawn);
    }

    @Test
    void anyCompleteRowWhoseSongsAreAllDrawnMakesTheLineValid() {
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2, 6, 7, 8), CARD.subList(6, 9));

        assertThat(calls.current()).hasValueSatisfying(call -> {
            assertThat(call.valid()).isTrue();
            assertThat(call.songs()).extracting(CallQueue.CalledSong::id).containsExactly(6, 7, 8);
        });
        assertThat(calls.confirm(1)).contains(new CallQueue.Win("Luis", Kind.LINE, List.of(6, 7, 8)));
    }

    @Test
    void theVerdictIsFixedWhenTheCallIsMade() {
        Set<Integer> marks = new java.util.HashSet<>(Set.of(0, 1, 2));
        calls.call(LUIS, Kind.LINE, CARD, marks, CARD.subList(3, 6));
        marks.addAll(Set.of(3, 4, 5));

        assertThat(calls.confirm(1)).isEmpty();
        assertThat(calls.isPenalised(LUIS)).isTrue();
        calls.songDrawn(List.of());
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
        assertThat(calls.confirm(3)).contains(new CallQueue.Win("Marta", Kind.BINGO, List.of(0, 1, 2, 3, 4, 5, 6, 7, 8)));
        assertThat(calls.isEmpty()).isTrue();
    }

    @Test
    void aNewRoundForgetsTheCallsButNeverReusesAnId() {
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2), List.of());
        calls.confirm(1);
        assertThat(calls.lastResolved()).contains(new CallQueue.Resolved(1, "Luis", Kind.LINE, false, List.of(0, 1, 2)));
        calls.call(MARTA, Kind.LINE, CARD, Set.of(0, 1, 2), CARD);

        calls.newRound();

        assertThat(calls.lastResolved()).isEmpty();
        assertThat(calls.isEmpty()).isTrue();
        assertThat(calls.isPenalised(LUIS)).isFalse();
        calls.call(LUIS, Kind.LINE, CARD, Set.of(0, 1, 2), CARD);
        assertThat(calls.current()).hasValueSatisfying(call -> assertThat(call.id()).isEqualTo(3));
    }
}
