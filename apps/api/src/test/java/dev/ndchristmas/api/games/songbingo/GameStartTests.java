package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

/** Starting a game: its conditions, the cards and what closes once it runs. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(InlineSending.class)
class GameStartTests {

    private static final String ROOMS = "/api/song-bingo/rooms";

    @Autowired
    private MockMvc mockMvc;

    private record Seat(String code, Cookie cookie) {
    }

    /** Ana hosts, Luis and Marta play, Rita referees. */
    private record Family(Seat ana, Seat luis, Seat marta, Seat rita) {
    }

    @Test
    void startingWithoutWhatItNeedsIsRefusedAndChangesNothing() throws Exception {
        Seat ana = create("Ana");
        join(ana.code(), "Rita");
        MockHttpServletResponse stream = watch(ana);

        assertRefused(ana, "songs-missing");
        saveSongs(ana, 19).andExpect(status().isOk());
        assertRefused(ana, "not-enough-songs");
        saveSongs(ana, 20).andExpect(status().isOk());
        assertRefused(ana, "referee-required");
        appoint(ana, "Rita").andExpect(status().isOk());
        join(ana.code(), "Luis");
        // Three people, but the referee is not a player.
        assertRefused(ana, "not-enough-players");

        assertThat(stream.getContentAsString()).doesNotContain("ROUND", "\"card\"");
        assertThat(state(latestSnapshot(watch(ana)))).isEqualTo("LOBBY");
        join(ana.code(), "Marta");
        start(ana).andExpect(status().isCreated()).andExpect(jsonPath("$.state").value("ROUND"));
    }

    @Test
    void everyPlayerGetsTheirOwnCardAndTheRefereeGetsNone() throws Exception {
        Family family = family();
        MockHttpServletResponse luisStream = watch(family.luis());
        assertThat(luisStream.getContentAsString()).doesNotContain("\"card\"");

        start(family.ana()).andExpect(status().isCreated()).andExpect(jsonPath("$.card.length()").value(3));

        Set<Set<String>> cards = new HashSet<>();
        for (Seat player : List.of(family.ana(), family.luis(), family.marta())) {
            String snapshot = latestSnapshot(watch(player));
            assertThat(state(snapshot)).isEqualTo("ROUND");
            assertThat(JsonPath.<List<List<Object>>>read(snapshot, "$.card")).hasSize(3).allSatisfy(
                row -> assertThat(row).hasSize(3));
            List<String> titles = JsonPath.read(snapshot, "$.card[*][*].title");
            List<Integer> ids = JsonPath.read(snapshot, "$.card[*][*].id");
            assertThat(titles).doesNotHaveDuplicates().allMatch(title -> title.matches("Song (1?\\d)"));
            // The same id always names the same song, on every card and after reconnecting.
            assertThat(ids).containsExactlyElementsOf(
                titles.stream().map(title -> Integer.valueOf(title.substring(5))).toList());
            cards.add(Set.copyOf(titles));
        }
        assertThat(cards).hasSize(3);
        assertThat(JsonPath.<List<String>>read(latestSnapshot(luisStream), "$.card[*][*].title")).hasSize(9);
        assertThat(latestSnapshot(luisStream)).doesNotContain("\"songs\"");
        String referees = latestSnapshot(watch(family.rita()));
        assertThat(state(referees)).isEqualTo("ROUND");
        assertThat(referees).doesNotContain("\"card\"", "\"songs\"");
    }

    @Test
    void onlyTheHostCanStart() throws Exception {
        Family family = family();

        start(family.luis()).andExpect(status().isForbidden()).andExpect(jsonPath("$.reason").value("not-host"));
        start(family.rita()).andExpect(status().isForbidden()).andExpect(jsonPath("$.reason").value("not-host"));
        for (String code : new String[] { family.ana().code(), "ZZZZZZ" }) {
            mockMvc.perform(post(ROOMS + "/" + code + "/games"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.reason").value("not-in-room"));
        }

        assertThat(state(latestSnapshot(watch(family.ana())))).isEqualTo("LOBBY");
    }

    @Test
    void aRunningGameCannotBeStartedAgainOrReconfigured() throws Exception {
        Family family = family();
        start(family.ana()).andExpect(status().isCreated());
        String before = latestSnapshot(watch(family.ana()));

        assertRefused(family.ana(), "game-running");
        saveSongs(family.ana(), 25).andExpect(status().isConflict()).andExpect(jsonPath("$.reason").value("game-running"));
        appoint(family.ana(), "Luis")
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.reason").value("game-running"));

        assertThat(latestSnapshot(watch(family.ana()))).isEqualTo(before);
    }

    @Test
    void nobodyNewJoinsAStartedGameAndThrottledAddressesLearnNothing() throws Exception {
        Family family = family();
        start(family.ana()).andExpect(status().isCreated());
        String code = family.ana().code();

        // A taken or blank name gets the same answer: the game has started.
        for (String name : new String[] { "Eva", "Luis", " " }) {
            joinFrom("10.7.7.7", code, name)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("game-started"));
        }
        assertThat(JsonPath.<List<String>>read(latestSnapshot(watch(family.ana())), "$.participants[*].name"))
            .containsExactly("Ana", "Luis", "Marta", "Rita");
        for (int i = 0; i < 30; i++) {
            joinFrom("10.7.7.7", "ZZZZZZ", "Eva").andExpect(status().isNotFound());
        }
        joinFrom("10.7.7.7", code, "Eva").andExpect(status().isTooManyRequests());
    }

    @Test
    void namesDifferingOnlyInInvisibleOrRepeatedSpacesAreTheSame() throws Exception {
        Seat ana = create("Ana Maria");

        for (String name : new String[] { "Ana\u00A0Maria", " ana \t  maria ", "Ana\u2007\u202FMaria",
                "\uFEFFAna Ma\u200Bria\u2060", "Ana\u3000Maria", "Ana Mar\u200Dia" }) {
            joinFrom("127.0.0.1", ana.code(), name)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.reason").value("name-taken"));
        }
        joinFrom("127.0.0.1", ana.code(), "\u200B\u00A0\u200D")
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.reason").value("name-required"));
        join(ana.code(), "Luis\u00A0 \u200BMi");
        appoint(ana, "luis mi").andExpect(status().isOk()).andExpect(jsonPath("$.referee").value("Luis Mi"));
    }

    @Test
    void titlesDifferingOnlyInInvisibleOrRepeatedSpacesCountOnce() throws Exception {
        Seat ana = create("Ana");

        save(ana, "Silent\u00A0 Night", "silent night", "Si\u200Blent Night\uFEFF", "Silent Nig\u200Dht", "\u200B\u200D",
                "SilentNight")
            .andExpect(status().isOk());

        assertThat(JsonPath.<List<String>>read(latestSnapshot(watch(ana)), "$.songs"))
            .containsExactly("Silent Night", "SilentNight");
    }

    private Family family() throws Exception {
        Seat ana = create("Ana");
        Family family = new Family(ana, join(ana.code(), "Luis"), join(ana.code(), "Marta"), join(ana.code(), "Rita"));
        saveSongs(ana, 20).andExpect(status().isOk());
        appoint(ana, "Rita").andExpect(status().isOk());
        // A referee without an open stream counts as away.
        watch(family.rita());
        return family;
    }

    private void assertRefused(Seat host, String reason) throws Exception {
        start(host).andExpect(status().isConflict()).andExpect(jsonPath("$.reason").value(reason));
    }

    private ResultActions start(Seat seat) throws Exception {
        return mockMvc.perform(post(ROOMS + "/" + seat.code() + "/games").cookie(seat.cookie()));
    }

    /** "Song 0", "Song 1"... so a title tells which id it should have. */
    private ResultActions saveSongs(Seat seat, int count) throws Exception {
        return save(seat, IntStream.range(0, count).mapToObj(i -> "Song " + i).toArray(String[]::new));
    }

    private ResultActions save(Seat seat, String... titles) throws Exception {
        return change(seat, "songs", "{\"songs\":[\"" + String.join("\",\"", titles) + "\"]}");
    }

    private ResultActions appoint(Seat seat, String name) throws Exception {
        return change(seat, "referee", "{\"name\":\"" + name + "\"}");
    }

    private ResultActions change(Seat seat, String resource, String body) throws Exception {
        return mockMvc.perform(put(ROOMS + "/" + seat.code() + "/" + resource)
            .cookie(seat.cookie())
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
    }

    private Seat create(String name) throws Exception {
        return seat(mockMvc.perform(post(ROOMS).contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"" + name + "\"}")));
    }

    private Seat join(String code, String name) throws Exception {
        return seat(joinFrom("127.0.0.1", code, name));
    }

    /** JSON does not allow a raw tab inside a string. */
    private ResultActions joinFrom(String address, String code, String name) throws Exception {
        return mockMvc.perform(post(ROOMS + "/" + code + "/participants")
            .with(request -> {
                request.setRemoteAddr(address);
                return request;
            })
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"" + name.replace("\t", "\\t") + "\"}"));
    }

    private static Seat seat(ResultActions result) throws Exception {
        MockHttpServletResponse response = result.andExpect(status().isCreated()).andReturn().getResponse();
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

    private static String state(String snapshot) {
        return JsonPath.read(snapshot, "$.state");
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
