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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** What happens when phones of the host, the players or the referee go away and come back. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({ PresenceTests.Time.class, InlineSending.class })
class PresenceTests {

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

    /** One open event stream. */
    private record Phone(MvcResult stream) {

        String text() throws Exception {
            return stream.getResponse().getContentAsString();
        }

        String latest() throws Exception {
            return text().lines()
                .filter(line -> line.startsWith("data:"))
                .reduce((first, second) -> second)
                .orElseThrow()
                .substring("data:".length());
        }

        <T> T read(String path) throws Exception {
            return JsonPath.read(latest(), path);
        }

        void lose() {
            stream.getRequest().getAsyncContext().complete();
        }
    }

    private record Member(Seat seat, Phone phone) {
    }

    /** Ana hosts, Luis and Marta play, Rita referees; all of them watching. */
    private record Family(Member ana, Member luis, Member marta, Member rita) {
    }

    @Test
    void aPlayerBackWithinThirtySecondsContinuesWithTheSameCardAndMarks() throws Exception {
        Family family = started();
        List<Integer> card = family.luis().phone().read("$.card[*][*].id");
        mark(family.luis(), card.get(0)).andExpect(status().isOk());

        family.luis().phone().lose();
        time.advance(30_000);
        Phone back = open(family.luis().seat());
        time.advance(60_000 - 30_000);

        assertThat(back.<List<Integer>>read("$.card[*][*].id")).isEqualTo(card);
        assertThat(back.<List<Integer>>read("$.marks")).containsExactly(card.get(0));
        assertThat(back.<Boolean>read("$.out")).isFalse();
        mark(family.luis(), card.get(1)).andExpect(status().isOk());
    }

    @Test
    void aPlayerKeepsPlayingWhileAnyOfTheirStreamsIsOpen() throws Exception {
        Family family = started();
        open(family.luis().seat());

        family.luis().phone().lose();
        time.advance(31_000);

        assertThat(open(family.luis().seat()).<Boolean>read("$.out")).isFalse();
    }

    @Test
    void aPlayerGoneOverThirtySecondsIsOutUntilTheNextRound() throws Exception {
        Family family = started();
        List<Integer> card = family.luis().phone().read("$.card[*][*].id");
        drawAll(family);
        card.subList(0, 3).forEach(song -> mark(family.luis(), song));
        confirm(family.rita(), call(family.luis(), "LINE")).andExpect(status().isOk());

        family.luis().phone().lose();
        time.advance(30_001);
        Phone back = open(family.luis().seat());
        time.advance(10_000);

        assertThat(back.<Boolean>read("$.out")).isTrue();
        refused(mark(family.luis(), card.get(6)), 409, "out-of-round");
        refused(unmark(family.luis(), card.get(0)), 409, "out-of-round");
        refused(callRequest(family.luis(), "BINGO"), 409, "out-of-round");

        List<Integer> martas = family.marta().phone().read("$.card[*][*].id");
        martas.forEach(song -> mark(family.marta(), song));
        confirm(family.rita(), call(family.marta(), "BINGO")).andExpect(jsonPath("$.state").value("ROUND_OVER"));
        as(family.ana(), post(path(family.ana(), "rounds"))).andExpect(status().isCreated());

        assertThat(back.<List<Integer>>read("$.card[*][*].id")).hasSize(9).isNotEqualTo(card);
        assertThat(back.<Boolean>read("$.out")).isFalse();
        assertThat(back.<String>read("$.you.name")).isEqualTo("Luis");
        assertThat(back.<List<Integer>>read("$.scoreboard[?(@.player=='Luis')].score")).containsExactly(1);
        mark(family.luis(), back.<List<Integer>>read("$.card[*][*].id").get(0)).andExpect(status().isOk());
    }

    @Test
    void theCallsAndCountdownsOfAPlayerWhoLeftAreDropped() throws Exception {
        Family family = started();
        List<Integer> card = family.luis().phone().read("$.card[*][*].id");
        card.subList(0, 3).forEach(song -> mark(family.luis(), song));
        call(family.luis(), "LINE");
        assertThat(family.rita().phone().<String>read("$.state")).isEqualTo("CHECKING");

        family.luis().phone().lose();
        time.advance(28_000);
        // Their requests can still arrive: this row's countdown is running when they drop out.
        card.subList(3, 6).forEach(song -> mark(family.luis(), song));
        time.advance(2_001);
        assertThat(family.rita().phone().<String>read("$.state")).isEqualTo("ROUND");
        time.advance(10_000);

        assertThat(family.rita().phone().<String>read("$.state")).isEqualTo("ROUND");
        assertThat(family.rita().phone().latest()).doesNotContain("\"call\"");
    }

    @Test
    void aPlayerStillAwayWhenARoundIsDealtIsOutAfterThirtySecondsOfIt() throws Exception {
        Family family = family();
        family.luis().phone().lose();
        time.advance(40_000);
        start(family.ana());

        time.advance(30_000);
        List<Integer> card = open(family.luis().seat()).read("$.card[*][*].id");
        mark(family.luis(), card.get(0)).andExpect(status().isOk());

        Family other = family();
        other.luis().phone().lose();
        start(other.ana());
        time.advance(30_001);
        assertThat(open(other.luis().seat()).<Boolean>read("$.out")).isTrue();
    }

    @Test
    void aHostBackWithinSixtySecondsKeepsTheGameAsItWas() throws Exception {
        Family family = started();
        drawAll(family);

        family.ana().phone().lose();
        time.advance(60_000);
        Phone back = open(family.ana().seat());
        time.advance(120_000);

        assertThat(back.<Boolean>read("$.you.host")).isTrue();
        assertThat(back.<String>read("$.state")).isEqualTo("ROUND");
        assertThat(back.<List<Object>>read("$.drawn")).hasSize(20);
        as(family.ana(), delete(path(family.ana(), "games/current"))).andExpect(status().isOk());
    }

    @Test
    void aRoomWhoseHostStaysAwayOverSixtySecondsIsDissolved() throws Exception {
        Family family = started();

        family.ana().phone().lose();
        time.advance(60_000);
        assertThat(family.luis().phone().text()).doesNotContain("event:closed");
        time.advance(1);

        for (Member member : List.of(family.luis(), family.marta(), family.rita())) {
            assertThat(member.phone().text()).contains("event:closed");
            assertThat(member.phone().latest().strip()).isEqualTo("{\"reason\":\"host-gone\"}");
            refused(as(member, get(path(member, "events")).accept(MediaType.TEXT_EVENT_STREAM)), 401, "not-in-room");
        }
        refused(as(family.ana(), delete(path(family.ana(), "games/current"))), 401, "not-in-room");
        refused(joinRequest(family.ana().seat().code(), "Eva", null), 404, "room-not-found");
    }

    @Test
    void aRoomWhoseHostNeverWatchesExpires() throws Exception {
        Seat ana = seat(mockMvc.perform(json(post(ROOMS), "{\"name\":\"Ana\"}")));

        time.advance(60_000);
        joinRequest(ana.code(), "Luis", null).andExpect(status().isCreated());
        time.advance(1);

        refused(joinRequest(ana.code(), "Eva", null), 404, "room-not-found");
    }

    @Test
    void nothingIsDrawnOrConfirmedWhileTheRefereeIsAway() throws Exception {
        Family family = started();
        List<Integer> card = family.luis().phone().read("$.card[*][*].id");
        draw(family, card.get(0)).andExpect(status().isCreated());
        card.subList(0, 3).forEach(song -> mark(family.luis(), song));
        int callId = call(family.luis(), "LINE");

        family.rita().phone().lose();

        assertThat(family.ana().phone().<Boolean>read("$.refereeAway")).isTrue();
        refused(draw(family, card.get(1)), 409, "referee-away");
        refused(as(family.rita(), delete(path(family.rita(), "draws/last"))), 409, "referee-away");
        refused(confirm(family.rita(), callId), 409, "referee-away");

        time.advance(600_000);
        open(family.rita().seat());

        assertThat(family.ana().phone().<Boolean>read("$.refereeAway")).isFalse();
        confirm(family.rita(), callId).andExpect(status().isOk());
        draw(family, card.get(1)).andExpect(status().isCreated());
    }

    @Test
    void aNewcomerCanTakeOverFromAnAbsentReferee() throws Exception {
        Family family = started();
        String code = family.ana().seat().code();
        List<Integer> card = family.luis().phone().read("$.card[*][*].id");
        draw(family, card.get(0));
        refused(joinRequest(code, "Eva", null), 409, "game-started");
        family.rita().phone().lose();

        Member eva = join(code, "Eva");

        assertThat(eva.phone().latest()).doesNotContain("\"card\"", "\"songList\"", "\"songs\"");
        refused(callRequest(eva, "LINE"), 403, "not-player");
        refused(appoint(family.ana(), "Luis"), 409, "player-cannot-referee");
        refused(appoint(family.ana(), "Ana"), 409, "host-cannot-referee");
        refused(appoint(family.luis(), "Eva"), 403, "not-host");

        appoint(family.ana(), "Eva").andExpect(status().isOk()).andExpect(jsonPath("$.referee").value("Eva"));

        assertThat(eva.phone().<List<Object>>read("$.songList")).hasSize(20);
        assertThat(eva.phone().latest()).doesNotContain("\"card\"");
        assertThat(eva.phone().<List<Integer>>read("$.drawn[*].id")).containsExactly(card.get(0));
        as(eva, json(post(path(eva, "draws")), "{\"songId\":" + card.get(1) + "}")).andExpect(status().isCreated());
        refused(draw(family, card.get(2)), 403, "not-referee");
        // The new referee is there, so nobody else can join or replace them.
        refused(joinRequest(code, "Noa", null), 409, "game-started");
        Phone rita = open(family.rita().seat());
        assertThat(rita.latest()).doesNotContain("\"card\"", "\"songList\"");
        refused(appoint(family.ana(), "Rita"), 409, "game-running");
    }

    @Test
    void aCandidateNeverAppointedGetsNoCardAndBlocksNothing() throws Exception {
        Family family = started();
        family.rita().phone().lose();
        Member eva = join(family.ana().seat().code(), "Eva");
        Phone rita = open(family.rita().seat());
        drawAll(family);
        List<Integer> card = family.luis().phone().read("$.card[*][*].id");
        card.forEach(song -> mark(family.luis(), song));
        confirm(family.rita(), call(family.luis(), "BINGO")).andExpect(status().isOk());

        as(family.ana(), post(path(family.ana(), "rounds"))).andExpect(status().isCreated());

        assertThat(eva.phone().latest()).doesNotContain("\"card\"");
        assertThat(eva.phone().<List<String>>read("$.scoreboard[*].player")).containsExactly("Luis", "Ana", "Marta");
        assertThat(rita.latest()).doesNotContain("\"card\"");
        as(family.ana(), delete(path(family.ana(), "games/current"))).andExpect(status().isOk());
        start(family.ana());
        assertThat(eva.phone().<List<Object>>read("$.card")).hasSize(3);
    }

    @Test
    void aRetriedJoinRecoversItsOwnSeatOnly() throws Exception {
        Family family = started();
        String code = family.ana().seat().code();
        Cookie luis = family.luis().seat().cookie();

        ResultActions retried = joinRequest(code, " LUIS ", luis).andExpect(status().isCreated());

        assertThat(retried.andReturn().getResponse().getCookie("song-bingo").getValue()).isEqualTo(luis.getValue());
        retried.andExpect(jsonPath("$.you.name").value("Luis")).andExpect(jsonPath("$.participants.length()").value(4));
        refused(joinRequest(code, "Luis", null), 409, "game-started");
        refused(joinRequest(code, "Luis", family.marta().seat().cookie()), 409, "game-started");
        refused(joinRequest(code, "Luis", new Cookie("song-bingo", "made-up")), 409, "game-started");

        Family lobby = family();
        refused(joinRequest(lobby.ana().seat().code(), "Luis", lobby.marta().seat().cookie()), 409, "name-taken");
    }

    @Test
    void aNewRoundAndAFinishedGameClearPenalties() throws Exception {
        Family family = started();
        List<Integer> martas = family.marta().phone().read("$.card[*][*].id");
        // Marta's card is drawn first, because every draw lifts penalties.
        for (int song : martas) {
            draw(family, song);
        }
        penalise(family, family.luis());
        martas.forEach(song -> mark(family.marta(), song));
        confirm(family.rita(), call(family.marta(), "BINGO")).andExpect(jsonPath("$.state").value("ROUND_OVER"));
        assertThat(family.luis().phone().<Boolean>read("$.penalised")).isTrue();
        as(family.ana(), post(path(family.ana(), "rounds"))).andExpect(status().isCreated());
        assertThat(family.luis().phone().<Boolean>read("$.penalised")).isFalse();

        penalise(family, family.luis());
        as(family.ana(), delete(path(family.ana(), "games/current"))).andExpect(status().isOk());
        start(family.ana());

        assertThat(family.luis().phone().<Boolean>read("$.penalised")).isFalse();
        List<Integer> card = family.luis().phone().read("$.card[*][*].id");
        card.subList(0, 3).forEach(song -> mark(family.luis(), song));
        callRequest(family.luis(), "LINE").andExpect(status().isCreated());
    }

    /** Calls a row with nothing of it drawn and has it rejected. */
    private void penalise(Family family, Member member) throws Exception {
        List<Integer> drawn = family.rita().phone().read("$.drawn[*].id");
        List<Integer> card = member.phone().read("$.card[*][*].id");
        int row = IntStream.range(0, 3).filter(i -> !drawn.containsAll(card.subList(i * 3, i * 3 + 3)))
            .findFirst().orElseThrow();
        card.subList(row * 3, row * 3 + 3).forEach(song -> mark(member, song));
        confirm(family.rita(), call(member, "LINE")).andExpect(status().isOk());
        assertThat(member.phone().<Boolean>read("$.penalised")).isTrue();
    }

    private Family started() throws Exception {
        Family family = family();
        start(family.ana());
        return family;
    }

    private Family family() throws Exception {
        Seat host = seat(mockMvc.perform(json(post(ROOMS), "{\"name\":\"Ana\"}")));
        Member ana = new Member(host, open(host));
        Family family = new Family(ana, join(host.code(), "Luis"), join(host.code(), "Marta"),
            join(host.code(), "Rita"));
        String titles = IntStream.range(0, 20).mapToObj(i -> "\"Song " + i + "\"").collect(Collectors.joining(","));
        as(ana, json(put(path(ana, "songs")), "{\"songs\":[" + titles + "]}")).andExpect(status().isOk());
        appoint(ana, "Rita").andExpect(status().isOk());
        return family;
    }

    private Member join(String code, String name) throws Exception {
        Seat seat = seat(joinRequest(code, name, null));
        return new Member(seat, open(seat));
    }

    private ResultActions joinRequest(String code, String name, Cookie cookie) throws Exception {
        MockHttpServletRequestBuilder join = json(post(ROOMS + "/" + code + "/participants"),
            "{\"name\":\"" + name + "\"}");
        return mockMvc.perform(cookie == null ? join : join.cookie(cookie));
    }

    private Phone open(Seat seat) throws Exception {
        return new Phone(mockMvc.perform(get(ROOMS + "/" + seat.code() + "/events")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .cookie(seat.cookie()))
            .andExpect(request().asyncStarted())
            .andReturn());
    }

    private void start(Member host) throws Exception {
        as(host, post(path(host, "games"))).andExpect(status().isCreated());
    }

    private ResultActions appoint(Member member, String name) throws Exception {
        return as(member, json(put(path(member, "referee")), "{\"name\":\"" + name + "\"}"));
    }

    private ResultActions draw(Family family, int songId) throws Exception {
        return as(family.rita(), json(post(path(family.rita(), "draws")), "{\"songId\":" + songId + "}"));
    }

    private void drawAll(Family family) throws Exception {
        for (int song : family.rita().phone().<List<Integer>>read("$.songList[*].id")) {
            draw(family, song);
        }
    }

    private ResultActions mark(Member member, int songId) {
        return unchecked(member, put(path(member, "marks/" + songId)));
    }

    private ResultActions unmark(Member member, int songId) {
        return unchecked(member, delete(path(member, "marks/" + songId)));
    }

    private ResultActions callRequest(Member member, String kind) throws Exception {
        return as(member, json(post(path(member, "calls")), "{\"kind\":\"" + kind + "\"}"));
    }

    /** Calls and returns the id of the call being checked. */
    private int call(Member member, String kind) throws Exception {
        String told = callRequest(member, kind).andExpect(status().isCreated()).andReturn().getResponse()
            .getContentAsString();
        return JsonPath.read(told, "$.call.id");
    }

    private ResultActions confirm(Member referee, int callId) throws Exception {
        return as(referee, json(post(path(referee, "calls/current/confirmation")), "{\"callId\":" + callId + "}"));
    }

    private ResultActions unchecked(Member member, MockHttpServletRequestBuilder request) {
        try {
            return as(member, request);
        } catch (Exception failure) {
            throw new AssertionError(failure);
        }
    }

    private ResultActions as(Member member, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.cookie(member.seat().cookie()));
    }

    private static String path(Member member, String resource) {
        return ROOMS + "/" + member.seat().code() + "/" + resource;
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static void refused(ResultActions result, int code, String reason) throws Exception {
        result.andExpect(status().is(code)).andExpect(jsonPath("$.reason").value(reason));
    }

    private static Seat seat(ResultActions result) throws Exception {
        var response = result.andExpect(status().isCreated()).andReturn().getResponse();
        return new Seat(JsonPath.read(response.getContentAsString(), "$.code"), response.getCookie("song-bingo"));
    }
}
