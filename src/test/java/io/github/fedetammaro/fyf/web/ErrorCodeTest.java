package io.github.fedetammaro.fyf.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The server answers with stable codes; the pages translate them, so every code needs a text in every language. */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "fyf.admin.password=correct-horse-battery")
class ErrorCodeTest {

    private static final Path SOURCES = Path.of("src/main/java");
    private static final Pattern THROWN = Pattern.compile(
            "(?:Exception|ErrorResponse)\\(\\s*\"([A-Z][A-Z0-9_]+)\"");

    @Autowired
    private MockMvc mvc;

    @Test
    void errorsCarryACode() throws Exception {
        mvc.perform(get("/api/games/ZZZZZ/spectate"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("GAME_NOT_FOUND"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody\",\"password\":\"password123\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    @Test
    void unreadableRequestsCarryACodeToo() throws Exception {
        for (String body : new String[] {"{not json", "{\"token\":\"x\",\"language\":\"fr\"}"}) {
            mvc.perform(post("/api/games").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        }
        String header = "X-Admin-Password";
        String password = "correct-horse-battery";
        mvc.perform(get("/api/admin/questions?language=fr").header(header, password))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(multipart("/api/admin/questions/upload")
                        .file(new MockMultipartFile("file", "q @@ a".getBytes())).header(header, password))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        mvc.perform(multipart("/api/admin/questions/upload").param("language", "it").header(header, password))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
    }

    @Test
    void everyCodeHasATextInEveryLanguage() throws IOException {
        Set<String> codes = new TreeSet<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher m = THROWN.matcher(Files.readString(file));
                while (m.find()) {
                    codes.add(m.group(1));
                }
            }
        }
        assertThat(codes).contains("GAME_NOT_FOUND", "ADMIN_OFF", "INVALID_REQUEST", "FILE_TOO_LARGE").hasSizeGreaterThan(20);

        String texts = script("app.js") + script("admin.js");
        assertThat(codes).allSatisfy(code ->
                assertThat(texts.split(Pattern.quote("\"error." + code + "\":"), -1).length - 1)
                        .as("texts for %s", code)
                        .isGreaterThanOrEqualTo(2));
    }

    private static String script(String name) throws IOException {
        return new ClassPathResource("static/js/" + name).getContentAsString(StandardCharsets.UTF_8);
    }
}
