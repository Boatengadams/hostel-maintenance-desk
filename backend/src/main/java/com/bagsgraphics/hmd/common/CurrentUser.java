package com.bagsgraphics.hmd.common;

import java.util.Optional;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Reads the signed-in user and request details from the current thread. */
public final class CurrentUser {

    private CurrentUser() {}

    public static Optional<Jwt> jwt() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            return Optional.of(jwt);
        }
        return Optional.empty();
    }

    public static Optional<UUID> id() {
        return jwt().map(j -> UUID.fromString(j.getSubject()));
    }

    public static UUID requireId() {
        return id().orElseThrow(() -> ApiException.unauthorized("unauthenticated", "Please sign in."));
    }

    public static Optional<String> email() {
        return jwt().map(j -> j.getClaimAsString("email"));
    }

    public static boolean hasAuthority(String authority) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> authority.equals(a.getAuthority()));
    }

    public static Optional<HttpServletRequest> request() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return Optional.of(attrs.getRequest());
        }
        return Optional.empty();
    }

    /** Client IP. With server.forward-headers-strategy=native, Tomcat resolves X-Forwarded-For from trusted proxies. */
    public static Optional<String> ip() {
        return request().map(HttpServletRequest::getRemoteAddr);
    }
}
