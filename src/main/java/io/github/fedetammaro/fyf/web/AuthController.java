package io.github.fedetammaro.fyf.web;

import io.github.fedetammaro.fyf.dto.rest.AuthResponse;
import io.github.fedetammaro.fyf.dto.rest.LoginRequest;
import io.github.fedetammaro.fyf.dto.rest.RegisterRequest;
import io.github.fedetammaro.fyf.dto.rest.StatsDto;
import io.github.fedetammaro.fyf.model.Account;
import io.github.fedetammaro.fyf.service.AccountStatsService;
import io.github.fedetammaro.fyf.service.AuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final AccountStatsService accountStatsService;

    public AuthController(AuthService authService, AccountStatsService accountStatsService) {
        this.authService = authService;
        this.accountStatsService = accountStatsService;
    }

    @PostMapping("/register")
    public AuthResponse register(@RequestBody RegisterRequest request) {
        return authService.register(request.username(), request.password());
    }

    @PostMapping("/login")
    public AuthResponse login(@RequestBody LoginRequest request) {
        return authService.login(request.username(), request.password());
    }

    /**
     * The token comes in a header and not as a URL parameter: URLs end up in the
     * logs of reverse proxies and CDNs, and the token does not expire. If it is
     * missing, {@link AuthService#requireAccount} answers "Devi effettuare
     * l'accesso" (you must log in).
     */
    private static final String TOKEN_HEADER = "X-Auth-Token";

    /** Used by the client at startup to check whether the saved token is still valid. */
    @GetMapping("/me")
    public AuthResponse me(@RequestHeader(value = TOKEN_HEADER, required = false) String token) {
        Account account = authService.requireAccount(token);
        return new AuthResponse(account.getAuthToken(), account.getUsername());
    }

    @GetMapping("/stats")
    public StatsDto stats(@RequestHeader(value = TOKEN_HEADER, required = false) String token) {
        return accountStatsService.getStats(token);
    }
}
