package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.web.AdminUnauthorizedException;
import org.junit.jupiter.api.Test;

import java.util.NoSuchElementException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminAccessTest {

    private static final String PASSWORD = "correct-horse-battery";

    @Test
    void disabledWhenUnset() {
        AdminAccess access = new AdminAccess("");

        assertThat(access.isEnabled()).isFalse();
        assertThatThrownBy(() -> access.check("x")).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void disabledWhenTooShort() {
        assertThat(new AdminAccess("elevenchars").isEnabled()).isFalse();
        assertThat(new AdminAccess("twelve-chars").isEnabled()).isTrue();
    }

    @Test
    void acceptsTheRightPassword() {
        AdminAccess access = new AdminAccess(PASSWORD);

        assertThatCode(() -> access.check(PASSWORD)).doesNotThrowAnyException();
    }

    @Test
    void rejectsWrongBlankOrMissing() {
        AdminAccess access = new AdminAccess(PASSWORD);

        for (String supplied : new String[] {"wrong", "", "   ", null, PASSWORD + " "}) {
            assertThatThrownBy(() -> access.check(supplied))
                    .as("password %s", supplied)
                    .isInstanceOf(AdminUnauthorizedException.class)
                    .hasMessage("Password admin errata");
        }
    }
}
