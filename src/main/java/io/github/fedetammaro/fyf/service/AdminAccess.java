package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.web.AdminUnauthorizedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.NoSuchElementException;

/**
 * Access to the admin page: a single password, chosen by whoever installs the
 * app through {@code FYF_ADMIN_PASSWORD}. There is no equivalent in the original
 * bot, where questions were only loaded with the import script.
 * <p>
 * Without a password (or with one shorter than {@value #MIN_LENGTH} characters)
 * the admin is off and answers as if it did not exist: a new installation never
 * exposes an admin page with an empty or weak password.
 */
@Component
public class AdminAccess {

    static final int MIN_LENGTH = 12;

    private static final Logger log = LoggerFactory.getLogger(AdminAccess.class);

    private final byte[] passwordHash;

    public AdminAccess(@Value("${fyf.admin.password:}") String password) {
        boolean longEnough = password != null && password.length() >= MIN_LENGTH;
        if (password != null && !password.isEmpty() && !longEnough) {
            log.warn("FYF_ADMIN_PASSWORD è più corta di {} caratteri: pagina admin disattivata", MIN_LENGTH);
        }
        this.passwordHash = longEnough ? sha256(password) : null;
    }

    public boolean isEnabled() {
        return passwordHash != null;
    }

    /**
     * @throws NoSuchElementException if the admin is off (404 response)
     * @throws AdminUnauthorizedException if the password is missing or wrong
     *         (401 response)
     */
    public void check(String suppliedPassword) {
        if (!isEnabled()) {
            throw new NoSuchElementException("Pagina non trovata");
        }
        // Constant-time comparison of the hashes: neither the content nor the length leaks
        // through timing.
        if (suppliedPassword == null || !MessageDigest.isEqual(passwordHash, sha256(suppliedPassword))) {
            throw new AdminUnauthorizedException("Password admin errata");
        }
    }

    private static byte[] sha256(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 non disponibile nella JVM", e);
        }
    }
}
