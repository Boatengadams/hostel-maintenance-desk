package com.bagsgraphics.hmd.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.bagsgraphics.hmd.common.AppProperties;

class LocalStorageServiceTest {

    @TempDir Path dir;

    private LocalStorageService storage() {
        return new LocalStorageService(new AppProperties("http://x",
                new AppProperties.Jwt("x".repeat(32), "t", Duration.ofMinutes(1), Duration.ofDays(1)),
                new AppProperties.Cookie(false), new AppProperties.Cors(List.of()),
                new AppProperties.Bootstrap(null, null, "A"), new AppProperties.Mail("console", "a@b"),
                new AppProperties.Storage(dir.toString(), 10, List.of()),
                new AppProperties.Ai(null, "m", "low", 1, Duration.ofSeconds(1), false),
                new AppProperties.RateLimit(1)));
    }

    @Test
    void storesReadsAndDeletes() throws Exception {
        LocalStorageService s = storage();
        s.put("2026/12/abc", new byte[] {1, 2, 3});
        try (var in = s.get("2026/12/abc")) {
            assertThat(in.readAllBytes()).containsExactly(1, 2, 3);
        }
        s.delete("2026/12/abc");
        s.delete("2026/12/abc"); // deleting twice is fine
        assertThatThrownBy(() -> s.get("2026/12/abc")).isInstanceOf(UncheckedIOException.class);
    }

    @Test
    void refusesKeysThatEscapeTheRoot() {
        LocalStorageService s = storage();
        assertThatThrownBy(() -> s.put("../outside", new byte[] {1})).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> s.get("../../etc/passwd")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> s.delete("/etc/passwd")).isInstanceOf(IllegalArgumentException.class);
    }
}
