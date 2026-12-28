package dev.ndchristmas.api.games;

import static org.hamcrest.Matchers.hasEntry;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class GameCatalogControllerTests {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void listsRegisteredMinigamesAsJson() throws Exception {
        mockMvc.perform(get("/api/games"))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$").isArray());
    }

    @Test
    void listsSongBingoWithoutAPlayerMaximum() throws Exception {
        mockMvc.perform(get("/api/games"))
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").value("MG-001"))
            .andExpect(jsonPath("$[0].slug").value("christmas-song-bingo"))
            .andExpect(jsonPath("$[0].title").value("Christmas Song Bingo"))
            .andExpect(jsonPath("$[0].minPlayers").value(3))
            .andExpect(jsonPath("$[0]", hasEntry("maxPlayers", null)));
    }
}
