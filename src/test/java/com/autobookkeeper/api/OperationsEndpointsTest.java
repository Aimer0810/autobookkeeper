package com.autobookkeeper.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "autobookkeeper.api-token=test-token",
        "autobookkeeper.invite-code=test-invite",
        "autobookkeeper.ai.api-key=test-key",
        "autobookkeeper.ai.endpoint=http://localhost:1/v1/chat/completions",
        "spring.datasource.url=jdbc:h2:mem:operations-endpoints-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
class OperationsEndpointsTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void actuatorHealthIsPublicButMetricsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/metrics").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names").isArray());
    }

    @Test
    void openApiDocsAreProtectedAndDescribeTheApi() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/v3/api-docs").header("X-API-Token", "test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("AutoBookkeeper API"))
                .andExpect(jsonPath("$.paths['/api/process']").exists())
                .andExpect(jsonPath("$.paths['/api/transactions/summary']").exists());

        mockMvc.perform(get("/swagger-ui/index.html").header("X-API-Token", "test-token"))
                .andExpect(status().isOk());
    }

    @Test
    void healthExposesBuildVersionAndCommit() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.version").isNotEmpty())
                .andExpect(jsonPath("$.commit").value(org.hamcrest.Matchers.not("unknown")))
                .andExpect(jsonPath("$.buildTime").value(org.hamcrest.Matchers.not("unknown")))
                .andExpect(jsonPath("$.ai.apiKeyConfigured").value(true));
    }
}
