package com.autobookkeeper.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Fail-fast startup check: every secret must come from the environment
 * (or config/application-local.yml for local development). Values are
 * never logged - only the names of missing variables are reported.
 */
@Component
public class SecretConfigValidator implements InitializingBean {

    private final Environment environment;

    public SecretConfigValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        List<String> missing = new ArrayList<>();
        if (!isConfigured(environment.getProperty("autobookkeeper.ai.api-key"))) {
            missing.add("VISION_API_KEY");
        }
        if (!StringUtils.hasText(environment.getProperty("autobookkeeper.api-token"))) {
            missing.add("AUTOBOOKKEEPER_API_TOKEN");
        }
        boolean hasInviteCode = StringUtils.hasText(environment.getProperty("autobookkeeper.invite-code"))
                || StringUtils.hasText(environment.getProperty("autobookkeeper.invite-codes"));
        if (!hasInviteCode) {
            missing.add("AUTOBOOKKEEPER_INVITE_CODE");
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Missing required secrets: " + String.join(", ", missing)
                    + ". Set them as environment variables (see .env.example) or, for local development, "
                    + "in config/application-local.yml (git-ignored).");
        }
    }

    private boolean isConfigured(String value) {
        return StringUtils.hasText(value) && !"{{API_KEY}}".equals(value.trim());
    }
}
