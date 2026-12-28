package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Marking cards, calling line or bingo, checking the calls, and the rounds and games around them. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({ CallTests.Time.class, InlineSending.class })
class CallTests {

    private static final String ROOMS = "/api/song-bingo/rooms";

    @TestConfiguration
    static class Time {

        @Bean
        @Primary
        FakeTasks fakeTasks() {
            return new FakeTasks();
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private FakeTasks time;

    private record Seat(String code, Cookie cookie) {
    }

    /** Ana hosts, Luis and Marta play, Rita referees. */
    private record Family(Seat ana, Seat luis, Seat marta, Seat rita) {
    }

    @Test
    void marksArePrivateAndCanBeRemoved() throws Exception {
        Family family = started();
        List<Integer> card = card(family.luis());

        mark(family.luis(), card.get(0)).andExpect(status().isOk());
        mark(family.luis(), card.get(4)).andExpect(jsonPath("$.marks.length()").value(2));
        unmark(family.luis(), card.get(0)).andExpect(status().isOk());

        assertThat(JsonPath.<List<Integer>>read(snapshot(family.luis()), "$.marks")).containsExactly(card.get(4));
        assertThat(JsonPath.<List<Integer>>read(snapshot(family.marta()), "$.marks")).isEmpty();
        assertThat(snapshot(family.rita())).doesNotContain("\"marks\"");
    }

    @Test
    void marksAreRefusedForOthersSongsRefereesStrangersAndOutsideARound() throws Exception {
        Family family = family();
        refused(mark(family.luis(), 0), 409, "no-round");
        refused(unmark(family.luis(), 0), 409, "no-round");
        start(family.ana());
        List<Integer> card = card(family.luis());
        int missing = IntStream.range(0, 20).filter(id -> !card.contains(id)).findFirst().orElseThrow();
        MockHttpServletResponse stream = watch(family.luis());
        long published = snapshots(stream);

        refused(mark(family.luis(), missing), 404, "song-not-on-card");
        refused(unmark(family.luis(), missing), 404, "song-not-on-card");
        refused(mark(family.rita(), card.get(0)), 403, "not-player");
        refused(mark(new Seat(family.ana().code(), new Cookie("song-bingo", "made-up")), 0), 401, "not-in-room");

        assertThat(snapshots(stream)).isEqualTo(published);
    }

    @Test
    void aValidLineIsCheckedConfirmedAndAnnounced() throws Exception {
        Family family = started();
        List<Integer> row = card(family.luis()).subList(3, 6);
        for (int song : row) {
            draw(family, song);
            mark(family.luis(), song);
        }

        call(family.luis(), "LINE").andExpect(status().isCreated()).andExpect(jsonPath("$.state").value("CHECKING"));

        String referees = snapshot(family.rita());
        assertThat(JsonPath.<String>read(referees, "$.call.player")).isEqualTo("Luis");
        assertThat(JsonPath.<String>read(referees, "$.call.kind")).isEqualTo("LINE");
        assertThat(JsonPath.<List<Integer>>read(referees, "$.call.songs[*].id")).containsExactlyElementsOf(row);
        assertThat(JsonPath.<List<Boolean>>read(referees, "$.call.songs[*].drawn")).containsExactly(true, true, true);
        assertThat(JsonPath.<Boolean>read(referees, "$.call.valid")).isTrue();
        assertThat(snapshot(family.marta())).contains("\"player\":\"Luis\"")
            .doesNotContain("\"songs\"", "\"valid\"", "\"marks\":[" + row.get(0));

        int other = IntStream.range(0, 20).filter(id -> !row.contains(id)).findFirst().orElseThrow();
        refused(as(family.rita(), json(post(path(family.rita(), "draws")), "{\"songId\":" + other + "}")),
            409, "checking-call");
        refused(as(family.rita(), delete(path(family.rita(), "draws/last"))), 409, "checking-call");
        refused(unmark(family.luis(), row.get(0)), 409, "own-call-pending");
        refused(call(family.luis(), "LINE"), 409, "already-called");
        refused(confirm(family.ana()), 403, "not-referee");
        assertThat(JsonPath.<List<Integer>>read(snapshot(family.luis()), "$.marks")).containsAll(row);
        assertThat(JsonPath.<List<Integer>>read(snapshot(family.luis()), "$.drawn[*].id")).containsExactlyElementsOf(row);

        confirm(family.rita()).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("ROUND"));

        for (Seat seat : List.of(family.ana(), family.luis(), family.marta(), family.rita())) {
            String told = snapshot(seat);
            assertThat(JsonPath.<List<String>>read(told, "$.wins[*].player")).containsExactly("Luis");
            assertThat(JsonPath.<List<String>>read(told, "$.wins[*].kind")).containsExactly("LINE");
            assertThat(told).doesNotContain("\"call\"");
        }
        refused(call(family.luis(), "LINE"), 409, "prize-taken");
        refused(confirm(family.rita()), 409, "no-call");
        unmark(family.luis(), row.get(0)).andExpect(status().isOk());
        draw(family, other);
    }

    @Test
    void aFalseCallWinsNothingAndBlocksTheCallerUntilTheNextDraw() throws Exception {
        Family family = started();
        List<Integer> card = card(family.luis());
        card.subList(0, 3).forEach(song -> mark(family.luis(), song));
        call(family.luis(), "LINE").andExpect(status().isCreated());
        assertThat(JsonPath.<Boolean>read(snapshot(family.rita()), "$.call.valid")).isFalse();

        confirm(family.rita()).andExpect(jsonPath("$.state").value("ROUND")).andExpect(jsonPath("$.wins").isEmpty());

        assertThat(JsonPath.<Boolean>read(snapshot(family.luis()), "$.penalised")).isTrue();
        refused(call(family.luis(), "LINE"), 409, "call-penalised");
        draw(family, card.get(0));
        assertThat(JsonPath.<Boolean>read(snapshot(family.luis()), "$.penalised")).isFalse();
        call(family.luis(), "LINE").andExpect(status().isCreated());
    }

    @Test
    void callsAreCheckedInOrderAndOnlyTheFirstValidOneWins() throws Exception {
        Family family = started();
        List<Integer> martas = card(family.marta()).subList(0, 3);
        List<Integer> anas = card(family.ana()).subList(0, 3);
        IntStream.concat(martas.stream().mapToInt(i -> i), anas.stream().mapToInt(i -> i)).distinct()
            .forEach(song -> draw(family, song));
        martas.forEach(song -> mark(family.marta(), song));
        anas.forEach(song -> mark(family.ana(), song));
        // At most 6 of the 20 songs are drawn, so one of Luis's rows has an undrawn song.
        List<Integer> luis = card(family.luis());
        List<Integer> drawn = JsonPath.read(snapshot(family.luis()), "$.drawn[*].id");
        int row = IntStream.range(0, 3).filter(i -> !drawn.containsAll(luis.subList(i * 3, i * 3 + 3)))
            .findFirst().orElseThrow();
        luis.subList(row * 3, row * 3 + 3).forEach(song -> mark(family.luis(), song));

        call(family.luis(), "LINE").andExpect(status().isCreated());
        call(family.marta(), "LINE").andExpect(status().isCreated());
        call(family.ana(), "LINE").andExpect(status().isCreated());
        assertThat(JsonPath.<String>read(snapshot(family.rita()), "$.call.player")).isEqualTo("Luis");

        confirm(family.rita()).andExpect(jsonPath("$.state").value("CHECKING"))
            .andExpect(jsonPath("$.call.player").value("Marta"));
        confirm(family.rita()).andExpect(jsonPath("$.state").value("ROUND"))
            .andExpect(jsonPath("$.wins.length()").value(1))
            .andExpect(jsonPath("$.wins[0].player").value("Marta"));
        refused(confirm(family.rita()), 409, "no-call");
    }

    @Test
    void aConfirmedBingoEndsTheRoundAndDiscardsPendingCalls() throws Exception {
        Family family = started();
        IntStream.range(0, 20).forEach(song -> draw(family, song));
        card(family.luis()).forEach(song -> mark(family.luis(), song));
        card(family.marta()).forEach(song -> mark(family.marta(), song));
        call(family.luis(), "BINGO").andExpect(status().isCreated());
        call(family.marta(), "LINE").andExpect(status().isCreated());
        call(family.marta(), "BINGO").andExpect(status().isCreated());

        confirm(family.rita()).andExpect(jsonPath("$.state").value("ROUND_OVER"));

        String told = snapshot(family.marta());
        assertThat(JsonPath.<List<String>>read(told, "$.wins[*].player")).containsExactly("Luis");
        assertThat(JsonPath.<List<String>>read(told, "$.wins[*].kind")).containsExactly("BINGO");
        assertThat(told).doesNotContain("\"call\"");
        refused(confirm(family.rita()), 409, "no-call");
        refused(call(family.marta(), "BINGO"), 409, "no-round");
        refused(mark(family.marta(), card(family.marta()).get(0)), 409, "no-round");
        refused(as(family.rita(), delete(path(family.rita(), "draws/last"))), 409, "no-round");
    }

    @Test
    void theConfirmationNamesTheCallItConfirms() throws Exception {
        Family family = started();
        List<Integer> luis = card(family.luis()).subList(0, 3);
        List<Integer> marta = card(family.marta()).subList(0, 3);
        IntStream.concat(luis.stream().mapToInt(i -> i), marta.stream().mapToInt(i -> i)).distinct()
            .forEach(song -> draw(family, song));
        luis.forEach(song -> mark(family.luis(), song));
        marta.forEach(song -> mark(family.marta(), song));
        call(family.luis(), "LINE");
        call(family.marta(), "LINE");
        int first = currentCall(family.rita());
        MockHttpServletResponse stream = watch(family.ana());
        long published = snapshots(stream);

        refused(confirm(family.rita(), "{}"), 400, "call-id-required");
        refused(as(family.rita(), post(path(family.rita(), "calls/current/confirmation"))), 400, "call-id-required");
        refused(confirm(family.rita(), "{\"callId\":" + (first + 1) + "}"), 409, "stale-call");

        assertThat(snapshots(stream)).isEqualTo(published);
        assertThat(currentCall(family.rita())).isEqualTo(first);
        assertThat(snapshot(family.ana())).doesNotContain("\"lastCall\"");

        // Luis's line wins, so Marta's is dropped and a second tap finds nothing to confirm.
        confirm(family.rita(), "{\"callId\":" + first + "}").andExpect(status().isOk());
        refused(confirm(family.rita(), "{\"callId\":" + first + "}"), 409, "no-call");
    }

    @Test
    void everyoneLearnsHowTheLastCallWasResolved() throws Exception {
        Family family = started();
        List<Integer> luis = card(family.luis());
        List<Integer> marta = card(family.marta());
        luis.subList(0, 3).forEach(song -> mark(family.luis(), song));
        marta.subList(0, 3).forEach(song -> mark(family.marta(), song));
        call(family.luis(), "LINE");
        call(family.marta(), "LINE");
        int first = currentCall(family.rita());

        confirm(family.rita()).andExpect(status().isOk());

        for (Seat seat : List.of(family.ana(), family.luis(), family.marta(), family.rita())) {
            String told = snapshot(seat);
            assertThat(JsonPath.<Integer>read(told, "$.lastCall.id")).isEqualTo(first);
            assertThat(JsonPath.<String>read(told, "$.lastCall.player")).isEqualTo("Luis");
            assertThat(JsonPath.<String>read(told, "$.lastCall.kind")).isEqualTo("LINE");
            assertThat(JsonPath.<Boolean>read(told, "$.lastCall.accepted")).isFalse();
        }
        // The next call is now current; a repeated tap on the first one must not confirm it.
        int second = currentCall(family.rita());
        assertThat(second).isNotEqualTo(first);
        refused(confirm(family.rita(), "{\"callId\":" + first + "}"), 409, "stale-call");
        assertThat(currentCall(family.rita())).isEqualTo(second);

        confirm(family.rita()).andExpect(jsonPath("$.lastCall.id").value(second))
            .andExpect(jsonPath("$.lastCall.player").value("Marta"));
        marta.subList(0, 3).forEach(song -> draw(family, song));
        call(family.marta(), "LINE").andExpect(status().isCreated());
        confirm(family.rita()).andExpect(jsonPath("$.lastCall.accepted").value(true));
    }

    @Test
    void winsAndTheLastCallNameTheSongsTheyStoodFor() throws Exception {
        Family family = started();
        List<Integer> row = card(family.luis()).subList(6, 9);
        row.forEach(song -> draw(family, song));
        row.forEach(song -> mark(family.luis(), song));
        call(family.luis(), "LINE");

        confirm(family.rita()).andExpect(jsonPath("$.lastCall.songs.length()").value(3));

        String told = snapshot(family.marta());
        assertThat(JsonPath.<List<Integer>>read(told, "$.wins[0].songs")).containsExactlyElementsOf(row);
        assertThat(JsonPath.<List<Integer>>read(told, "$.lastCall.songs")).containsExactlyElementsOf(row);
        // A rejected call names the songs it claimed too.
        List<Integer> martas = card(family.marta());
        martas.forEach(song -> mark(family.marta(), song));
        call(family.marta(), "BINGO");
        confirm(family.rita()).andExpect(jsonPath("$.lastCall.accepted").value(false));
        assertThat(JsonPath.<List<Integer>>read(snapshot(family.luis()), "$.lastCall.songs"))
            .containsExactlyElementsOf(martas);
    }

    @Test
    void eachPlayerLearnsWhetherTheirOwnCallIsStillPending() throws Exception {
        Family family = started();
        for (Seat player : List.of(family.luis(), family.marta())) {
            card(player).subList(0, 3).forEach(song -> mark(player, song));
        }
        assertThat(JsonPath.<Boolean>read(snapshot(family.luis()), "$.ownCallPending")).isFalse();

        call(family.luis(), "LINE").andExpect(jsonPath("$.ownCallPending").value(true));
        call(family.marta(), "LINE");

        // Queued behind Luis's, and already pending.
        assertThat(JsonPath.<Boolean>read(snapshot(family.marta()), "$.ownCallPending")).isTrue();
        assertThat(JsonPath.<Boolean>read(snapshot(family.ana()), "$.ownCallPending")).isFalse();
        assertThat(snapshot(family.rita())).doesNotContain("ownCallPending");

        confirm(family.rita());

        assertThat(JsonPath.<Boolean>read(snapshot(family.luis()), "$.ownCallPending")).isFalse();
        assertThat(JsonPath.<Boolean>read(snapshot(family.marta()), "$.ownCallPending")).isTrue();
    }

    @Test
    void anIncompleteOrImpossibleCallIsRefusedWithoutPenalty() throws Exception {
        Family family = family();
        refused(call(family.luis(), "LINE"), 409, "no-round");
        start(family.ana());
        List<Integer> card = card(family.luis());
        // Two of each row's three, and a whole column: no row is complete.
        List.of(0, 1, 3, 6).forEach(i -> mark(family.luis(), card.get(i)));
        MockHttpServletResponse stream = watch(family.rita());
        long published = snapshots(stream);

        refused(call(family.luis(), "LINE"), 409, "line-incomplete");
        refused(call(family.luis(), "BINGO"), 409, "bingo-incomplete");
        refused(call(family.luis(), "COLUMN"), 400, "call-kind-required");
        refused(call(family.rita(), "LINE"), 403, "not-player");

        assertThat(snapshots(stream)).isEqualTo(published);
        assertThat(JsonPath.<Boolean>read(snapshot(family.luis()), "$.penalised")).isFalse();
    }

    @Test
    void theGameCallsForADistractedPlayerAndTellsEveryone() throws Exception {
        Family family = started();
        List<Integer> luis = card(family.luis());
        List<Integer> marta = card(family.marta());
        luis.subList(0, 3).forEach(song -> mark(family.luis(), song));
        marta.subList(0, 3).forEach(song -> mark(family.marta(), song));
        unmark(family.marta(), marta.get(0)).andExpect(status().isOk());
        MockHttpServletResponse stream = watch(family.rita());
        long published = snapshots(stream);

        time.advance(5_000);

        assertThat(snapshots(stream)).isEqualTo(published + 1);
        assertThat(JsonPath.<String>read(snapshot(family.rita()), "$.call.player")).isEqualTo("Luis");
        assertThat(JsonPath.<String>read(snapshot(family.marta()), "$.state")).isEqualTo("CHECKING");
        confirm(family.rita()).andExpect(jsonPath("$.lastCall.accepted").value(false));
        assertThat(JsonPath.<Boolean>read(snapshot(family.luis()), "$.penalised")).isTrue();
    }

    @Test
    void aNewRoundDealsNewCardsAndTheScoreboardAddsUpEveryRound() throws Exception {
        Family family = started();
        refused(newRound(family.ana()), 409, "round-not-over");
        List<Integer> card = card(family.luis());
        IntStream.range(0, 20).forEach(song -> draw(family, song));
        card.forEach(song -> mark(family.luis(), song));
        call(family.luis(), "LINE");
        confirm(family.rita());
        List<Integer> martas = card(family.marta());
        martas.subList(0, 3).forEach(song -> mark(family.marta(), song));
        call(family.luis(), "BINGO");
        confirm(family.rita()).andExpect(jsonPath("$.state").value("ROUND_OVER"));
        int lastCall = JsonPath.read(snapshot(family.rita()), "$.lastCall.id");
        refused(newRound(family.luis()), 403, "not-host");
        refused(newRound(family.rita()), 403, "not-host");
        MockHttpServletResponse stream = watch(family.marta());
        long published = snapshots(stream);

        newRound(family.ana()).andExpect(status().isCreated()).andExpect(jsonPath("$.state").value("ROUND"));

        assertThat(snapshots(stream)).isEqualTo(published + 1);
        assertThat(card(family.luis())).hasSize(9).isNotEqualTo(card);
        assertThat(card(family.marta())).hasSize(9).isNotEqualTo(martas);
        String told = snapshot(family.luis());
        assertThat(JsonPath.<List<Object>>read(told, "$.drawn")).isEmpty();
        assertThat(JsonPath.<List<Object>>read(told, "$.marks")).isEmpty();
        assertThat(JsonPath.<Boolean>read(told, "$.penalised")).isFalse();
        assertThat(told).doesNotContain("\"lastCall\"");

        // Both prizes are available again, and call ids are not reused.
        IntStream.range(0, 20).forEach(song -> draw(family, song));
        card(family.marta()).forEach(song -> mark(family.marta(), song));
        call(family.marta(), "LINE").andExpect(status().isCreated());
        assertThat(currentCall(family.rita())).isGreaterThan(lastCall);
        confirm(family.rita());
        call(family.marta(), "BINGO").andExpect(status().isCreated());
        confirm(family.rita());
        newRound(family.ana());
        IntStream.range(0, 20).forEach(song -> draw(family, song));
        card(family.marta()).forEach(song -> mark(family.marta(), song));
        call(family.marta(), "BINGO");
        confirm(family.rita());

        for (Seat seat : List.of(family.ana(), family.luis(), family.marta(), family.rita())) {
            String scores = snapshot(seat);
            assertThat(JsonPath.<List<String>>read(scores, "$.scoreboard[*].player"))
                .containsExactly("Marta", "Luis", "Ana");
            assertThat(JsonPath.<List<Integer>>read(scores, "$.scoreboard[*].lines")).containsExactly(1, 1, 0);
            assertThat(JsonPath.<List<Integer>>read(scores, "$.scoreboard[*].bingos")).containsExactly(2, 1, 0);
            assertThat(JsonPath.<List<Integer>>read(scores, "$.scoreboard[*].score")).containsExactly(7, 4, 0);
        }
    }

    @Test
    void finishingReturnsEveryoneToTheLobbyAndTheNextGameStartsFromZero() throws Exception {
        Family family = family();
        refused(finish(family.ana()), 409, "no-game");
        start(family.ana());
        List<Integer> card = card(family.luis());
        card.subList(0, 3).forEach(song -> draw(family, song));
        card.subList(0, 3).forEach(song -> mark(family.luis(), song));
        call(family.luis(), "LINE");
        confirm(family.rita());
        card(family.marta()).subList(0, 3).forEach(song -> mark(family.marta(), song));
        call(family.marta(), "LINE");
        refused(finish(family.luis()), 403, "not-host");
        refused(finish(family.rita()), 403, "not-host");
        MockHttpServletResponse stream = watch(family.marta());
        long published = snapshots(stream);

        // While a call is being checked.
        finish(family.ana()).andExpect(status().isOk()).andExpect(jsonPath("$.state").value("LOBBY"));

        assertThat(snapshots(stream)).isEqualTo(published + 1);
        assertThat(snapshot(family.luis())).doesNotContain("\"card\"", "\"marks\"", "\"call\"", "\"lastCall\"");
        assertThat(JsonPath.<List<Object>>read(snapshot(family.luis()), "$.drawn")).isEmpty();
        assertThat(JsonPath.<List<Integer>>read(snapshot(family.ana()), "$.scoreboard[*].score"))
            .containsExactly(0, 0, 0);
        assertThat(JsonPath.<List<Object>>read(snapshot(family.ana()), "$.wins")).isEmpty();
        assertThat(JsonPath.<List<String>>read(snapshot(family.ana()), "$.songs")).hasSize(20);
        join(family.ana(), "Eva");
        as(family.ana(), json(put(path(family.ana(), "referee")), "{\"name\":\"Rita\"}")).andExpect(status().isOk());

        // The kept list is reused as it is.
        start(family.ana());

        String scores = snapshot(family.marta());
        assertThat(JsonPath.<List<String>>read(scores, "$.scoreboard[*].player"))
            .containsExactly("Ana", "Eva", "Luis", "Marta");
        assertThat(JsonPath.<List<Integer>>read(scores, "$.scoreboard[*].score")).containsOnly(0);
        assertThat(JsonPath.<List<String>>read(snapshot(family.rita()), "$.songList[*].title"))
            .hasSize(20).startsWith("Song 0", "Song 1");
    }

    @Test
    void songIdsOfAFinishedGameAreRefusedInTheNextOne() throws Exception {
        Family family = started();
        List<Integer> old = JsonPath.read(snapshot(family.rita()), "$.songList[*].id");
        finish(family.ana()).andExpect(status().isOk());
        start(family.ana());

        for (int song : old) {
            refused(as(family.rita(), json(post(path(family.rita(), "draws")), "{\"songId\":" + song + "}")),
                404, "song-not-found");
            refused(mark(family.luis(), song), 404, "song-not-on-card");
        }
        List<Integer> ids = JsonPath.read(snapshot(family.rita()), "$.songList[*].id");
        assertThat(ids).hasSize(20).doesNotContainAnyElementsOf(old);
        draw(family, ids.getLast());
        assertThat(JsonPath.<List<String>>read(snapshot(family.luis()), "$.drawn[*].title")).containsExactly("Song 19");
    }

    @Test
    void noCountdownFromAnEarlierRoundOrGameActs() throws Exception {
        Family family = started();
        // Even a task that was already running when it was cancelled.
        time.ignoreCancel = true;
        try {
            IntStream.range(0, 20).forEach(song -> draw(family, song));
            card(family.marta()).subList(0, 3).forEach(song -> mark(family.marta(), song));
            card(family.luis()).forEach(song -> mark(family.luis(), song));
            call(family.luis(), "BINGO");
            confirm(family.rita());
            newRound(family.ana()).andExpect(status().isCreated());
            MockHttpServletResponse stream = watch(family.rita());
            long published = snapshots(stream);

            time.advance(5_000);

            assertThat(snapshots(stream)).isEqualTo(published);
            assertThat(snapshot(family.rita())).doesNotContain("\"call\"");

            card(family.marta()).subList(0, 3).forEach(song -> mark(family.marta(), song));
            finish(family.ana());
            start(family.ana());
            published = snapshots(stream);

            time.advance(5_000);

            assertThat(snapshots(stream)).isEqualTo(published);
            assertThat(snapshot(family.rita())).doesNotContain("\"call\"");
        } finally {
            time.ignoreCancel = false;
        }
    }

    private ResultActions newRound(Seat seat) throws Exception {
        return as(seat, post(path(seat, "rounds")));
    }

    private ResultActions finish(Seat seat) throws Exception {
        return as(seat, delete(path(seat, "games/current")));
    }

    private Family started() throws Exception {
        Family family = family();
        start(family.ana());
        return family;
    }

    private Family family() throws Exception {
        Seat ana = seat(mockMvc.perform(json(post(ROOMS), "{\"name\":\"Ana\"}")));
        Family family = new Family(ana, join(ana, "Luis"), join(ana, "Marta"), join(ana, "Rita"));
        String titles = IntStream.range(0, 20).mapToObj(i -> "\"Song " + i + "\"").collect(Collectors.joining(","));
        as(ana, json(put(path(ana, "songs")), "{\"songs\":[" + titles + "]}")).andExpect(status().isOk());
        as(ana, json(put(path(ana, "referee")), "{\"name\":\"Rita\"}")).andExpect(status().isOk());
        // A referee without an open stream counts as away.
        watch(family.rita());
        return family;
    }

    private Seat join(Seat host, String name) throws Exception {
        return seat(mockMvc.perform(json(post(path(host, "participants")), "{\"name\":\"" + name + "\"}")));
    }

    private void start(Seat host) throws Exception {
        as(host, post(path(host, "games"))).andExpect(status().isCreated());
    }

    private void draw(Family family, int songId) {
        succeed(family.rita(), json(post(path(family.rita(), "draws")), "{\"songId\":" + songId + "}"));
    }

    private ResultActions mark(Seat seat, int songId) {
        return unchecked(seat, put(path(seat, "marks/" + songId)));
    }

    private ResultActions unmark(Seat seat, int songId) {
        return unchecked(seat, delete(path(seat, "marks/" + songId)));
    }

    private ResultActions call(Seat seat, String kind) throws Exception {
        return as(seat, json(post(path(seat, "calls")), "{\"kind\":\"" + kind + "\"}"));
    }

    /** Confirms the call shown to this seat, or a made-up one when there is none. */
    private ResultActions confirm(Seat seat) throws Exception {
        return confirm(seat, "{\"callId\":" + currentCall(seat) + "}");
    }

    private ResultActions confirm(Seat seat, String body) throws Exception {
        return as(seat, json(post(path(seat, "calls/current/confirmation")), body));
    }

    private int currentCall(Seat seat) throws Exception {
        List<Integer> ids = JsonPath.read(snapshot(seat), "$..call.id");
        return ids.isEmpty() ? 0 : ids.getFirst();
    }

    private void succeed(Seat seat, MockHttpServletRequestBuilder request) {
        try {
            as(seat, request).andExpect(status().is2xxSuccessful());
        } catch (Exception failure) {
            throw new AssertionError(failure);
        }
    }

    private ResultActions unchecked(Seat seat, MockHttpServletRequestBuilder request) {
        try {
            return as(seat, request);
        } catch (Exception failure) {
            throw new AssertionError(failure);
        }
    }

    private ResultActions as(Seat seat, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.cookie(seat.cookie()));
    }

    /** The song ids of a player's card, row by row. */
    private List<Integer> card(Seat seat) throws Exception {
        return JsonPath.read(snapshot(seat), "$.card[*][*].id");
    }

    private static String path(Seat seat, String resource) {
        return ROOMS + "/" + seat.code() + "/" + resource;
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static void refused(ResultActions result, int code, String reason) throws Exception {
        result.andExpect(status().is(code)).andExpect(jsonPath("$.reason").value(reason));
    }

    private static Seat seat(ResultActions result) throws Exception {
        MockHttpServletResponse response = result.andExpect(status().isCreated()).andReturn().getResponse();
        return new Seat(JsonPath.read(response.getContentAsString(), "$.code"), response.getCookie("song-bingo"));
    }

    private MockHttpServletResponse watch(Seat seat) throws Exception {
        return as(seat, get(path(seat, "events")).accept(MediaType.TEXT_EVENT_STREAM))
            .andExpect(request().asyncStarted())
            .andReturn()
            .getResponse();
    }

    private String snapshot(Seat seat) throws Exception {
        return watch(seat).getContentAsString()
            .lines()
            .filter(line -> line.startsWith("data:"))
            .reduce((first, second) -> second)
            .orElseThrow()
            .substring("data:".length());
    }

    private static long snapshots(MockHttpServletResponse stream) throws Exception {
        return stream.getContentAsString().lines().filter(line -> line.startsWith("data:")).count();
    }
}
