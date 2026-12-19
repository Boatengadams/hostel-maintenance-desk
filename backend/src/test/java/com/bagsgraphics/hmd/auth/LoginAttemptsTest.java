package com.bagsgraphics.hmd.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

import com.bagsgraphics.hmd.common.ApiException;

class LoginAttemptsTest {

    /** A clock the test can move forward. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2026-12-19T10:00:00Z");
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId z) { return this; }
        @Override public Instant instant() { return now; }
    }

    private static void fill(LoginAttempts a, String email, boolean known) {
        for (int i = 0; i < LoginAttempts.MAX_FAILURES; i++) a.reserve(email, known);
    }

    @Test
    void tenAttemptsThenRefusedUntilTheWindowPasses() {
        TestClock c = new TestClock();
        LoginAttempts a = new LoginAttempts(c);
        fill(a, "ama@st.knust.edu.gh", true);
        assertThatThrownBy(() -> a.reserve("ama@st.knust.edu.gh", true)).isInstanceOf(ApiException.class);
        c.now = c.now.plus(LoginAttempts.WINDOW).plus(Duration.ofSeconds(1));
        a.reserve("ama@st.knust.edu.gh", true);
    }

    @Test
    void clearLiftsTheLockout() {
        LoginAttempts a = new LoginAttempts(new TestClock());
        fill(a, "ama@st.knust.edu.gh", true);
        a.clear("ama@st.knust.edu.gh");
        a.reserve("ama@st.knust.edu.gh", true);
    }

    @Test
    void floodingMadeUpEmailsCantEvictARealAccount() {
        LoginAttempts a = new LoginAttempts(new TestClock());
        fill(a, "ama@st.knust.edu.gh", true);
        for (int i = 0; i < 12_000; i++) a.reserve("ghost" + i + "@st.knust.edu.gh", false);
        assertThatThrownBy(() -> a.reserve("ama@st.knust.edu.gh", true)).isInstanceOf(ApiException.class);
        assertThat(a.tracked()).isLessThanOrEqualTo(10_001);
    }

    @Test
    void unknownEmailsAreLimitedTheSameWay() {
        LoginAttempts a = new LoginAttempts(new TestClock());
        fill(a, "ghost@st.knust.edu.gh", false);
        assertThatThrownBy(() -> a.reserve("ghost@st.knust.edu.gh", false)).isInstanceOf(ApiException.class);
    }

    @Test
    void parallelGuessesCantGetPastTheLimit() throws Exception {
        LoginAttempts a = new LoginAttempts(new TestClock());
        AtomicInteger allowed = new AtomicInteger();
        CountDownLatch go = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(16)) {
            for (int i = 0; i < 64; i++) {
                pool.submit(() -> {
                    go.await();
                    try {
                        a.reserve("ama@st.knust.edu.gh", true);
                        allowed.incrementAndGet();
                    } catch (ApiException refused) {
                        // expected for all but ten
                    }
                    return null;
                });
            }
            go.countDown();
        }
        assertThat(allowed.get()).isEqualTo(LoginAttempts.MAX_FAILURES);
    }

    @Test
    void expiredAccountsArePrunedFromMemory() {
        TestClock c = new TestClock();
        LoginAttempts a = new LoginAttempts(c);
        for (int i = 0; i < 400; i++) a.reserve("old" + i + "@st.knust.edu.gh", true);
        c.now = c.now.plus(Duration.ofHours(1));
        for (int i = 0; i < 100; i++) a.reserve("new" + i + "@st.knust.edu.gh", true); // 500th call prunes
        assertThat(a.tracked()).isEqualTo(100);
    }
}
