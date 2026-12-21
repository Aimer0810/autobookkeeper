package com.autobookkeeper.api;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "autobookkeeper.api-token=test-token",
        "autobookkeeper.invite-code=test-invite",
        "autobookkeeper.ai.api-key=test-key",
        "autobookkeeper.demo.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:demo-disabled-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE"
})
class DemoDisabledTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void demoEndpointsAreOffByDefault() throws Exception {
        mockMvc.perform(get("/api/auth/demo-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
        mockMvc.perform(post("/api/auth/demo"))
                .andExpect(status().isNotFound());
    }
}
