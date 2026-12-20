package com.autobookkeeper.user;

import com.autobookkeeper.config.SecurityProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Server-side opaque sessions. Only the SHA-256 hash of the cookie value is
 * stored, so a database leak does not expose usable session tokens.
 */
@Service
public class SessionService {

    private final AuthSessionRepository sessionRepository;
    private final SecurityProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public SessionService(AuthSessionRepository sessionRepository, SecurityProperties properties) {
        this.sessionRepository = sessionRepository;
        this.properties = properties;
    }

    public record CreatedSession(String token, Instant expiresAt) {
    }

    public record ResolvedSession(AuthSession session, boolean renewed) {
    }

    public CreatedSession create(Long userId) {
        String rawToken = randomToken();
        Instant now = Instant.now();
        Instant expiresAt = now.plus(ttl());
        AuthSession session = new AuthSession(userId, hash(rawToken), now, expiresAt);
        sessionRepository.save(session);
        return new CreatedSession(rawToken, expiresAt);
    }

    public Optional<ResolvedSession> resolve(String rawToken) {
        if (!StringUtils.hasText(rawToken)) {
            return Optional.empty();
        }
        Optional<AuthSession> found = sessionRepository.findByTokenHash(hash(rawToken));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        AuthSession session = found.get();
        Instant now = Instant.now();
        if (session.isRevoked() || !session.getExpiresAt().isAfter(now)) {
            return Optional.empty();
        }
        boolean renewed = false;
        // Sliding expiration: refresh once we are past the half-way point.
        if (Duration.between(now, session.getExpiresAt()).compareTo(ttl().dividedBy(2)) < 0) {
            session.setExpiresAt(now.plus(ttl()));
            renewed = true;
        }
        if (renewed || Duration.between(session.getLastUsedAt(), now).toSeconds() >= 60) {
            session.setLastUsedAt(now);
            sessionRepository.save(session);
        }
        return Optional.of(new ResolvedSession(session, renewed));
    }

    public void revoke(String rawToken) {
        if (!StringUtils.hasText(rawToken)) {
            return;
        }
        sessionRepository.findByTokenHash(hash(rawToken)).ifPresent(session -> {
            session.revoke();
            sessionRepository.save(session);
        });
    }

    public void revokeAllForUser(Long userId) {
        var sessions = sessionRepository.findAllByUserIdAndRevokedFalse(userId);
        for (AuthSession session : sessions) {
            session.revoke();
        }
        sessionRepository.saveAll(sessions);
    }

    public long ttlSeconds() {
        return ttl().toSeconds();
    }

    private Duration ttl() {
        return Duration.ofHours(properties.sessionTtlHours());
    }

    private String randomToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }
}
