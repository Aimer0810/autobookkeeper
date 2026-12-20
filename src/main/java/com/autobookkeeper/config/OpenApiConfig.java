package com.autobookkeeper.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI autoBookkeeperOpenAPI() {
        return new OpenAPI().info(new Info()
                .title("AutoBookkeeper API")
                .version("0.1.0")
                .description("AI screenshot bookkeeping API: device X-API-Token for Shortcuts, HttpOnly session cookie for the web UI."));
    }
}
