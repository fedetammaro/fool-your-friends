package io.github.fedetammaro.fyf.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The game language as it travels over HTTP: valid values reach the spectator, anything else is a 400. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GameLanguageTest {

    @Autowired
    private MockMvc mvc;

    private ResultActions postJson(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void acceptsKnownLanguagesOnly() throws Exception {
        String token = JsonPath.read(postJson("/api/auth/register", "{\"username\":\"lingua1\",\"password\":\"password123\"}")
                .andReturn().getResponse().getContentAsString(), "$.token");

        String code = JsonPath.read(postJson("/api/games", "{\"token\":\"" + token + "\",\"language\":\"en\"}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.code");
        mvc.perform(get("/api/games/" + code + "/spectate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lobby.language").value("en"));

        // The numbers are positions in the enum: Jackson takes them as languages unless told otherwise.
        for (String unknown : new String[] {"\"fr\"", "0", "\"0\""}) {
            postJson("/api/games", "{\"token\":\"" + token + "\",\"language\":" + unknown + "}")
                    .andExpect(status().isBadRequest());
        }
        postJson("/api/games", "{\"token\":\"" + token + "\"}").andExpect(status().isBadRequest());
    }
}
