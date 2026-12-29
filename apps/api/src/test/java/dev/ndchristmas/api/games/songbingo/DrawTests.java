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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Recording and undoing the songs the referee calls. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(InlineSending.class)
class DrawTests {

    private static final String ROOMS = "/api/song-bingo/rooms";

    @Autowired
    private MockMvc mockMvc;

    private record Seat(String code, Cookie cookie) {
    }

    /** Ana hosts, Luis and Marta play, Rita referees. */
    private record Family(Seat ana, Seat luis, Seat marta, Seat rita) {

        List<Seat> all() {
            return List.of(ana, luis, marta, rita);
        }
    }

    @Test
    void everyoneSeesTheDrawnSongsInOrder() throws Exception {
        Family family = started();
        MockHttpServletResponse luisStream = watch(family.luis());
        assertThat(drawnTitles(latestSnapshot(luisStream))).isEmpty();

        draw(family.rita(), 7).andExpect(status().isCreated()).andExpect(jsonPath("$.drawn[0].title").value("Song 7"));
        draw(family.rita(), 0).andExpect(status().isCreated());

        assertThat(drawnTitles(latestSnapshot(luisStream))).containsExactly("Song 7", "Song 0");
        for (Seat seat : family.all()) {
            String snapshot = latestSnapshot(watch(seat));
            assertThat(drawnTitles(snapshot)).containsExactly("Song 7", "Song 0");
            assertThat(JsonPath.<List<Integer>>read(snapshot, "$.drawn[*].id")).containsExactly(7, 0);
        }
    }

    @Test
    void onlyTheRefereeGetsTheWholeListWithIdsOnceTheGameRuns() throws Exception {
        Family family = family();
        assertThat(latestSnapshot(watch(family.rita()))).doesNotContain("\"songList\"", "Song ");
        start(family.ana());

        String referees = latestSnapshot(watch(family.rita()));
        assertThat(JsonPath.<List<Integer>>read(referees, "$.songList[*].id"))
            .containsExactlyElementsOf(IntStream.range(0, 20).boxed().toList());
        assertThat(JsonPath.<String>read(referees, "$.songList[19].title")).isEqualTo("Song 19");
        for (Seat player : List.of(family.ana(), family.luis(), family.marta())) {
            assertThat(latestSnapshot(watch(player))).doesNotContain("\"songList\"");
        }
        assertThat(latestSnapshot(watch(family.luis()))).doesNotContain("\"songs\"");
    }

    @Test
    void repeatedUnknownOrMissingSongsChangeNothing() throws Exception {
        Family family = started();
        draw(family.rita(), 3).andExpect(status().isCreated());
        MockHttpServletResponse stream = watch(family.luis());
        long published = snapshots(stream);

        refused(draw(family.rita(), 3), 409, "already-drawn");
        refused(draw(family.rita(), 20), 404, "song-not-found");
        refused(draw(family.rita(), -1), 404, "song-not-found");
        refused(as(family.rita(), post(path(family.rita(), "draws"))
            .contentType(MediaType.APPLICATION_JSON).content("{}")), 400, "song-required");

        assertThat(snapshots(stream)).isEqualTo(published);
        assertThat(drawnTitles(latestSnapshot(watch(family.luis())))).containsExactly("Song 3");
    }

    @Test
    void onlyTheRefereeRecordsOrUndoes() throws Exception {
        Family family = started();
        draw(family.rita(), 1);
        MockHttpServletResponse stream = watch(family.luis());
        long published = snapshots(stream);

        for (Seat other : List.of(family.ana(), family.luis())) {
            refused(draw(other, 2), 403, "not-referee");
            refused(undo(other), 403, "not-referee");
        }
        for (String code : new String[] { family.ana().code(), "ZZZZZZ" }) {
            Seat stranger = new Seat(code, new Cookie("song-bingo", "made-up"));
            refused(draw(stranger, 2), 401, "not-in-room");
            refused(undo(stranger), 401, "not-in-room");
        }

        assertThat(snapshots(stream)).isEqualTo(published);
        assertThat(drawnTitles(latestSnapshot(watch(family.ana())))).containsExactly("Song 1");
    }

    @Test
    void nothingIsRecordedOrUndoneOutsideARound() throws Exception {
        Family family = family();

        refused(draw(family.rita(), 1), 409, "no-round");
        refused(undo(family.rita()), 409, "no-round");

        start(family.ana());
        assertThat(drawnTitles(latestSnapshot(watch(family.ana())))).isEmpty();
    }

    @Test
    void theRefereeUndoesTheLastSongAndCanRecordItAgain() throws Exception {
        Family family = started();
        draw(family.rita(), 4);
        draw(family.rita(), 5);
        MockHttpServletResponse stream = watch(family.luis());

        undo(family.rita()).andExpect(status().isOk()).andExpect(jsonPath("$.drawn.length()").value(1));
        assertThat(drawnTitles(latestSnapshot(stream))).containsExactly("Song 4");

        draw(family.rita(), 5).andExpect(status().isCreated());
        assertThat(drawnTitles(latestSnapshot(stream))).containsExactly("Song 4", "Song 5");

        undo(family.rita());
        undo(family.rita()).andExpect(status().isOk());
        long published = snapshots(stream);
        refused(undo(family.rita()), 409, "nothing-drawn");
        assertThat(snapshots(stream)).isEqualTo(published);
        assertThat(drawnTitles(latestSnapshot(stream))).isEmpty();
    }

    private Family started() throws Exception {
        Family family = family();
        start(family.ana());
        return family;
    }

    /** "Song 0" to "Song 19", so a title tells which id it has. */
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

    private ResultActions draw(Seat seat, int songId) throws Exception {
        return as(seat, json(post(path(seat, "draws")), "{\"songId\":" + songId + "}"));
    }

    private ResultActions undo(Seat seat) throws Exception {
        return as(seat, delete(path(seat, "draws/last")));
    }

    private ResultActions as(Seat seat, MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.cookie(seat.cookie()));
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

    private static List<String> drawnTitles(String snapshot) {
        return JsonPath.read(snapshot, "$.drawn[*].title");
    }

    private static long snapshots(MockHttpServletResponse stream) throws Exception {
        return stream.getContentAsString().lines().filter(line -> line.startsWith("data:")).count();
    }

    private static String latestSnapshot(MockHttpServletResponse stream) throws Exception {
        return stream.getContentAsString()
            .lines()
            .filter(line -> line.startsWith("data:"))
            .reduce((first, second) -> second)
            .orElseThrow()
            .substring("data:".length());
    }
}
