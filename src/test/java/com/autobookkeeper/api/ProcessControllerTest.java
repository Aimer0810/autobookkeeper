package com.autobookkeeper.api;

import com.autobookkeeper.repository.TransactionRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Base64;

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
        "autobookkeeper.user-tokens=alice:alice-token,bob:bob-token",
        "autobookkeeper.invite-code=test-invite",
        "autobookkeeper.ai.api-key=test-key",
        "autobookkeeper.ai.max-retries=0",
        "spring.datasource.url=jdbc:h2:mem:process-controller-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
class ProcessControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TransactionRepository transactionRepository;

    @BeforeEach
    void cleanDatabase() {
        transactionRepository.deleteAll();
    }

    @Test
    void rejectsMissingApiTokenWhenConfigured() throws Exception {
        mockMvc.perform(post("/api/process")
                        .contentType(APPLICATION_JSON)
                        .content("{\"imageBase64\":\"" + Base64.getEncoder().encodeToString("test".getBytes()) + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsInvalidBase64() throws Exception {
        mockMvc.perform(post("/api/process")
                        .header("X-API-Token", "test-token")
                        .contentType(APPLICATION_JSON)
                        .content("{\"imageBase64\":\"not-base64!\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void processesValidBase64Image() throws Exception {
        String base64 = Base64.getEncoder().encodeToString("fake-image".getBytes());

        mockMvc.perform(post("/api/process")
                        .header("X-API-Token", "test-token")
                        .contentType(APPLICATION_JSON)
                        .content("{\"imageBase64\":\"" + base64 + "\",\"source\":\"ios-shortcuts\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").exists())
                .andExpect(jsonPath("$.needsReview").value(true));
    }

    @Test
    void storesProcessedTransactionForCurrentUserToken() throws Exception {
        String base64 = Base64.getEncoder().encodeToString("fake-image".getBytes());

        mockMvc.perform(post("/api/process")
                        .header("X-API-Token", "alice-token")
                        .contentType(APPLICATION_JSON)
                        .content("{\"imageBase64\":\"" + base64 + "\",\"source\":\"ios-shortcuts\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").exists());

        mockMvc.perform(get("/api/transactions")
                        .header("X-API-Token", "alice-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));

        mockMvc.perform(get("/api/transactions")
                        .header("X-API-Token", "bob-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void processesBase64ImageWithLineBreaks() throws Exception {
        String base64 = Base64.getEncoder().encodeToString("fake-image".getBytes());
        String base64WithLineBreak = base64.substring(0, 4) + "\\n" + base64.substring(4);

        mockMvc.perform(post("/api/process")
                        .header("X-API-Token", "test-token")
                        .contentType(APPLICATION_JSON)
                        .content("{\"imageBase64\":\"" + base64WithLineBreak + "\",\"source\":\"ios-shortcuts\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transactionId").exists())
                .andExpect(jsonPath("$.needsReview").value(true));
    }

    @Test
    void rejectsTransactionListWithoutApiTokenWhenConfigured() throws Exception {
        mockMvc.perform(get("/api/transactions"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void allowsTransactionListWithApiTokenWhenConfigured() throws Exception {
        mockMvc.perform(get("/api/transactions")
                        .header("X-API-Token", "test-token"))
                .andExpect(status().isOk());
    }

    @Test
    void duplicateScreenshotReturnsExistingTransactionWithoutCallingAiAgain() throws Exception {
        String base64 = Base64.getEncoder().encodeToString("same-screenshot-bytes".getBytes());
        String body = "{\"imageBase64\":\"" + base64 + "\",\"source\":\"ios-shortcuts\"}";

        MvcResult first = mockMvc.perform(post("/api/process")
                        .header("X-API-Token", "test-token")
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        Number firstId = JsonPath.read(first.getResponse().getContentAsString(), "$.transactionId");

        MvcResult second = mockMvc.perform(post("/api/process")
                        .header("X-API-Token", "test-token")
                        .contentType(APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        Number secondId = JsonPath.read(second.getResponse().getContentAsString(), "$.transactionId");

        assertThat(secondId.longValue()).isEqualTo(firstId.longValue());
        assertThat(transactionRepository.count()).isEqualTo(1);
        assertThat(transactionRepository.findAll().get(0).getImageHash()).hasSize(64);
    }

    @Test
    void sameScreenshotFromDifferentOwnerCreatesSeparateTransaction() throws Exception {
        String base64 = Base64.getEncoder().encodeToString("shared-screenshot".getBytes());
        String body = "{\"imageBase64\":\"" + base64 + "\",\"source\":\"ios-shortcuts\"}";

        mockMvc.perform(post("/api/process").header("X-API-Token", "alice-token")
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/process").header("X-API-Token", "bob-token")
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk());

        assertThat(transactionRepository.count()).isEqualTo(2);
    }
}
