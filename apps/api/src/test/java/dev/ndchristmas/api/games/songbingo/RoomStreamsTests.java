package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class RoomStreamsTests {

    private static class FakeEmitter extends SseEmitter {

        int sent;
        boolean broken;

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (broken) {
                throw new IOException("phone is gone");
            }
            sent++;
        }
    }

    private final RoomStreams streams = new RoomStreams();
    private final Room room = new Room("ABCDEF", "Ana", new FakeTasks(), changed -> { });

    @Test
    void aLostConnectionIsDroppedWithoutAffectingTheOthers() {
        FakeEmitter lost = new FakeEmitter();
        FakeEmitter alive = new FakeEmitter();
        streams.subscribe(room, room.participants().getFirst(), lost);
        streams.subscribe(room, room.join("Luis"), alive);

        lost.broken = true;
        streams.publish(room);
        lost.broken = false;
        int lostBefore = lost.sent;
        streams.heartbeat();

        assertThat(lost.sent).isEqualTo(lostBefore);
        assertThat(alive.sent).isEqualTo(3);
    }
}
