package com.bagsgraphics.hmd.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.bagsgraphics.hmd.common.ApiException;

/**
 * Per-account limit on wrong passwords: {@value #MAX_FAILURES} per account per 15 minutes.
 *
 * <ul>
 *   <li>Check and count are one atomic step: an attempt is counted <em>before</em> the password is checked
 *       and forgiven on success, so parallel guesses can't all slip past the check.</li>
 *   <li>Real accounts live in their own map, bounded by the number of users and pruned by time, never by size.
 *       Unknown emails go to a separate capped map, so flooding made-up emails can't evict a real account's count.</li>
 *   <li>A password reset clears the count, so a locked-out owner can always get back in.</li>
 * </ul>
 */
@Component
public class LoginAttempts {

    static final int MAX_FAILURES = 10;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int MAX_UNKNOWN = 10_000;
    private static final int PRUNE_EVERY = 500;

    private final Clock clock;
    private final Map<String, Deque<Instant>> known = new ConcurrentHashMap<>();
    private final Map<String, Deque<Instant>> unknown = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Deque<Instant>> e) {
            return size() > MAX_UNKNOWN;
        }
    };
    private int calls;

    public LoginAttempts() {
        this(Clock.systemUTC());
    }

    LoginAttempts(Clock clock) {
        this.clock = clock;
    }

    /** Counts this attempt, or throws 429 if the account already used up its attempts. */
    public void reserve(String email, boolean accountExists) {
        Instant now = clock.instant();
        if (accountExists) {
            // compute() holds the entry's lock, so this is atomic with clear() and pruning.
            known.compute(email, (k, d) -> countOrRefuse(d == null ? new ArrayDeque<>() : d, now));
        } else {
            synchronized (unknown) {
                countOrRefuse(unknown.computeIfAbsent(email, k -> new ArrayDeque<>()), now);
            }
        }
        maybePrune(now);
    }

    private static Deque<Instant> countOrRefuse(Deque<Instant> d, Instant now) {
        dropExpired(d, now);
        if (d.size() >= MAX_FAILURES) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "rate_limited",
                    "Too many wrong passwords for this account. Try again in 15 minutes or reset your password.");
        }
        d.addLast(now);
        return d;
    }

    /** The password was right (or was reset): forget this account's failures. */
    public void clear(String email) {
        known.remove(email);
        synchronized (unknown) {
            unknown.remove(email);
        }
    }

    int tracked() {
        synchronized (unknown) {
            return known.size() + unknown.size();
        }
    }

    private static void dropExpired(Deque<Instant> d, Instant now) {
        Instant cutoff = now.minus(WINDOW);
        while (!d.isEmpty() && !d.peekFirst().isAfter(cutoff)) d.pollFirst();
    }

    /** Removes accounts whose failures have all expired, so memory follows recent activity only. */
    private void maybePrune(Instant now) {
        synchronized (this) {
            if (++calls % PRUNE_EVERY != 0) return;
        }
        for (String k : known.keySet()) {
            known.computeIfPresent(k, (key, d) -> {
                dropExpired(d, now);
                return d.isEmpty() ? null : d;
            });
        }
        synchronized (unknown) {
            unknown.values().removeIf(d -> {
                dropExpired(d, now);
                return d.isEmpty();
            });
        }
    }
}
