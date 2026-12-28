package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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

@SpringBootTest
@AutoConfigureMockMvc
@Import(InlineSending.class)
class RoomEventsTests {

    private static final String ROOMS = "/api/song-bingo/rooms";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RoomStreams streams;

    private record Seat(String code, Cookie cookie) {
    }

    @Test
    void aParticipantReceivesTheCurrentRoomOnConnecting() throws Exception {
        Seat ana = create("Ana");

        String snapshot = latestSnapshot(watch(ana));

        assertThat(JsonPath.<String>read(snapshot, "$.code")).isEqualTo(ana.code());
        assertThat(JsonPath.<String>read(snapshot, "$.you.name")).isEqualTo("Ana");
        assertThat(JsonPath.<List<String>>read(snapshot, "$.participants[*].name")).containsExactly("Ana");
    }

    @Test
    void everyoneWatchingSeesANewPlayerWithoutLosingTheirOwnIdentity() throws Exception {
        Seat ana = create("Ana");
        Seat luis = join(ana.code(), "Luis");
        MockHttpServletResponse anasStream = watch(ana);
        MockHttpServletResponse luisStream = watch(luis);
        MockHttpServletResponse otherRoom = watch(create("Eva"));

        join(ana.code(), "Marta");

        for (MockHttpServletResponse stream : List.of(anasStream, luisStream)) {
            assertThat(JsonPath.<List<String>>read(latestSnapshot(stream), "$.participants[*].name"))
                .containsExactly("Ana", "Luis", "Marta");
        }
        assertThat(JsonPath.<String>read(latestSnapshot(anasStream), "$.you.name")).isEqualTo("Ana");
        assertThat(JsonPath.<String>read(latestSnapshot(luisStream), "$.you.name")).isEqualTo("Luis");
        assertThat(otherRoom.getContentAsString()).doesNotContain("Marta");
    }

    @Test
    void secretTokensAreNeverStreamed() throws Exception {
        Seat ana = create("Ana");
        MockHttpServletResponse stream = watch(ana);

        Seat luis = join(ana.code(), "Luis");

        assertThat(stream.getContentAsString())
            .doesNotContain(ana.cookie().getValue(), luis.cookie().getValue());
    }

    @Test
    void onlyParticipantsOfThatRoomCanWatchIt() throws Exception {
        Seat ana = create("Ana");
        Seat eva = create("Eva");

        for (Cookie cookie : new Cookie[] { null, new Cookie("song-bingo", "made-up"), eva.cookie() }) {
            var events = get(ROOMS + "/" + ana.code() + "/events").accept(MediaType.TEXT_EVENT_STREAM);
            mockMvc.perform(cookie == null ? events : events.cookie(cookie))
                .andExpect(status().isUnauthorized())
                .andExpect(request().asyncNotStarted())
                .andExpect(jsonPath("$.reason").value("not-in-room"));
        }
    }

    /** A different answer for a missing room would let anyone guess codes without any limit. */
    @Test
    void watchingNeverRevealsWhetherARoomExists() throws Exception {
        Seat ana = create("Ana");

        mockMvc.perform(get(ROOMS + "/ZZZZZZ/events").accept(MediaType.TEXT_EVENT_STREAM).cookie(ana.cookie()))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.reason").value("not-in-room"));
    }

    @Test
    void aHeartbeatKeepsOpenStreamsAlive() throws Exception {
        MockHttpServletResponse stream = watch(create("Ana"));

        streams.heartbeat();

        // A named event, not a comment: the page's EventSource never sees comments.
        assertThat(stream.getContentAsString()).containsPattern("event:heartbeat\ndata: ?\\{}\n\n");
    }

    private Seat create(String name) throws Exception {
        return seat(send(ROOMS, name));
    }

    private Seat join(String code, String name) throws Exception {
        return seat(send(ROOMS + "/" + code + "/participants", name));
    }

    private ResultActions send(String path, String name) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
            .andExpect(status().isCreated());
    }

    private static Seat seat(ResultActions result) throws Exception {
        MockHttpServletResponse response = result.andReturn().getResponse();
        return new Seat(JsonPath.read(response.getContentAsString(), "$.code"), response.getCookie("song-bingo"));
    }

    private MockHttpServletResponse watch(Seat seat) throws Exception {
        return mockMvc.perform(get(ROOMS + "/" + seat.code() + "/events")
                .accept(MediaType.TEXT_EVENT_STREAM)
                .cookie(seat.cookie()))
            .andExpect(request().asyncStarted())
            .andReturn()
            .getResponse();
    }

    private static String latestSnapshot(MockHttpServletResponse stream) throws Exception {
        String events = stream.getContentAsString();
        assertThat(events).contains("event:snapshot");
        return events.lines()
            .filter(line -> line.startsWith("data:"))
            .reduce((first, second) -> second)
            .orElseThrow()
            .substring("data:".length());
    }
}
