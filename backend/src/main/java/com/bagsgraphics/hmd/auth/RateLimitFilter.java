package com.bagsgraphics.hmd.auth;

import java.io.IOException;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.bagsgraphics.hmd.common.AppProperties;

/**
 * Per-IP, per-endpoint rate limit on the sign-in endpoints (in memory, one API instance).
 * If you run several API instances, move the buckets to Postgres or Redis.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> LIMITED = Set.of(
            "/api/auth/login", "/api/auth/refresh", "/api/auth/password/forgot", "/api/auth/password/reset",
            "/api/auth/signup", "/api/auth/verify-email", "/api/auth/resend-verification");
    private static final String REFRESH = "/api/auth/refresh";
    private static final String LOGIN = "/api/auth/login";
    private static final int MAX_KEYS = 10_000;

    private final int perMinute;
    private final Map<String, Bucket> buckets = Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
            return size() > MAX_KEYS;
        }
    });

    public RateLimitFilter(AppProperties props) {
        this.perMinute = props.rateLimit().authPerMinute();
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod()) || !LIMITED.contains(canonicalPath(request));
    }

    /**
     * Decoded, lower-cased path with duplicate and trailing slashes removed, so variants like
     * "/api/auth//login/" or "/API/auth/login" share one bucket. (Spring Security's firewall also
     * rejects ";", encoded slashes and "..".)
     */
    static String canonicalPath(HttpServletRequest request) {
        String path = request.getServletPath();
        if (path == null || path.isEmpty()) {
            path = request.getRequestURI();
        }
        path = java.net.URLDecoder.decode(path, java.nio.charset.StandardCharsets.UTF_8)
                .toLowerCase(java.util.Locale.ROOT)
                .replaceAll("/{2,}", "/");
        int semi = path.indexOf(';');
        if (semi >= 0) {
            path = path.substring(0, semi);
        }
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = request.getRemoteAddr() + "|" + canonicalPath(request);
        // Refresh runs on every page load and needs a 256-bit secret cookie, so it gets a looser limit.
        // Many students share one campus NAT address: login gets a looser per-IP limit (the per-account limit in
        // AuthService does the real brute-force protection); refresh needs a 256-bit cookie anyway.
        String p = canonicalPath(request);
        int limit = REFRESH.equals(p) || LOGIN.equals(p) ? perMinute * 6 : perMinute;
        Bucket bucket = buckets.computeIfAbsent(key, k -> Bucket.builder()
                .addLimit(l -> l.capacity(limit).refillGreedy(limit, Duration.ofMinutes(1)))
                .build());
        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
        if (probe.isConsumed()) {
            chain.doFilter(request, response);
            return;
        }
        long waitSeconds = Math.max(1, Duration.ofNanos(probe.getNanosToWaitForRefill()).toSeconds());
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", Long.toString(waitSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,"
                + "\"detail\":\"Too many attempts. Try again in " + waitSeconds + " seconds.\",\"code\":\"rate_limited\"}");
    }

    /** Test hook: forget all counters. */
    public void reset() {
        buckets.clear();
    }
}
