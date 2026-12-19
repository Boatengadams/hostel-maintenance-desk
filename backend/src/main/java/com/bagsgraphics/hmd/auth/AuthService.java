package com.bagsgraphics.hmd.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.audit.AuditService;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.AppProperties;
import com.bagsgraphics.hmd.notification.EmailService;
import com.bagsgraphics.hmd.user.User;
import com.bagsgraphics.hmd.user.UserRepository;

/** Login, refresh-token rotation, logout and password reset. */
@Service
public class AuthService {

    static final Duration RESET_TTL = Duration.ofMinutes(30);
    private static final String BAD_LOGIN = "Invalid email or password.";

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokens;
    private final AuditService audit;
    private final EmailService email;
    private final AppProperties props;
    /** Hash checked when the email is unknown, so response time doesn't reveal which emails exist. */
    private final String dummyHash;

    public AuthService(UserRepository users, RefreshTokenRepository refreshTokens, PasswordResetTokenRepository resetTokens,
                       PasswordEncoder passwordEncoder, AccessTokenService accessTokens, AuditService audit,
                       EmailService email, AppProperties props) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.resetTokens = resetTokens;
        this.passwordEncoder = passwordEncoder;
        this.accessTokens = accessTokens;
        this.audit = audit;
        this.email = email;
        this.props = props;
        this.dummyHash = passwordEncoder.encode(Tokens.newOpaqueToken());
    }

    /** Access token for the response body plus the raw refresh token for the httpOnly cookie. */
    public record Session(String accessToken, long expiresIn, String refreshToken, User user) {}

    /** Per-account failed-attempt limit: 10 wrong passwords per account per 15 minutes. */
    private final java.util.Map<String, java.util.Deque<Instant>> failures = java.util.Collections.synchronizedMap(
            new java.util.LinkedHashMap<>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, java.util.Deque<Instant>> e) {
                    return size() > 10_000;
                }
            });
    static final int MAX_FAILURES = 10;
    static final Duration FAILURE_WINDOW = Duration.ofMinutes(15);

    private void requireNotLockedOut(String email) {
        var d = failures.get(email);
        if (d == null) return;
        synchronized (d) {
            Instant cutoff = Instant.now().minus(FAILURE_WINDOW);
            while (!d.isEmpty() && d.peekFirst().isBefore(cutoff)) d.pollFirst();
            if (d.size() >= MAX_FAILURES) {
                throw new ApiException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "rate_limited",
                        "Too many wrong passwords for this account. Try again in 15 minutes or reset your password.");
            }
        }
    }

    private void recordFailure(String email) {
        var d = failures.computeIfAbsent(email, k -> new java.util.ArrayDeque<>());
        synchronized (d) {
            d.addLast(Instant.now());
        }
    }

    @Transactional
    public Session login(String rawEmail, String password, String ip, String userAgent) {
        String normalized = User.normalizeEmail(rawEmail);
        requireNotLockedOut(normalized);
        User user = users.findByEmail(normalized).orElse(null);
        if (user == null) {
            passwordEncoder.matches(password, dummyHash);
            recordFailure(normalized);
            audit.recordAs(null, normalized, "LOGIN_FAILED", "user", null, "unknown email");
            throw ApiException.unauthorized("bad_credentials", BAD_LOGIN);
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            recordFailure(normalized);
            audit.recordAs(user.getId(), user.getEmail(), "LOGIN_FAILED", "user", user.getId().toString(), "wrong password");
            throw ApiException.unauthorized("bad_credentials", BAD_LOGIN);
        }
        if (!user.isEnabled()) {
            // The password was right, so it is safe to say why: usually a new student who hasn't clicked the email link.
            audit.recordAs(user.getId(), user.getEmail(), "LOGIN_FAILED", "user", user.getId().toString(), "account not active");
            throw ApiException.unauthorized("account_inactive",
                    "Your account is not active. If you just signed up, click the link we emailed you.");
        }
        failures.remove(normalized);
        user.setLastLoginAt(Instant.now());
        audit.recordAs(user.getId(), user.getEmail(), "LOGIN", "user", user.getId().toString(), null);
        return newSession(user, UUID.randomUUID(), ip, userAgent);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Session refresh(String rawRefresh, String ip, String userAgent) {
        if (rawRefresh == null || rawRefresh.isBlank()) {
            throw ApiException.unauthorized("no_session", "Please sign in.");
        }
        Instant now = Instant.now();
        RefreshToken current = refreshTokens.findByTokenHash(Tokens.sha256(rawRefresh))
                .orElseThrow(() -> ApiException.unauthorized("no_session", "Please sign in."));
        User user = current.getUser();
        if (current.isExpired(now) || !user.isEnabled()) {
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            throw ApiException.unauthorized("no_session", "Please sign in.");
        }
        // Atomic: if two requests race with the same token, only one can revoke it; the other is treated as reuse.
        if (current.isRevoked() || refreshTokens.revokeIfActive(current.getId(), now) == 0) {
            // A rotated token was used again: assume theft and end every session in this family.
            refreshTokens.revokeFamily(current.getFamilyId(), now);
            audit.recordAs(user.getId(), user.getEmail(), "REFRESH_TOKEN_REUSED", "user", user.getId().toString(),
                    "family=" + current.getFamilyId());
            throw ApiException.unauthorized("session_revoked", "Your session has ended. Please sign in again.");
        }
        Session next = newSession(user, current.getFamilyId(), ip, userAgent);
        refreshTokens.findByTokenHash(Tokens.sha256(next.refreshToken()))
                .ifPresent(t -> refreshTokens.setReplacedBy(current.getId(), t.getId()));
        return next;
    }

    @Transactional
    public void logout(String rawRefresh) {
        if (rawRefresh == null || rawRefresh.isBlank()) {
            return;
        }
        refreshTokens.findByTokenHash(Tokens.sha256(rawRefresh)).ifPresent(t -> {
            refreshTokens.revokeFamily(t.getFamilyId(), Instant.now());
            audit.recordAs(t.getUser().getId(), t.getUser().getEmail(), "LOGOUT", "user", t.getUser().getId().toString(), null);
        });
    }

    /** Always succeeds from the caller's view, so it can't be used to discover accounts. */
    @Transactional
    public void requestPasswordReset(String rawEmail) {
        users.findByEmail(User.normalizeEmail(rawEmail)).filter(User::isEnabled).ifPresent(user -> {
            Instant now = Instant.now();
            resetTokens.invalidateAllForUser(user.getId(), now);
            String raw = Tokens.newOpaqueToken();
            resetTokens.save(new PasswordResetToken(user, Tokens.sha256(raw), now.plus(RESET_TTL)));
            String link = props.frontendUrl() + "/reset-password?token=" + raw;
            email.send(user.getEmail(), "Reset your password",
                    "Hello " + user.getFullName() + ",\n\n"
                            + "Use this link to set a new password. It works once and expires in 30 minutes:\n"
                            + link + "\n\nIf you did not ask for this, ignore this email.");
            audit.recordAs(user.getId(), user.getEmail(), "PASSWORD_RESET_REQUESTED", "user", user.getId().toString(), null);
        });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword) {
        Instant now = Instant.now();
        PasswordResetToken token = resetTokens.findByTokenHash(Tokens.sha256(rawToken))
                .filter(t -> t.isUsable(now))
                .orElseThrow(() -> ApiException.badRequest("invalid_reset_token", "This reset link is invalid or has expired."));
        User user = token.getUser();
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        token.markUsed(now);
        refreshTokens.revokeAllForUser(user.getId(), now);
        audit.recordAs(user.getId(), user.getEmail(), "PASSWORD_RESET", "user", user.getId().toString(), null);
    }

    /** Changes the password and ends every session; the client must sign in again. */
    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw ApiException.badRequest("wrong_password", "Your current password is not correct.");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        refreshTokens.revokeAllForUser(userId, Instant.now());
        audit.record("PASSWORD_CHANGED", "user", userId.toString(), null);
    }

    private Session newSession(User user, UUID familyId, String ip, String userAgent) {
        String raw = Tokens.newOpaqueToken();
        refreshTokens.save(new RefreshToken(user, familyId, Tokens.sha256(raw),
                Instant.now().plus(props.jwt().refreshTtl()), ip, userAgent));
        return new Session(accessTokens.issue(user), accessTokens.expiresInSeconds(), raw, user);
    }
}
