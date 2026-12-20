package com.autobookkeeper.api;

import com.autobookkeeper.repository.TransactionRepository;
import com.autobookkeeper.security.RateLimitService;
import com.autobookkeeper.user.AppUser;
import com.autobookkeeper.user.AppUserRepository;
import com.autobookkeeper.user.AuthSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Base64;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "autobookkeeper.api-token=test-token",
        "autobookkeeper.invite-code=join-test",
        "autobookkeeper.ai.api-key=test-key",
        "autobookkeeper.security.login-per-username=2",
        "autobookkeeper.security.login-per-ip=100",
        "autobookkeeper.security.process-per-user=2",
        "autobookkeeper.security.process-per-ip=100",
        "spring.datasource.url=jdbc:h2:mem:rate-limit-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
class RateLimitTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RateLimitService rateLimitService;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @BeforeEach
    void reset() {
        rateLimitService.reset();
        transactionRepository.deleteAll();
        authSessionRepository.deleteAll();
        appUserRepository.deleteAll();
    }

    @Test
    void loginIsLimitedPerUsernameWith429AndRetryAfter() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"target\",\"password\":\"wrongpass\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"TARGET\",\"password\":\"wrongpass\"}"))
                .andExpect(status().isUnauthorized());

        // Third attempt for the same account is rejected regardless of password.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"target\",\"password\":\"wrongpass\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error").value("Too many requests"));

        // A different account from the same IP is unaffected.
        mockMvc.perform(post("/api/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"other\",\"password\":\"wrongpass\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void processIsLimitedPerAccount() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"heavyuser\",\"password\":\"secret123\",\"inviteCode\":\"join-test\"}"))
                .andExpect(status().isOk());
        AppUser user = appUserRepository.findByUsername("heavyuser").orElseThrow();
        String body = "{\"imageBase64\":\"" + Base64.getEncoder().encodeToString("x".getBytes()) + "\"}";

        // Invalid base64 is rejected by the controller, but still counts as an attempt.
        mockMvc.perform(post("/api/process").header("X-API-Token", user.getApiToken())
                        .contentType(APPLICATION_JSON).content("{\"imageBase64\":\"not-base64!\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/process").header("X-API-Token", user.getApiToken())
                        .contentType(APPLICATION_JSON).content("{\"imageBase64\":\"not-base64!\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/process").header("X-API-Token", user.getApiToken())
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }
}
