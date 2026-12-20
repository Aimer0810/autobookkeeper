package com.autobookkeeper.security;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Identity attached to the request by {@link ApiTokenFilter}.
 * {@code userId} is null for static/legacy configured tokens that have no
 * database account (for example the single-user API token).
 */
public record AuthenticatedUser(String ownerKey, Long userId) {

    private static final AuthenticatedUser DEFAULT = new AuthenticatedUser("default", null);

    public AuthenticatedUser(String ownerKey) {
        this(ownerKey, null);
    }

    public static AuthenticatedUser fromRequest(HttpServletRequest request) {
        Object value = request.getAttribute(ApiTokenFilter.AUTHENTICATED_USER_ATTRIBUTE);
        return value instanceof AuthenticatedUser user ? user : DEFAULT;
    }
}
