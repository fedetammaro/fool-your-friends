package io.github.fedetammaro.fyf.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The jar has fixed dates (1980) on every resource: with Last-Modified the
 * browser keeps an old index.html/app.js and the server answers 304 even after a
 * deploy. Without Last-Modified and with no-cache, browsers and CDNs always
 * fetch them again.
 */
@SpringBootTest
@AutoConfigureMockMvc
class StaticResourceCacheTest {

    @Autowired
    private MockMvc mvc;

    @Test
    void staticFilesAreNeverServedStale() throws Exception {
        for (String path : new String[] {"/index.html", "/js/app.js", "/css/style.css"}) {
            mvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-cache"))
                    .andExpect(header().doesNotExist("Last-Modified"));
        }
    }
}
