package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;

/** The limits that only protect the server. */
class LimitTests {

    private final FakeTasks time = new FakeTasks();

    @Test
    void roomsAreCappedAndExpiredOnesMakeSpace() {
        RoomRegistry rooms = new RoomRegistry(time, new RoomStreams(Runnable::run));
        String first = rooms.create("Ana").code();
        IntStream.range(1, RoomRegistry.MAX_ROOMS).forEach(i -> rooms.create("Ana"));

        assertThatThrownBy(() -> rooms.create("Ana")).hasMessageContaining("too many open rooms");

        time.advance(60_001);

        assertThatThrownBy(() -> rooms.find(first)).hasMessageContaining("no room");
        assertThat(rooms.create("Ana")).isNotNull();
    }

    @Test
    void peopleInARoomAreCappedButEachCanStillRecoverTheirSeat() {
        Room room = new Room("ABCDEF", "Ana", time, changed -> { });
        Room.Participant second = room.join("Player 1");
        IntStream.range(2, Room.MAX_PARTICIPANTS).forEach(i -> room.join("Player " + i));

        assertThatThrownBy(() -> room.join("Eva")).hasMessageContaining("up to 100 people");
        assertThat(room.join("player 1", second.token())).isEqualTo(second);
        assertThat(room.participants()).hasSize(Room.MAX_PARTICIPANTS);
    }

    @Test
    void aDissolvedRoomTakesNobodyEvenIfItWasFoundBefore() {
        Room room = new Room("ABCDEF", "Ana", time, changed -> { });
        String token = room.participants().getFirst().token();

        time.advance(60_001);

        assertThatThrownBy(() -> room.join("Luis")).hasMessageContaining("no room");
        assertThatThrownBy(() -> room.join("Ana", token)).hasMessageContaining("no room");
    }
}
