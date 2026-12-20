package com.autobookkeeper.api;

import com.autobookkeeper.repository.TransactionRepository;
import com.autobookkeeper.user.AppUser;
import com.autobookkeeper.user.AppUserRepository;
import com.autobookkeeper.user.AuthSessionRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "autobookkeeper.api-token=test-token",
        "autobookkeeper.invite-code=join-test",
        "autobookkeeper.ai.api-key=test-key",
        "spring.datasource.url=jdbc:h2:mem:session-auth-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
class SessionAuthTest {

    private static final String COOKIE = "ab_session";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AppUserRepository appUserRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AuthSessionRepository authSessionRepository;

    @BeforeEach
    void cleanDatabase() {
        transactionRepository.deleteAll();
        authSessionRepository.deleteAll();
        appUserRepository.deleteAll();
    }

    @Test
    void loginIssuesHttpOnlySessionCookieThatAuthorizesApi() throws Exception {
        register("cookieuser", "secret123");

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"cookieuser\",\"password\":\"secret123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("cookieuser"))
                .andReturn();

        String setCookie = login.getResponse().getHeader("Set-Cookie");
        assertThat(setCookie).contains(COOKIE + "=").contains("HttpOnly").contains("SameSite=Lax");
        Cookie sessionCookie = login.getResponse().getCookie(COOKIE);
        assertThat(sessionCookie).isNotNull();
        assertThat(sessionCookie.getValue()).isNotBlank();

        mockMvc.perform(get("/api/auth/profile").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("cookieuser"));
        mockMvc.perform(get("/api/transactions").cookie(sessionCookie))
                .andExpect(status().isOk());

        // Only the hash is persisted, never the cookie value itself.
        // Two sessions exist: one from register(), one from login().
        assertThat(authSessionRepository.count()).isEqualTo(2);
        assertThat(authSessionRepository.findAll())
                .allSatisfy(session -> assertThat(session.getTokenHash()).hasSize(64));
        assertThat(authSessionRepository.findAll())
                .noneMatch(session -> session.getTokenHash().equals(sessionCookie.getValue()));
    }

    @Test
    void logoutRevokesSessionAndClearsCookie() throws Exception {
        register("logoutuser", "secret123");
        Cookie cookie = login("logoutuser", "secret123");

        mockMvc.perform(post("/api/auth/logout").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"));

        mockMvc.perform(get("/api/auth/profile").cookie(cookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/transactions").cookie(cookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidSessionCookieIsRejected() throws Exception {
        register("bogususer", "secret123");
        mockMvc.perform(get("/api/transactions").cookie(new Cookie(COOKIE, "not-a-session")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changePasswordRevokesAllWebSessionsButKeepsDeviceToken() throws Exception {
        AppUser user = register("pwuser", "secret123");
        Cookie cookie = login("pwuser", "secret123");

        mockMvc.perform(post("/api/auth/change-password")
                        .cookie(cookie)
                        .contentType(APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong-old\",\"newPassword\":\"newsecret456\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/auth/change-password")
                        .cookie(cookie)
                        .contentType(APPLICATION_JSON)
                        .content("{\"currentPassword\":\"secret123\",\"newPassword\":\"newsecret456\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/auth/profile").cookie(cookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/transactions").header("X-API-Token", user.getApiToken()))
                .andExpect(status().isOk());

        MvcResult reLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"pwuser\",\"password\":\"secret123\"}"))
                .andExpect(status().isUnauthorized())
                .andReturn();
        assertThat(reLogin.getResponse().getStatus()).isEqualTo(401);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"pwuser\",\"password\":\"newsecret456\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void rotatedDeviceTokenInvalidatesOldOne() throws Exception {
        AppUser user = register("rotateuser", "secret123");
        String oldToken = user.getApiToken();
        Cookie cookie = login("rotateuser", "secret123");

        MvcResult rotation = mockMvc.perform(post("/api/auth/token/rotate").cookie(cookie))
                .andExpect(status().isOk())
                .andReturn();
        String body = rotation.getResponse().getContentAsString();
        String newToken = body.replaceAll(".*\"token\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        assertThat(newToken).startsWith("ak_").isNotEqualTo(oldToken);

        mockMvc.perform(get("/api/transactions").header("X-API-Token", oldToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/transactions").header("X-API-Token", newToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/auth/profile").header("X-API-Token", newToken))
                .andExpect(status().isOk());
    }

    @Test
    void deviceTokenWithoutDatabaseAccountCannotReadProfile() throws Exception {
        mockMvc.perform(get("/api/auth/profile").header("X-API-Token", "test-token"))
                .andExpect(status().isUnauthorized());
    }

    private AppUser register(String username, String password) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\",\"inviteCode\":\"join-test\"}"))
                .andExpect(status().isOk());
        return appUserRepository.findByUsername(username).orElseThrow();
    }

    private Cookie login(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie(COOKIE);
        assertThat(cookie).isNotNull();
        return cookie;
    }

}
