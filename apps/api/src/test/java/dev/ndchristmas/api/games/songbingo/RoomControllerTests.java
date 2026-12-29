package dev.ndchristmas.api.games.songbingo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class RoomControllerTests {

    private static final String ROOMS = "/api/song-bingo/rooms";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void creatingARoomMakesTheCreatorItsHostWithACode() throws Exception {
        create("Ana")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.code", matchesPattern("[A-HJ-NP-Z2-9]{6}")))
            .andExpect(jsonPath("$.you.name").value("Ana"))
            .andExpect(jsonPath("$.you.host").value(true));
    }

    @Test
    void everyRoomGetsItsOwnCode() throws Exception {
        assertThat(codeOf(create("Ana"))).isNotEqualTo(codeOf(create("Ana")));
    }

    @Test
    void joiningWithTheCodeAndANameAddsThePlayer() throws Exception {
        String code = codeOf(create("Ana"));

        join(code.toLowerCase(), "  Luis ")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.code").value(code))
            .andExpect(jsonPath("$.you.name").value("Luis"))
            .andExpect(jsonPath("$.you.host").value(false))
            .andExpect(jsonPath("$.participants[*].name", contains("Ana", "Luis")));
    }

    @Test
    void participantsAreIdentifiedByARoomScopedCookieAndNothingElse() throws Exception {
        ResultActions created = create("Ana");
        String code = codeOf(created);

        String cookie = created.andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);

        assertThat(cookie)
            .startsWith("song-bingo=")
            .contains("Path=" + ROOMS + "/" + code, "HttpOnly", "SameSite=Strict")
            .doesNotContain("Max-Age", "Expires");
        assertThat(join(code, "Luis").andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE))
            .contains("Path=" + ROOMS + "/" + code)
            .isNotEqualTo(cookie);
    }

    @Test
    void anUnknownCodeIsRejectedWithAReason() throws Exception {
        join("ZZZZZZ", "Luis")
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.reason").value("room-not-found"))
            .andExpect(jsonPath("$.detail").value("There is no room with that code."));
    }

    @Test
    void aBlankNameIsRejected() throws Exception {
        String code = codeOf(create("Ana"));

        for (String body : new String[] { "{\"name\":\"   \"}", "{}" }) {
            mockMvc.perform(post(ROOMS + "/" + code + "/participants").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.reason").value("name-required"));
        }
        create("  ").andExpect(status().isBadRequest()).andExpect(jsonPath("$.reason").value("name-required"));
        join(code, "Luis").andExpect(jsonPath("$.participants[*].name", contains("Ana", "Luis")));
    }

    @Test
    void aNameOverTwentyCharactersIsRejected() throws Exception {
        create("a".repeat(20)).andExpect(status().isCreated());
        create("a".repeat(21)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.reason").value("name-too-long"));
    }

    @Test
    void aNameAlreadyUsedInTheRoomIsRejectedIgnoringCaseAndSpaces() throws Exception {
        String code = codeOf(create("Ana"));

        join(code, " aNA ")
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.reason").value("name-taken"));
        join(codeOf(create("Eva")), "Ana").andExpect(status().isCreated());
    }

    @Test
    void tooManyWrongCodesFromOneAddressAreThrottled() throws Exception {
        for (int i = 0; i < 30; i++) {
            guess("10.9.9.9").andExpect(status().isNotFound());
        }

        guess("10.9.9.9").andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.reason").value("too-many-attempts"));
    }

    @Test
    void aPhonesWrongCodesNeverBlockAnotherPhoneBehindTheProxy() throws Exception {
        String code = codeOf(create("Ana"));
        for (int i = 0; i < 30; i++) {
            proxied("127.0.0.1", "192.168.1.20", "ZZZZZZ", "Luis").andExpect(status().isNotFound());
        }

        proxied("127.0.0.1", "192.168.1.20", code, "Luis").andExpect(status().isTooManyRequests());
        proxied("127.0.0.1", "192.168.1.21", code, "Marta").andExpect(status().isCreated());
        proxied("0:0:0:0:0:0:0:1", "192.168.1.22", code, "Eva").andExpect(status().isCreated());
    }

    @Test
    void aPhoneCannotDodgeTheThrottleByNamingItsOwnAddress() throws Exception {
        // The proxy appends the real address after whatever the phone sent.
        for (int i = 0; i < 30; i++) {
            proxied("::1", "10.0.0." + i + ", 192.168.1.30", "ZZZZZZ", "Luis").andExpect(status().isNotFound());
        }

        proxied("::1", "10.0.1.1, 192.168.1.30", "ZZZZZZ", "Luis").andExpect(status().isTooManyRequests());
    }

    @Test
    void theForwardedAddressIsIgnoredUnlessTheProxyRunsOnThisComputer() throws Exception {
        for (int i = 0; i < 30; i++) {
            proxied("192.168.1.40", "10.0.2." + i, "ZZZZZZ", "Luis").andExpect(status().isNotFound());
        }

        proxied("192.168.1.40", "10.0.3.1", "ZZZZZZ", "Luis").andExpect(status().isTooManyRequests());
    }

    private ResultActions proxied(String remote, String forwardedFor, String code, String name) throws Exception {
        return mockMvc.perform(post(ROOMS + "/" + code + "/participants")
            .with(request -> {
                request.setRemoteAddr(remote);
                return request;
            })
            .header("X-Forwarded-For", forwardedFor)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"" + name + "\"}"));
    }

    private ResultActions guess(String address) throws Exception {
        return mockMvc.perform(post(ROOMS + "/ZZZZZZ/participants")
            .with(request -> {
                request.setRemoteAddr(address);
                return request;
            })
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Luis\"}"));
    }

    private ResultActions create(String name) throws Exception {
        return send(ROOMS, name);
    }

    private ResultActions join(String code, String name) throws Exception {
        return send(ROOMS + "/" + code + "/participants", name);
    }

    private ResultActions send(String path, String name) throws Exception {
        return mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"));
    }

    private static String codeOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.code");
    }
}
