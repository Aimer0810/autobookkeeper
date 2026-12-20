package com.autobookkeeper.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "autobookkeeper")
public record AutoBookkeeperProperties(
        String apiToken,
        String userTokens,
        String inviteCode,
        String inviteCodes,
        Ai ai,
        Privacy privacy
) {

    public record Ai(String provider, String apiKey, int timeoutMs, String endpoint, String model) {
        public Ai(String provider, String apiKey, int timeoutMs) {
            this(provider, apiKey, timeoutMs, "https://api.siliconflow.cn/v1/chat/completions", "Qwen/Qwen3-VL-30B-A3B-Instruct");
        }

        public Ai(String provider, String apiKey, int timeoutMs, String endpoint) {
            this(provider, apiKey, timeoutMs, endpoint, "Qwen/Qwen3-VL-30B-A3B-Instruct");
        }
    }

    public record Privacy(boolean persistOriginalImage, boolean redactLogs) {
    }
}
