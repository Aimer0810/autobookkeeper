package com.autobookkeeper.api;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.GitProperties;
import org.springframework.core.env.Environment;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class HealthController {

    private final Environment environment;
    private final String version;
    private final String commit;
    private final String buildTime;

    public HealthController(Environment environment,
                            @Value("${autobookkeeper.version:0.1.0}") String version,
                            @Value("${autobookkeeper.build.commit:${GIT_COMMIT:unknown}}") String commit,
                            @Value("${autobookkeeper.build.time:${BUILD_TIME:unknown}}") String buildTime,
                            ObjectProvider<GitProperties> gitPropertiesProvider) {
        this.environment = environment;
        this.version = version;
        String resolvedCommit = commit;
        String resolvedBuildTime = buildTime;
        GitProperties git = gitPropertiesProvider.getIfAvailable();
        if (git != null) {
            // InfoProperties strips the leading "git." from keys.
            String shortId = git.getShortCommitId();
            String fullId = git.get("commit.id.full");
            if (shortId != null && !shortId.isBlank()) {
                resolvedCommit = shortId;
            } else if (fullId != null && !fullId.isBlank()) {
                resolvedCommit = fullId.length() > 7 ? fullId.substring(0, 7) : fullId;
            }
            String gitBuildTime = git.get("build.time");
            if (gitBuildTime != null && !gitBuildTime.isBlank()) {
                resolvedBuildTime = gitBuildTime.matches("\\d+")
                        ? Instant.ofEpochMilli(Long.parseLong(gitBuildTime)).toString()
                        : gitBuildTime;
            }
        }
        this.commit = resolvedCommit;
        this.buildTime = resolvedBuildTime;
    }

    @GetMapping("/health")
    public Map<String, Object> health() {
        List<String> profiles = Arrays.asList(environment.getActiveProfiles());
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "UP");
        body.put("version", version);
        body.put("commit", commit);
        body.put("buildTime", buildTime);
        body.put("profiles", profiles);
        body.put("ai", aiHealth());
        return body;
    }

    private Map<String, Object> aiHealth() {
        String apiKey = environment.getProperty("autobookkeeper.ai.api-key");
        Map<String, Object> ai = new LinkedHashMap<>();
        ai.put("apiKeyConfigured", apiKey != null && !apiKey.isBlank() && !"{{API_KEY}}".equals(apiKey));
        ai.put("endpoint", environment.getProperty("autobookkeeper.ai.endpoint", ""));
        ai.put("model", environment.getProperty("autobookkeeper.ai.model", ""));
        ai.put("timeoutMs", environment.getProperty("autobookkeeper.ai.timeout-ms", Integer.class, 0));
        return ai;
    }
}
