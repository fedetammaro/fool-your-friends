package io.github.fedetammaro.fyf.config;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.util.FileSystemUtils;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.sql.Connection;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A jar started by hand must not lose its data at every restart: the default
 * profile saves to a file, the in-memory one is only for development and tests.
 */
class StorageProfileTest {

    private static final Path DATA_DIR = Path.of(System.getProperty("java.io.tmpdir"), "fyf-storage-test");

    @AfterAll
    static void deleteDataDir() throws Exception {
        FileSystemUtils.deleteRecursively(DATA_DIR);
    }

    @Test
    void defaultProfileIsTheFileDatabase() throws Exception {
        Object active = new YamlPropertySourceLoader()
                .load("main", new ClassPathResource("application.yml"))
                .get(0)
                .getProperty("spring.profiles.active");

        assertThat(String.valueOf(active)).isEqualTo("local");
    }

    @Nested
    @SpringBootTest
    @ActiveProfiles("local")
    @TestPropertySource(properties = "FYF_DATA_DIR=${java.io.tmpdir}/fyf-storage-test")
    class LocalProfile {

        @Autowired
        private DataSource dataSource;

        @Test
        void writesToAFile() throws Exception {
            try (Connection c = dataSource.getConnection()) {
                assertThat(c.getMetaData().getURL()).startsWith("jdbc:h2:file:").contains("fyf-storage-test");
            }
        }
    }

    @Nested
    @SpringBootTest
    class TestsRunInMemory {

        @Autowired
        private DataSource dataSource;

        @Test
        void usesTheDevProfile() throws Exception {
            try (Connection c = dataSource.getConnection()) {
                assertThat(c.getMetaData().getURL()).startsWith("jdbc:h2:mem:");
            }
        }
    }
}
