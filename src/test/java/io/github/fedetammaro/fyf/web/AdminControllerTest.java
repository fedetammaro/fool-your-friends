package io.github.fedetammaro.fyf.web;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.util.LinkedMultiValueMap;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The password travels in the {@value #HEADER} header, never in the URL: URLs
 * end up in proxy logs.
 */
class AdminControllerTest {

    private static final String HEADER = "X-Admin-Password";
    private static final String PASSWORD = "correct-horse-battery";
    private static final String QUESTIONS = "/api/admin/questions";

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @TestPropertySource(properties = "fyf.admin.password=" + PASSWORD)
    class Enabled {

        @Autowired
        private MockMvc mvc;

        @Test
        void listRequiresThePassword() throws Exception {
            mvc.perform(get(QUESTIONS)).andExpect(status().isUnauthorized());
            mvc.perform(get(QUESTIONS).header(HEADER, "   ")).andExpect(status().isUnauthorized());
            mvc.perform(get(QUESTIONS).header(HEADER, "wrong-password!")).andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value("Password admin errata"));
            mvc.perform(get(QUESTIONS).header(HEADER, PASSWORD))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items").isArray())
                    .andExpect(jsonPath("$.totalItems").isNumber());
        }

        @Test
        void wrongPasswordIsCheckedBeforeTheBody() throws Exception {
            mvc.perform(post(QUESTIONS).header(HEADER, "wrong-password!")
                            .contentType(MediaType.APPLICATION_JSON).content("{not json"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void addThenDelete() throws Exception {
            String body = mvc.perform(post(QUESTIONS).header(HEADER, PASSWORD)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"text\":\"Domanda di prova del controller?\",\"correctAnswer\":\"sì\",\"language\":\"it\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.text").value("Domanda di prova del controller?"))
                    .andExpect(jsonPath("$.language").value("it"))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            long id = ((Number) JsonPath.read(body, "$.id")).longValue();

            mvc.perform(delete(QUESTIONS + "/" + id).header(HEADER, PASSWORD)).andExpect(status().isNoContent());
            mvc.perform(delete(QUESTIONS + "/" + id).header(HEADER, PASSWORD)).andExpect(status().isNotFound());
        }

        @Test
        void addRejectsInvalidInput() throws Exception {
            mvc.perform(post(QUESTIONS).header(HEADER, PASSWORD)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"text\":\"\",\"correctAnswer\":\"sì\",\"language\":\"it\"}"))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void languageMustBeAKnownOne() throws Exception {
            for (String language : new String[] {"", ",\"language\":\"fr\""}) {
                mvc.perform(post(QUESTIONS).header(HEADER, PASSWORD).contentType(MediaType.APPLICATION_JSON)
                                .content("{\"text\":\"q\",\"correctAnswer\":\"a\"" + language + "}"))
                        .andExpect(status().isBadRequest());
            }
            MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "q @@ a".getBytes());
            mvc.perform(multipart(QUESTIONS + "/upload").file(file).header(HEADER, PASSWORD))
                    .andExpect(status().isBadRequest());
            mvc.perform(multipart(QUESTIONS + "/upload").file(file).param("language", "fr").header(HEADER, PASSWORD))
                    .andExpect(status().isBadRequest());
            mvc.perform(get(QUESTIONS).param("language", "fr").header(HEADER, PASSWORD))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void listFiltersByLanguage() throws Exception {
            mvc.perform(get(QUESTIONS).param("language", "en").header(HEADER, PASSWORD))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[*].language", everyItem(is("en"))))
                    .andExpect(jsonPath("$.totalItems").value(25));
        }

        @Test
        void uploadReportsCounts() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "domande.txt", "text/plain",
                    "Domanda caricata dal test? @@ b\nrotta".getBytes(StandardCharsets.UTF_8));

            mvc.perform(multipart(QUESTIONS + "/upload").file(file).param("language", "it").header(HEADER, PASSWORD))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.added").value(1))
                    .andExpect(jsonPath("$.duplicates").value(0))
                    .andExpect(jsonPath("$.invalidLines[0]").value(2));
        }

        @Test
        void uploadRejectsNonUtf8() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "domande.txt", "text/plain",
                    "perché @@ sì".getBytes(StandardCharsets.ISO_8859_1));

            mvc.perform(multipart(QUESTIONS + "/upload").file(file).param("language", "it").header(HEADER, PASSWORD))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("UTF-8")));
        }

        @Test
        void adminPageIsServedAndNeverStale() throws Exception {
            mvc.perform(get("/admin")).andExpect(forwardedUrl("/admin.html"));
            for (String path : new String[] {"/admin.html", "/js/admin.js"}) {
                mvc.perform(get(path))
                        .andExpect(status().isOk())
                        .andExpect(header().string("Cache-Control", "no-cache"))
                        .andExpect(header().doesNotExist("Last-Modified"));
            }
        }
    }

    /** The 1 MB limit is enforced by the real server: MockMvc does not go through the multipart parser. */
    @Nested
    @SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
    @TestPropertySource(properties = "fyf.admin.password=" + PASSWORD)
    class RealServer {

        @Autowired
        private TestRestTemplate rest;

        @Test
        void uploadRejectsFilesOver1MB() {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.MULTIPART_FORM_DATA);
            headers.set(HEADER, PASSWORD);
            LinkedMultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
            parts.add("file", new ByteArrayResource(new byte[1024 * 1024 + 1]) {
                @Override
                public String getFilename() {
                    return "grande.txt";
                }
            });

            ResponseEntity<String> response = rest.postForEntity(
                    QUESTIONS + "/upload?language=it", new HttpEntity<>(parts, headers), String.class);

            assertThat(response.getStatusCode().value()).isEqualTo(413);
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    class Disabled {

        @Autowired
        private MockMvc mvc;

        @Test
        void everyEndpointIs404() throws Exception {
            MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", "a @@ b".getBytes());
            mvc.perform(get(QUESTIONS).header(HEADER, PASSWORD)).andExpect(status().isNotFound());
            mvc.perform(post(QUESTIONS).header(HEADER, PASSWORD)
                    .contentType(MediaType.APPLICATION_JSON).content("{not json")).andExpect(status().isNotFound());
            mvc.perform(multipart(QUESTIONS + "/upload").file(file).param("language", "it").header(HEADER, PASSWORD))
                    .andExpect(status().isNotFound());
            mvc.perform(delete(QUESTIONS + "/1").header(HEADER, PASSWORD)).andExpect(status().isNotFound());
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @TestPropertySource(properties = "fyf.admin.password=short")
    class TooShort {

        @Autowired
        private MockMvc mvc;

        @Test
        void tooShortPasswordDisablesAdmin() throws Exception {
            mvc.perform(get(QUESTIONS).header(HEADER, "short")).andExpect(status().isNotFound());
        }
    }
}
