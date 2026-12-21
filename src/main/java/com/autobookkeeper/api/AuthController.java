package com.autobookkeeper.api;

import com.autobookkeeper.api.dto.AuthRequest;
import com.autobookkeeper.api.dto.AuthResponse;
import com.autobookkeeper.api.dto.ChangePasswordRequest;
import com.autobookkeeper.api.dto.LegacyMigrationRequest;
import com.autobookkeeper.api.dto.LegacyMigrationResponse;
import com.autobookkeeper.api.dto.ProfileResponse;
import com.autobookkeeper.api.dto.RegisterRequest;
import com.autobookkeeper.config.SecurityProperties;
import com.autobookkeeper.demo.DemoAccountService;
import com.autobookkeeper.security.AuthenticatedUser;
import com.autobookkeeper.security.SessionCookies;
import com.autobookkeeper.user.AppUser;
import com.autobookkeeper.user.AuthService;
import com.autobookkeeper.user.SessionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final SessionService sessionService;
    private final SecurityProperties securityProperties;
    private final DemoAccountService demoAccountService;

    public AuthController(AuthService authService,
                          SessionService sessionService,
                          SecurityProperties securityProperties,
                          DemoAccountService demoAccountService) {
        this.authService = authService;
        this.sessionService = sessionService;
        this.securityProperties = securityProperties;
        this.demoAccountService = demoAccountService;
    }

    /**
     * Read-only demo login: issues a normal web session for the seeded demo
     * account. Writes from this account are rejected by ApiTokenFilter.
     */
    @PostMapping("/demo")
    public AuthResponse demoLogin(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        if (!demoAccountService.enabled()) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Demo account is not enabled");
        }
        AppUser demo = demoAccountService.getDemoUser();
        startSession(demo, httpRequest, httpResponse);
        return new AuthResponse(demo.getUsername(), "");
    }

    @GetMapping("/demo-status")
    public Map<String, Boolean> demoStatus() {
        return Map.of("enabled", demoAccountService.enabled());
    }

    @PostMapping("/register")
    public AuthResponse register(@Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        AppUser user = authService.register(request.username(), request.password(), request.inviteCode());
        startSession(user, httpRequest, httpResponse);
        return new AuthResponse(user.getUsername(), user.getApiToken());
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody AuthRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        AppUser user = authService.login(request.username(), request.password());
        startSession(user, httpRequest, httpResponse);
        return new AuthResponse(user.getUsername(), user.getApiToken());
    }

    @PostMapping("/logout")
    public Map<String, String> logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String cookieName = securityProperties.sessionCookieName();
        String rawToken = SessionCookies.read(httpRequest, cookieName);
        if (rawToken != null) {
            sessionService.revoke(rawToken);
        }
        SessionCookies.clear(httpRequest, httpResponse, cookieName);
        return Map.of("status", "ok");
    }

    @PostMapping("/migrate-legacy")
    public LegacyMigrationResponse migrateLegacy(@Valid @RequestBody LegacyMigrationRequest request, HttpServletRequest httpRequest) {
        int migratedCount = authService.migrateLegacyTransactions(requireAccount(httpRequest).userId(), request.legacyToken());
        return new LegacyMigrationResponse(migratedCount);
    }

    @PostMapping("/change-password")
    public Map<String, String> changePassword(@Valid @RequestBody ChangePasswordRequest request,
                                              HttpServletRequest httpRequest,
                                              HttpServletResponse httpResponse) {
        authService.changePassword(requireAccount(httpRequest).userId(), request.currentPassword(), request.newPassword());
        SessionCookies.clear(httpRequest, httpResponse, securityProperties.sessionCookieName());
        return Map.of("status", "ok");
    }

    @PostMapping("/token/rotate")
    public Map<String, String> rotateToken(HttpServletRequest httpRequest) {
        String newToken = authService.regenerateToken(requireAccount(httpRequest).userId());
        return Map.of("token", newToken);
    }

    @GetMapping("/profile")
    public ProfileResponse profile(HttpServletRequest httpRequest) {
        AppUser user = authService.getProfile(requireAccount(httpRequest).userId());
        return new ProfileResponse(user.getUsername(), user.getOwnerKey(), user.getApiToken(), user.getAvatarData(), user.getCreatedAt(), demoAccountService.isDemoOwner(user.getOwnerKey()));
    }

    @PostMapping("/avatar")
    public Map<String, String> uploadAvatar(@RequestBody Map<String, String> body, HttpServletRequest httpRequest) {
        String avatarData = body.getOrDefault("avatarData", "");
        authService.updateAvatar(requireAccount(httpRequest).userId(), avatarData);
        return Map.of("status", "ok");
    }

    private void startSession(AppUser user, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String cookieName = securityProperties.sessionCookieName();
        // Rotate any session the browser already presented.
        String existing = SessionCookies.read(httpRequest, cookieName);
        if (existing != null) {
            sessionService.revoke(existing);
        }
        SessionService.CreatedSession session = sessionService.create(user.getId());
        SessionCookies.write(httpRequest, httpResponse, cookieName, session.token(), sessionService.ttlSeconds());
    }

    private AuthenticatedUser requireAccount(HttpServletRequest httpRequest) {
        AuthenticatedUser user = AuthenticatedUser.fromRequest(httpRequest);
        if (user.userId() == null) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Registered account required");
        }
        return user;
    }
}
