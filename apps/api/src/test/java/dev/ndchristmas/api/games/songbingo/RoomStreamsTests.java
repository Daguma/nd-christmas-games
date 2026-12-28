package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

class RoomStreamsTests {

    /** Records what is written to it, and can play a lost or a stalled phone. */
    private static class FakeEmitter extends SseEmitter {

        final List<Object> data = new CopyOnWriteArrayList<>();
        final Semaphore written = new Semaphore(0);
        final CountDownLatch completed = new CountDownLatch(1);
        final CountDownLatch stuck = new CountDownLatch(1);
        int sent;
        boolean broken;
        /** While set, writing waits for it, like a phone that stopped reading. */
        volatile CountDownLatch stall;
        private Runnable completion;
        private Runnable timeout;
        private Consumer<Throwable> error;

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (broken) {
                throw new IOException("phone is gone");
            }
            CountDownLatch waiting = stall;
            if (waiting != null) {
                stuck.countDown();
                await(waiting);
            }
            builder.build().forEach(part -> data.add(part.getData()));
            sent++;
            written.release();
        }

        @Override
        public void complete() {
            completed.countDown();
        }

        @Override
        public void onCompletion(Runnable callback) {
            completion = callback;
        }

        @Override
        public void onTimeout(Runnable callback) {
            timeout = callback;
        }

        @Override
        public void onError(Consumer<Throwable> callback) {
            error = callback;
        }

        List<RoomView> snapshots() {
            return data.stream().filter(RoomView.class::isInstance).map(RoomView.class::cast).toList();
        }

        boolean isCompleted() {
            return completed.getCount() == 0;
        }
    }

    private final RoomStreams streams = new RoomStreams(Runnable::run);
    private final FakeTasks time = new FakeTasks();
    private final Room room = new Room("ABCDEF", "Ana", time, changed -> { });
    private final Room.Participant ana = room.participants().getFirst();

    @Test
    void aLostConnectionIsDroppedWithoutAffectingTheOthers() {
        FakeEmitter lost = new FakeEmitter();
        FakeEmitter alive = new FakeEmitter();
        streams.subscribe(room, ana, lost);
        streams.subscribe(room, room.join("Luis"), alive);

        lost.broken = true;
        streams.publish(room);
        lost.broken = false;
        int lostBefore = lost.sent;
        streams.heartbeat();

        assertThat(lost.sent).isEqualTo(lostBefore);
        assertThat(alive.sent).isEqualTo(3);
    }

    @Test
    void aFailedHeartbeatDisconnectsItsOwner() {
        boolean[] closed = { false };
        Room watched = new Room("GHJKLM", "Ana", time, changed -> closed[0] = changed.isClosed());
        FakeEmitter phone = new FakeEmitter();
        streams.subscribe(watched, watched.participants().getFirst(), phone);

        phone.broken = true;
        streams.heartbeat();
        time.advance(60_001);

        assertThat(closed[0]).isTrue();
    }

    @Test
    void completionTimeoutAndErrorEachForgetTheStream() {
        List<FakeEmitter> phones = List.of(new FakeEmitter(), new FakeEmitter(), new FakeEmitter());
        phones.forEach(phone -> streams.subscribe(room, ana, phone));
        List<Integer> before = phones.stream().map(phone -> phone.sent).toList();

        phones.get(0).completion.run();
        phones.get(1).timeout.run();
        phones.get(2).error.accept(new IOException("reset"));
        // Containers report both an error and the completion.
        phones.get(2).completion.run();
        streams.publish(room);

        assertThat(phones.stream().map(phone -> phone.sent).toList()).isEqualTo(before);
        time.advance(60_001);
        assertThat(room.isClosed()).isTrue();
    }

    @Test
    void theOldestStreamOfAParticipantIsClosedOverTheCap() {
        List<FakeEmitter> phones = new ArrayList<>();
        for (int i = 0; i <= RoomStreams.MAX_STREAMS; i++) {
            phones.add(new FakeEmitter());
            streams.subscribe(room, ana, phones.getLast());
        }
        FakeEmitter luis = new FakeEmitter();
        streams.subscribe(room, room.join("Luis"), luis);
        streams.publish(room);

        assertThat(phones.getFirst().isCompleted()).isTrue();
        assertThat(phones.getFirst().sent).isEqualTo(1);
        assertThat(phones.subList(1, phones.size())).allSatisfy(phone -> {
            assertThat(phone.isCompleted()).isFalse();
            assertThat(phone.sent).isEqualTo(2);
        });
        assertThat(luis.isCompleted()).isFalse();
    }

    @Test
    void closingARoomTellsEveryoneAndEndsTheirStreams() {
        FakeEmitter phone = new FakeEmitter();
        streams.subscribe(room, ana, phone);

        streams.close(room);
        streams.publish(room);

        assertThat(phone.data).contains(java.util.Map.of("reason", "host-gone"));
        assertThat(phone.sent).isEqualTo(2);
        assertThat(phone.isCompleted()).isTrue();
    }

    @Test
    void shuttingDownEndsEveryStreamAndRefusesNewOnes() {
        Room other = new Room("GHJKLM", "Eva", time, changed -> { });
        FakeEmitter first = new FakeEmitter();
        FakeEmitter second = new FakeEmitter();
        streams.subscribe(room, ana, first);
        streams.subscribe(other, other.participants().getFirst(), second);

        streams.closeAll();
        FakeEmitter late = new FakeEmitter();
        streams.subscribe(room, ana, late);
        streams.publish(room);
        streams.heartbeat();

        assertThat(List.of(first, second, late)).allMatch(FakeEmitter::isCompleted);
        assertThat(first.sent).isEqualTo(1);
        assertThat(late.sent).isZero();
    }

    @Test
    void aStalledPhoneHoldsUpNobodyAndStillEndsOnTheNewestSnapshot() throws InterruptedException {
        RoomStreams apart = new RoomStreams(new SongBingoConfig().sseDispatcher());
        Room other = new Room("GHJKLM", "Eva", time, changed -> { });
        FakeEmitter stalled = new FakeEmitter();
        CountDownLatch release = new CountDownLatch(1);
        stalled.stall = release;
        FakeEmitter healthy = new FakeEmitter();
        FakeEmitter elsewhere = new FakeEmitter();
        try {
            assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
                apart.subscribe(room, ana, stalled);
                assertThat(stalled.stuck.await(5, TimeUnit.SECONDS)).isTrue();
                apart.subscribe(room, room.join("Luis"), healthy);
                room.join("Marta");
                apart.publish(room);
                room.join("Rita");
                apart.publish(room);
                apart.heartbeat();
                apart.subscribe(other, other.participants().getFirst(), elsewhere);
            });

            awaitParticipants(healthy, 4);
            assertThat(elsewhere.written.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
            assertThat(stalled.data).isEmpty();
        } finally {
            release.countDown();
        }

        awaitParticipants(stalled, 4);
        // The snapshots replaced while it was stuck are skipped, never delivered out of order.
        assertThat(stalled.snapshots()).extracting(view -> view.participants().size()).containsExactly(1, 4);
        apart.closeAll();
        assertThat(stalled.completed.await(5, TimeUnit.SECONDS)).isTrue();
    }

    private static void awaitParticipants(FakeEmitter phone, int count) throws InterruptedException {
        do {
            assertThat(phone.written.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
        } while (phone.snapshots().stream().noneMatch(view -> view.participants().size() == count));
    }

    private static void await(CountDownLatch latch) throws IOException {
        try {
            latch.await();
        } catch (InterruptedException interrupted) {
            throw new IOException(interrupted);
        }
    }
}
