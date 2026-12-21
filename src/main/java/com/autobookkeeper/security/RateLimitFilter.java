package com.autobookkeeper.security;

import com.autobookkeeper.config.SecurityProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rate limits the endpoints that are cheap to abuse: login (per IP and per
 * username), registration (per IP) and screenshot processing (per account and
 * per IP, because each call costs money at the vision provider).
 * Runs after {@link ApiTokenFilter} so that the authenticated owner is known.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Pattern USERNAME_PATTERN =
            Pattern.compile("\"username\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");

    private final RateLimitService rateLimitService;
    private final SecurityProperties securityProperties;

    public RateLimitFilter(RateLimitService rateLimitService, SecurityProperties securityProperties) {
        this.rateLimitService = rateLimitService;
        this.securityProperties = securityProperties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        if (!Boolean.TRUE.equals(securityProperties.rateLimitEnabled())) {
            filterChain.doFilter(request, response);
            return;
        }
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        String ip = clientIp(request);
        long window = securityProperties.rateLimitWindowSeconds();

        if ("/api/auth/login".equals(path)) {
            CachedBodyHttpServletRequest cached = new CachedBodyHttpServletRequest(request);
            String username = extractUsername(cached.getBodyAsString());
            boolean ipAllowed = rateLimitService.tryAcquire("login:ip:" + ip, securityProperties.loginPerIp(), window);
            boolean userAllowed = username.isEmpty()
                    || rateLimitService.tryAcquire("login:user:" + username, securityProperties.loginPerUsername(), window);
            if (!ipAllowed || !userAllowed) {
                tooManyRequests(response, window);
                return;
            }
            filterChain.doFilter(cached, response);
            return;
        }

        if ("/api/auth/demo".equals(path)) {
            if (!rateLimitService.tryAcquire("demo:ip:" + ip, securityProperties.loginPerIp(), window)) {
                tooManyRequests(response, window);
                return;
            }
        } else if ("/api/auth/register".equals(path)) {
            if (!rateLimitService.tryAcquire("register:ip:" + ip, securityProperties.registerPerIp(), window)) {
                tooManyRequests(response, window);
                return;
            }
        } else if ("/api/process".equals(path)) {
            String ownerKey = AuthenticatedUser.fromRequest(request).ownerKey();
            boolean userAllowed = rateLimitService.tryAcquire("process:user:" + ownerKey, securityProperties.processPerUser(), window);
            boolean ipAllowed = rateLimitService.tryAcquire("process:ip:" + ip, securityProperties.processPerIp(), window);
            if (!userAllowed || !ipAllowed) {
                tooManyRequests(response, window);
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private String extractUsername(String body) {
        if (body == null || body.isEmpty()) {
            return "";
        }
        Matcher matcher = USERNAME_PATTERN.matcher(body);
        if (!matcher.find()) {
            return "";
        }
        return matcher.group(1).trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Prefers the first X-Forwarded-For hop so that per-IP limits still work
     * behind the Caddy reverse proxy in production.
     */
    private String clientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            String first = forwardedFor.split(",")[0].trim();
            if (!first.isEmpty()) {
                return first;
            }
        }
        return request.getRemoteAddr();
    }

    private void tooManyRequests(HttpServletResponse response, long windowSeconds) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(rateLimitService.retryAfterSeconds(windowSeconds)));
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"Too many requests\"}");
    }
}
