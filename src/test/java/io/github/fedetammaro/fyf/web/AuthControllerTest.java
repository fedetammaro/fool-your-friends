package io.github.fedetammaro.fyf.web;

import io.github.fedetammaro.fyf.model.Account;
import io.github.fedetammaro.fyf.service.AccountStatsService;
import io.github.fedetammaro.fyf.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The session token travels in a header, never in the URL: URLs end up in the
 * logs of reverse proxies and CDNs, and the token does not expire.
 */
class AuthControllerTest {

    private final AuthService authService = mock(AuthService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new AuthController(authService, mock(AccountStatsService.class)))
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void meReadsTheTokenFromTheHeader() throws Exception {
        Account account = new Account("alice", "hash");
        account.setAuthToken("secret-token");
        when(authService.requireAccount("secret-token")).thenReturn(account);

        mvc.perform(get("/api/auth/me").header("X-Auth-Token", "secret-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("alice"));
    }

    @Test
    void tokenInTheQueryStringIsIgnored() throws Exception {
        when(authService.requireAccount(null)).thenThrow(new IllegalStateException("Devi effettuare l'accesso"));

        mvc.perform(get("/api/auth/me").param("token", "secret-token"))
                .andExpect(status().isBadRequest());
    }
}
