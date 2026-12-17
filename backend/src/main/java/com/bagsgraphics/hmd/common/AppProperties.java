package com.bagsgraphics.hmd.common;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** All settings under {@code app.*}. Values come from environment variables (see .env.example). */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue("http://localhost:5173") String frontendUrl,
        @DefaultValue Jwt jwt,
        @DefaultValue Cookie cookie,
        @DefaultValue Cors cors,
        @DefaultValue Bootstrap bootstrap,
        @DefaultValue Mail mail,
        @DefaultValue Storage storage,
        @DefaultValue Ai ai,
        @DefaultValue RateLimit rateLimit) {

    public record Jwt(
            String secret,
            @DefaultValue("bagsgraphics") String issuer,
            @DefaultValue("15m") Duration accessTtl,
            @DefaultValue("14d") Duration refreshTtl) {}

    public record Cookie(@DefaultValue("true") boolean secure) {}

    public record Cors(@DefaultValue("http://localhost:5173") List<String> allowedOrigins) {}

    public record Bootstrap(String adminEmail, String adminPassword, @DefaultValue("Administrator") String adminName) {}

    public record Mail(@DefaultValue("console") String mode, @DefaultValue("no-reply@localhost") String from) {}

    public record Storage(
            @DefaultValue("./data/uploads") String localDir,
            @DefaultValue("10485760") long maxBytes,
            @DefaultValue({"image/png", "image/jpeg", "image/webp", "application/pdf"}) List<String> allowedTypes) {}

    public record Ai(
            String apiKey,
            @DefaultValue("claude-opus-5-5") String model,
            @DefaultValue("low") String effort,
            @DefaultValue("4000") long maxTokens,
            @DefaultValue("30s") Duration timeout,
            @DefaultValue("true") boolean serverFallbacks) {

        public boolean claudeConfigured() {
            return apiKey != null && !apiKey.isBlank();
        }
    }

    public record RateLimit(@DefaultValue("10") int authPerMinute) {}
}
