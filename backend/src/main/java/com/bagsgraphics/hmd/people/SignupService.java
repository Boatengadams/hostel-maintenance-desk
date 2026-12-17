package com.bagsgraphics.hmd.people;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.audit.AuditService;
import com.bagsgraphics.hmd.auth.Tokens;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.AppProperties;
import com.bagsgraphics.hmd.notification.EmailService;
import com.bagsgraphics.hmd.user.RoleRepository;
import com.bagsgraphics.hmd.user.User;
import com.bagsgraphics.hmd.user.UserRepository;

/**
 * D1: students sign themselves up with a university email, and the account only works after they click
 * the link sent to that address. Answers never reveal whether an email already has an account.
 */
@Service
public class SignupService {

    static final Duration LINK_TTL = Duration.ofHours(24);

    private final UserRepository users;
    private final RoleRepository roles;
    private final EmailVerificationRepository verifications;
    private final PasswordEncoder passwordEncoder;
    private final EmailService email;
    private final AuditService audit;
    private final AppProperties app;
    private final SignupProperties signup;

    public SignupService(UserRepository users, RoleRepository roles, EmailVerificationRepository verifications,
                         PasswordEncoder passwordEncoder, EmailService email, AuditService audit, AppProperties app,
                         SignupProperties signup) {
        this.users = users;
        this.roles = roles;
        this.verifications = verifications;
        this.passwordEncoder = passwordEncoder;
        this.email = email;
        this.audit = audit;
        this.app = app;
        this.signup = signup;
    }

    @Transactional
    public void signUp(String rawEmail, String fullName) {
        String addr = User.normalizeEmail(rawEmail);
        String domain = addr.substring(addr.indexOf('@') + 1);
        if (signup.allowedDomains().stream().noneMatch(d -> d.toLowerCase(Locale.ROOT).equals(domain))) {
            throw ApiException.badRequest("email_domain_not_allowed",
                    "Use your university email (" + String.join(" or ", signup.allowedDomains().stream().map(d -> "@" + d).toList()) + ").");
        }
        // Hash on every path so response time doesn't reveal whether the email has an account.
        String placeholderHash = passwordEncoder.encode(Tokens.newOpaqueToken());
        var existing = users.findByEmail(addr);
        if (existing.isPresent()) {
            User u = existing.get();
            if (awaitingVerification(u)) {
                sendLink(u); // nothing about the account changes until the mailbox owner uses a link
            } else if (!u.isDisabledByAdmin()) {
                email.send(addr, "You already have an account",
                        "Someone (probably you) tried to sign up with this email, but it already has an account.\n\n"
                                + "Sign in at " + app.frontendUrl() + "/login. If you forgot your password, use \"Forgot your password?\" there.");
            }
            return;
        }
        var resident = roles.findByName("RESIDENT").orElseThrow(() -> new IllegalStateException("RESIDENT role missing"));
        // No usable password until the mailbox owner chooses one on the verification page.
        User u = new User(addr, fullName, placeholderHash);
        u.setEnabled(false);
        u.setRoles(Set.of(resident));
        users.save(u);
        audit.recordAs(u.getId(), addr, "SIGNED_UP", "user", u.getId().toString(), null);
        sendLink(u);
    }

    /** Same answer whether or not the email exists. */
    @Transactional
    public void resend(String rawEmail) {
        users.findByEmail(User.normalizeEmail(rawEmail))
                .filter(this::awaitingVerification)
                .ifPresent(this::sendLink);
    }

    /** An admin disabling an account kills its pending links, so a link can't re-enable it. */
    @org.springframework.context.event.EventListener
    public void onUserDisabled(com.bagsgraphics.hmd.user.UserService.UserDisabled event) {
        verifications.expireAllForUser(event.userId(), Instant.now());
    }

    @Transactional
    public void verify(String rawToken, String fullName, String newPassword) {
        Instant now = Instant.now();
        EmailVerification v = verifications.findByTokenHash(Tokens.sha256(rawToken))
                .filter(x -> x.isUsable(now))
                .orElseThrow(() -> ApiException.badRequest("invalid_link", "This link is invalid or has expired. Ask for a new one."));
        User u = users.findById(v.getUserId()).orElseThrow(() -> ApiException.notFound("User"));
        if (u.isDisabledByAdmin()) {
            throw ApiException.badRequest("invalid_link", "This link is invalid or has expired. Ask for a new one.");
        }
        v.markUsed(now);
        // Name and password both come from the mailbox owner, never from the (unverified) sign-up form.
        u.setFullName(fullName);
        u.setPasswordHash(passwordEncoder.encode(newPassword));
        u.setEnabled(true);
        audit.recordAs(u.getId(), u.getEmail(), "EMAIL_VERIFIED", "user", u.getId().toString(), null);
    }

    /** Self-registered and never verified. Admin-created or admin-disabled accounts never qualify. */
    private boolean awaitingVerification(User u) {
        return !u.isEnabled() && !u.isDisabledByAdmin() && verifications.existsByUserId(u.getId())
                && !verifications.existsByUserIdAndUsedAtIsNotNull(u.getId());
    }

    private void sendLink(User u) {
        Instant now = Instant.now();
        verifications.expireAllForUser(u.getId(), now);
        String raw = Tokens.newOpaqueToken();
        verifications.save(new EmailVerification(u.getId(), Tokens.sha256(raw), now.plus(LINK_TTL)));
        email.send(u.getEmail(), "Confirm your email",
                // No user-typed text in this email: the address isn't verified yet.
                "Hello,\n\nOpen this link to confirm your email and choose your password. It works once and expires in 24 hours:\n"
                        + app.frontendUrl() + "/verify-email?token=" + raw
                        + "\n\nIf you did not sign up, ignore this email.");
    }
}
