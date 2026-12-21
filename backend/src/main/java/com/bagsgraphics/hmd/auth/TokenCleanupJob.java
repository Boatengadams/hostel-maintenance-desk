package com.bagsgraphics.hmd.auth;

import java.time.Duration;
import java.time.Instant;

import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Deletes refresh tokens that expired more than a day ago. Runs hourly. */
// Scheduled jobs and start-up work must run even when the app starts lazily (render profile).
@Lazy(false)
@Component
@EnableScheduling
public class TokenCleanupJob {

    private final RefreshTokenRepository refreshTokens;

    public TokenCleanupJob(RefreshTokenRepository refreshTokens) {
        this.refreshTokens = refreshTokens;
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    @Transactional
    public void purgeExpired() {
        refreshTokens.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(1)));
    }
}
