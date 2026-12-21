package com.autobookkeeper.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Optional read-only demo account. Disabled unless {@code AUTOBOOKKEEPER_DEMO_ENABLED=true};
 * the account and its seeded ledger are created on startup.
 */
@ConfigurationProperties(prefix = "autobookkeeper.demo")
public record DemoProperties(Boolean enabled) {

    public DemoProperties {
        if (enabled == null) {
            enabled = false;
        }
    }
}
