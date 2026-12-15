package io.github.fedetammaro.fyf.service;

import io.github.fedetammaro.fyf.dto.rest.AuthResponse;
import io.github.fedetammaro.fyf.model.Account;
import io.github.fedetammaro.fyf.repository.AccountRepository;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.NoSuchElementException;

/**
 * Registration/login. Replaces the original bot's "Telegram chat ID" identity:
 * here the account is explicit (username + password) because the same person has
 * to be recognized across devices/browsers and over time, something Telegram
 * gave for free by keeping the link in memory.
 * <p>
 * The token is opaque and regenerated at every login (which invalidates the
 * previous one): no expiry/refresh, in keeping with the scale of this project —
 * a group of friends, not a multi-tenant system.
 */
@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    public AuthResponse register(String username, String password) {
        String normalized = validateUsername(username);
        validatePassword(password);

        if (accountRepository.findByUsernameIgnoreCase(normalized).isPresent()) {
            throw new IllegalStateException("Username già in uso, scegline un altro");
        }

        Account account = new Account(normalized, passwordEncoder.encode(password));
        account.setAuthToken(generateToken());
        accountRepository.save(account);

        return new AuthResponse(account.getAuthToken(), account.getUsername());
    }

    public AuthResponse login(String username, String password) {
        Account account = accountRepository.findByUsernameIgnoreCase(validateUsername(username))
                .orElseThrow(() -> new NoSuchElementException("Username o password errati"));

        if (!passwordEncoder.matches(password, account.getPasswordHash())) {
            throw new NoSuchElementException("Username o password errati");
        }

        account.setAuthToken(generateToken());
        accountRepository.save(account);

        return new AuthResponse(account.getAuthToken(), account.getUsername());
    }

    public Account requireAccount(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("Devi effettuare l'accesso");
        }
        return accountRepository.findByAuthToken(token)
                .orElseThrow(() -> new IllegalStateException("Sessione scaduta: rifai l'accesso"));
    }

    private String validateUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Il nome utente non può essere vuoto");
        }
        String trimmed = username.trim();
        if (trimmed.length() < 3 || trimmed.length() > 24) {
            throw new IllegalArgumentException("Il nome utente deve avere tra 3 e 24 caratteri");
        }
        return trimmed;
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 4) {
            throw new IllegalArgumentException("La password deve avere almeno 4 caratteri");
        }
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
