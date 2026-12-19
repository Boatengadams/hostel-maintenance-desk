package com.bagsgraphics.hmd.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.bagsgraphics.hmd.common.AppProperties;

class RateLimitFilterTest {

    private static AppProperties props(int perMinute) {
        return new AppProperties("http://localhost:5173",
                new AppProperties.Jwt("x".repeat(32), "test", Duration.ofMinutes(15), Duration.ofDays(14)),
                new AppProperties.Cookie(false),
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.Bootstrap(null, null, "Admin"),
                new AppProperties.Mail("console", "x@y"),
                new AppProperties.Storage("target/x", 10, List.of()),
                new AppProperties.Ai(null, "claude-opus-5-5", "low", 4000, Duration.ofSeconds(30), true),
                new AppProperties.RateLimit(perMinute));
    }

    private static MockHttpServletResponse call(RateLimitFilter f, String method, String uri, String ip) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest(method, uri);
        req.setRequestURI(uri);
        req.setRemoteAddr(ip);
        MockHttpServletResponse res = new MockHttpServletResponse();
        f.doFilter(req, res, new MockFilterChain());
        return res;
    }

    @Test
    void blocksAfterLimitPerIpAndPath() throws Exception {
        RateLimitFilter f = new RateLimitFilter(props(3));
        for (int i = 0; i < 3; i++) {
            assertThat(call(f, "POST", "/api/auth/password/forgot", "1.1.1.1").getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse blocked = call(f, "POST", "/api/auth/password/forgot", "1.1.1.1");
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getHeader("Retry-After")).isNotBlank();
        assertThat(blocked.getContentAsString()).contains("rate_limited");

        // Different IP, different path, and non-auth paths are unaffected.
        assertThat(call(f, "POST", "/api/auth/password/forgot", "2.2.2.2").getStatus()).isEqualTo(200);
        assertThat(call(f, "POST", "/api/auth/password/reset", "1.1.1.1").getStatus()).isEqualTo(200);
        assertThat(call(f, "GET", "/api/auth/me", "1.1.1.1").getStatus()).isEqualTo(200);

        f.reset();
        assertThat(call(f, "POST", "/api/auth/password/forgot", "1.1.1.1").getStatus()).isEqualTo(200);
        // Login shares a campus NAT address: it gets 6x the strict limit (per-account limit does brute force).
        for (int i = 0; i < 18; i++) assertThat(call(f, "POST", "/api/auth/login", "5.5.5.5").getStatus()).isEqualTo(200);
        assertThat(call(f, "POST", "/api/auth/login", "5.5.5.5").getStatus()).isEqualTo(429);
    }

    @Test
    void pathVariantsShareOneBucket() throws Exception {
        RateLimitFilter f = new RateLimitFilter(props(2));
        assertThat(call(f, "POST", "/api/auth/password/forgot", "3.3.3.3").getStatus()).isEqualTo(200);
        assertThat(call(f, "POST", "/api/auth//password/forgot/", "3.3.3.3").getStatus()).isEqualTo(200);
        assertThat(call(f, "post", "/API/auth/password/FORGOT", "3.3.3.3").getStatus()).isEqualTo(429);
        assertThat(call(f, "POST", "/api/auth/password/forgot;x=1", "3.3.3.3").getStatus()).isEqualTo(429);
    }

    @Test
    void refreshHasALooserLimit() throws Exception {
        RateLimitFilter f = new RateLimitFilter(props(2));
        for (int i = 0; i < 12; i++) {
            assertThat(call(f, "POST", "/api/auth/refresh", "4.4.4.4").getStatus()).isEqualTo(200);
        }
        assertThat(call(f, "POST", "/api/auth/refresh", "4.4.4.4").getStatus()).isEqualTo(429);
    }
}
