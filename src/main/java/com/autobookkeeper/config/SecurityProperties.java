package com.autobookkeeper.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "autobookkeeper.security")
public record SecurityProperties(
        String sessionCookieName,
        long sessionTtlHours,
        Boolean rateLimitEnabled,
        int rateLimitWindowSeconds,
        int loginPerIp,
        int loginPerUsername,
        int registerPerIp,
        int processPerUser,
        int processPerIp
) {

    public SecurityProperties {
        if (sessionCookieName == null || sessionCookieName.isBlank()) {
            sessionCookieName = "ab_session";
        }
        if (sessionTtlHours <= 0) {
            sessionTtlHours = 24 * 7;
        }
        if (rateLimitEnabled == null) {
            rateLimitEnabled = true;
        }
        if (rateLimitWindowSeconds <= 0) {
            rateLimitWindowSeconds = 300;
        }
        if (loginPerIp <= 0) {
            loginPerIp = 30;
        }
        if (loginPerUsername <= 0) {
            loginPerUsername = 10;
        }
        if (registerPerIp <= 0) {
            registerPerIp = 30;
        }
        if (processPerUser <= 0) {
            processPerUser = 30;
        }
        if (processPerIp <= 0) {
            processPerIp = 120;
        }
    }
}
