package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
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

/** Setting up a game: the song list and the referee. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(InlineSending.class)
class RoomSetupTests {

    private static final String ROOMS = "/api/song-bingo/rooms";

    @Autowired
    private MockMvc mockMvc;

    private record Seat(String code, Cookie cookie) {
    }

    @Test
    void theHostSavesACleanedListThatStaysWithTheRoom() throws Exception {
        Seat ana = create("Ana");

        saveSongs(ana, "  Jingle Bells ", "", "   ", "Silent Night", "jingle bells", "SILENT NIGHT  ", "Noel")
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.songs.length()").value(3));
        join(ana.code(), "Luis");
        appoint(ana, "Luis").andExpect(status().isOk());

        assertThat(songsSeenBy(ana)).containsExactly("Jingle Bells", "Silent Night", "Noel");

        saveSongs(ana, "Noel").andExpect(status().isOk());

        assertThat(songsSeenBy(ana)).containsExactly("Noel");
    }

    @Test
    void onlyTheHostEverSeesTheList() throws Exception {
        Seat ana = create("Ana");
        Seat luis = join(ana.code(), "Luis");
        MockHttpServletResponse anasStream = watch(ana);
        MockHttpServletResponse luisStream = watch(luis);

        saveSongs(ana, "Jingle Bells").andExpect(status().isOk());

        assertThat(JsonPath.<List<String>>read(latestSnapshot(anasStream), "$.songs")).containsExactly("Jingle Bells");
        assertThat(luisStream.getContentAsString()).doesNotContain("songs", "Jingle Bells");
        assertThat(watch(luis).getContentAsString()).doesNotContain("songs", "Jingle Bells");
    }

    @Test
    void aTitleOverOneHundredCharactersIsRejected() throws Exception {
        Seat ana = create("Ana");
        saveSongs(ana, "  " + "a".repeat(100) + "  ").andExpect(status().isOk());

        saveSongs(ana, "Noel", "b".repeat(101))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.reason").value("title-too-long"));

        assertThat(songsSeenBy(ana)).containsExactly("a".repeat(100));
    }

    @Test
    void aListOverFiveHundredSongsIsRejected() throws Exception {
        Seat ana = create("Ana");
        String[] full = IntStream.range(0, 500).mapToObj(i -> "Song " + i).toArray(String[]::new);
        String[] withDuplicate = IntStream.range(0, 501).mapToObj(i -> "Song " + i % 500).toArray(String[]::new);
        saveSongs(ana, withDuplicate).andExpect(status().isOk());

        saveSongs(ana, IntStream.range(0, 501).mapToObj(i -> "Other " + i).toArray(String[]::new))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.reason").value("too-many-songs"));

        assertThat(songsSeenBy(ana)).containsExactly(full);
    }

    @Test
    void aRequestWithoutAListIsRejected() throws Exception {
        Seat ana = create("Ana");
        saveSongs(ana, "Noel");

        as(ana, "songs", "{}")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.reason").value("songs-required"));

        assertThat(songsSeenBy(ana)).containsExactly("Noel");
    }

    @Test
    void aNewRefereeReplacesThePreviousOneAndEveryoneIsTold() throws Exception {
        Seat ana = create("Ana");
        Seat luis = join(ana.code(), "Luis");
        join(ana.code(), "Marta");
        MockHttpServletResponse luisStream = watch(luis);
        assertThat(refereeIn(latestSnapshot(luisStream))).isNull();

        appoint(ana, " lUIS ").andExpect(status().isOk()).andExpect(jsonPath("$.referee").value("Luis"));
        assertThat(refereeIn(latestSnapshot(luisStream))).isEqualTo("Luis");

        appoint(ana, "Marta").andExpect(status().isOk()).andExpect(jsonPath("$.referee").value("Marta"));
        assertThat(refereeIn(latestSnapshot(luisStream))).isEqualTo("Marta");
    }

    @Test
    void theHostCannotBeTheRefereeAndUnknownNamesAreRejected() throws Exception {
        Seat ana = create("Ana");
        join(ana.code(), "Luis");
        appoint(ana, "Luis");

        appoint(ana, "ana").andExpect(status().isConflict()).andExpect(jsonPath("$.reason").value("host-cannot-referee"));
        appoint(ana, "Nobody")
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.reason").value("participant-not-found"));
        appoint(ana, " ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.reason").value("name-required"));

        assertThat(refereeIn(latestSnapshot(watch(ana)))).isEqualTo("Luis");
    }

    @Test
    void aPlayerWhoIsNotTheHostChangesNothing() throws Exception {
        Seat ana = create("Ana");
        Seat luis = join(ana.code(), "Luis");
        join(ana.code(), "Marta");
        saveSongs(ana, "Noel");
        appoint(ana, "Marta");

        saveSongs(luis, "Other").andExpect(status().isForbidden()).andExpect(jsonPath("$.reason").value("not-host"));
        appoint(luis, "Luis").andExpect(status().isForbidden()).andExpect(jsonPath("$.reason").value("not-host"));

        assertThat(songsSeenBy(ana)).containsExactly("Noel");
        assertThat(refereeIn(latestSnapshot(watch(ana)))).isEqualTo("Marta");
    }

    /** As with the event stream, a stranger cannot tell a real code from a made-up one. */
    @Test
    void strangersGetTheSameAnswerWhetherOrNotTheRoomExists() throws Exception {
        Seat ana = create("Ana");
        join(ana.code(), "Luis");
        saveSongs(ana, "Noel");
        Seat eva = create("Eva");

        for (String code : new String[] { ana.code(), "ZZZZZZ" }) {
            for (Cookie cookie : new Cookie[] { null, new Cookie("song-bingo", "made-up"), eva.cookie() }) {
                for (Map.Entry<String, String> action : Map.of(
                        "songs", "{\"songs\":[\"Other\"]}", "referee", "{\"name\":\"Luis\"}").entrySet()) {
                    var change = put(ROOMS + "/" + code + "/" + action.getKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(action.getValue());
                    mockMvc.perform(cookie == null ? change : change.cookie(cookie))
                        .andExpect(status().isUnauthorized())
                        .andExpect(jsonPath("$.reason").value("not-in-room"));
                }
            }
        }

        assertThat(songsSeenBy(ana)).containsExactly("Noel");
        assertThat(refereeIn(latestSnapshot(watch(ana)))).isNull();
    }

    private ResultActions saveSongs(Seat seat, String... titles) throws Exception {
        String list = String.join("\",\"", titles);
        return as(seat, "songs", "{\"songs\":[\"" + list + "\"]}");
    }

    private ResultActions appoint(Seat seat, String name) throws Exception {
        return as(seat, "referee", "{\"name\":\"" + name + "\"}");
    }

    private ResultActions as(Seat seat, String resource, String body) throws Exception {
        return mockMvc.perform(put(ROOMS + "/" + seat.code() + "/" + resource)
            .cookie(seat.cookie())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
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

    private List<String> songsSeenBy(Seat seat) throws Exception {
        return JsonPath.read(latestSnapshot(watch(seat)), "$.songs");
    }

    private static String refereeIn(String snapshot) {
        return JsonPath.read(snapshot, "$.referee");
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
