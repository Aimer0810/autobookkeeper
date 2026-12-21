package com.autobookkeeper.security;

import com.autobookkeeper.config.SecurityProperties;
import com.autobookkeeper.demo.DemoAccountService;
import com.autobookkeeper.user.AppUser;
import com.autobookkeeper.user.AppUserRepository;
import com.autobookkeeper.user.SessionService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Dual-track authentication:
 * <ul>
 *     <li>Device / programmatic access: {@code X-API-Token} header (iPhone Shortcuts).</li>
 *     <li>Web UI: HttpOnly session cookie backed by a revocable server-side session.</li>
 * </ul>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApiTokenFilter extends OncePerRequestFilter {

    public static final String AUTHENTICATED_USER_ATTRIBUTE = "authenticatedUser";
    private static final String PROCESS_PATH = "/api/process";
    private static final String TRANSACTIONS_PATH_PREFIX = "/api/transactions";
    private static final List<String> PROTECTED_AUTH_PATHS = List.of(
            "/api/auth/profile",
            "/api/auth/avatar",
            "/api/auth/change-password",
            "/api/auth/token/rotate",
            "/api/auth/migrate-legacy"
    );

    private final UserTokenResolver userTokenResolver;
    private final SessionService sessionService;
    private final AppUserRepository appUserRepository;
    private final SecurityProperties securityProperties;

    public ApiTokenFilter(UserTokenResolver userTokenResolver,
                          SessionService sessionService,
                          AppUserRepository appUserRepository,
                          SecurityProperties securityProperties) {
        this.userTokenResolver = userTokenResolver;
        this.sessionService = sessionService;
        this.appUserRepository = appUserRepository;
        this.securityProperties = securityProperties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        if (!requiresAuth(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        if (!userTokenResolver.hasConfiguredTokens()) {
            filterChain.doFilter(request, response);
            return;
        }

        String headerToken = request.getHeader("X-API-Token");
        if (StringUtils.hasText(headerToken)) {
            AuthenticatedUser authenticatedUser = userTokenResolver.resolve(headerToken).orElse(null);
            if (authenticatedUser == null) {
                unauthorized(response);
                return;
            }
            if (rejectDemoWrite(request, response, authenticatedUser)) {
                return;
            }
            request.setAttribute(AUTHENTICATED_USER_ATTRIBUTE, authenticatedUser);
            filterChain.doFilter(request, response);
            return;
        }

        String cookieName = securityProperties.sessionCookieName();
        String rawSessionToken = SessionCookies.read(request, cookieName);
        if (StringUtils.hasText(rawSessionToken)) {
            Optional<SessionService.ResolvedSession> resolved = sessionService.resolve(rawSessionToken);
            if (resolved.isPresent()) {
                Optional<AppUser> user = appUserRepository.findById(resolved.get().session().getUserId());
                if (user.isPresent()) {
                    AuthenticatedUser authenticated = new AuthenticatedUser(user.get().getOwnerKey(), user.get().getId());
                    if (rejectDemoWrite(request, response, authenticated)) {
                        return;
                    }
                    request.setAttribute(AUTHENTICATED_USER_ATTRIBUTE, authenticated);
                    filterChain.doFilter(request, response);
                    if (resolved.get().renewed()) {
                        SessionCookies.write(request, response, cookieName, rawSessionToken, sessionService.ttlSeconds());
                    }
                    return;
                }
            }
        }

        unauthorized(response);
    }

    /**
     * The demo account is strictly read-only: any state-changing API call
     * authenticated as the demo owner is rejected with 403.
     */
    private boolean rejectDemoWrite(HttpServletRequest request, HttpServletResponse response, AuthenticatedUser user) throws IOException {
        if (!DemoAccountService.DEMO_OWNER_KEY.equals(user.ownerKey())) {
            return false;
        }
        String method = request.getMethod();
        if ("GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) || "OPTIONS".equalsIgnoreCase(method)) {
            return false;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"Demo account is read-only\"}");
        return true;
    }

    private void unauthorized(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"Unauthorized\"}");
    }

    private boolean requiresAuth(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.startsWith(TRANSACTIONS_PATH_PREFIX)) {
            return true;
        }
        if ("POST".equalsIgnoreCase(request.getMethod()) && PROCESS_PATH.equals(path)) {
            return true;
        }
        if (PROTECTED_AUTH_PATHS.contains(path)) {
            return true;
        }
        // API docs and sensitive actuator endpoints require a session or device token.
        if (path.startsWith("/swagger-ui") || path.startsWith("/v3/api-docs")) {
            return true;
        }
        return path.startsWith("/actuator") && !"/actuator/health".equals(path);
    }
}
