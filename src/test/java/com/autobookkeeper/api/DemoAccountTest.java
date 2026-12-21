package com.autobookkeeper.api;

import com.autobookkeeper.domain.Transaction;
import com.autobookkeeper.repository.TransactionRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "autobookkeeper.api-token=test-token",
        "autobookkeeper.invite-code=test-invite",
        "autobookkeeper.ai.api-key=test-key",
        "autobookkeeper.ai.max-retries=0",
        "autobookkeeper.demo.enabled=true",
        "spring.datasource.url=jdbc:h2:mem:demo-account-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
class DemoAccountTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    void demoStatusIsPublicAndEnabled() throws Exception {
        mockMvc.perform(get("/api/auth/demo-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void demoLoginIssuesSessionForSeededReadOnlyAccount() throws Exception {
        MvcResult login = mockMvc.perform(post("/api/auth/demo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("demo"))
                .andReturn();
        Cookie session = login.getResponse().getCookie("ab_session");
        assertThat(session).isNotNull();
        assertThat(session.isHttpOnly()).isTrue();

        mockMvc.perform(get("/api/auth/profile").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("demo"))
                .andExpect(jsonPath("$.demo").value(true));

        MvcResult list = mockMvc.perform(get("/api/transactions?page=0&size=1").cookie(session))
                .andExpect(status().isOk())
                .andReturn();
        Number total = JsonPath.read(list.getResponse().getContentAsString(), "$.totalElements");
        assertThat(total.longValue()).isGreaterThan(100);

        List<Transaction> demoRows = transactionRepository.findByOwnerKey("demo");
        assertThat(demoRows).extracting(Transaction::getCategory).contains("餐饮", "交通", "住房", "收入");
        assertThat(demoRows).allSatisfy(tx -> assertThat(tx.getMerchant()).isNotBlank());

        // Read-only: every write endpoint is rejected for the demo session.
        Long anyId = demoRows.get(0).getId();
        mockMvc.perform(patch("/api/transactions/" + anyId)
                        .cookie(session)
                        .contentType(APPLICATION_JSON)
                        .content("{\"merchant\":\"hack\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/process")
                        .cookie(session)
                        .contentType(APPLICATION_JSON)
                        .content("{\"imageBase64\":\"aGVsbG8=\",\"source\":\"test\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auth/token/rotate").cookie(session))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/auth/change-password")
                        .cookie(session)
                        .contentType(APPLICATION_JSON)
                        .content("{\"currentPassword\":\"x\",\"newPassword\":\"yyyyyy\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/transactions/" + anyId).cookie(session))
                .andExpect(status().isOk());
    }
}
