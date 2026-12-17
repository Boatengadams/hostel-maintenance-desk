package com.bagsgraphics.hmd.user;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.audit.AuditService;
import com.bagsgraphics.hmd.auth.RefreshTokenRepository;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.CurrentUser;
import com.bagsgraphics.hmd.common.PageResponse;
import com.bagsgraphics.hmd.user.UserDtos.CreateUserRequest;
import com.bagsgraphics.hmd.user.UserDtos.UpdateUserRequest;
import com.bagsgraphics.hmd.user.UserDtos.UserResponse;

@Service
public class UserService {

    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokens;
    private final AuditService audit;

    /** Published (inside the transaction) when an admin disables an account. */
    public record UserDisabled(UUID userId) {}

    private final org.springframework.context.ApplicationEventPublisher events;

    public UserService(UserRepository users, RoleRepository roles, PasswordEncoder passwordEncoder,
                       RefreshTokenRepository refreshTokens, AuditService audit,
                       org.springframework.context.ApplicationEventPublisher events) {
        this.events = events;
        this.users = users;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.refreshTokens = refreshTokens;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(String q, Pageable pageable) {
        String query = (q == null || q.isBlank()) ? null : q.strip();
        return PageResponse.of(users.search(query, pageable), UserResponse::from);
    }

    @Transactional(readOnly = true)
    public UserResponse get(UUID id) {
        return UserResponse.from(find(id));
    }

    @Transactional
    public UserResponse create(CreateUserRequest req) {
        String email = User.normalizeEmail(req.email());
        if (users.existsByEmail(email)) {
            throw ApiException.conflict("email_taken", "A user with this email already exists.");
        }
        Set<Role> newRoles = resolveRoles(req.roleIds());
        requireCanGrant(newRoles);
        User user = new User(email, req.fullName(), passwordEncoder.encode(req.password()));
        user.setRoles(newRoles);
        users.save(user);
        audit.record("USER_CREATED", "user", user.getId().toString(), "roles=" + user.roleNames());
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse update(UUID id, UpdateUserRequest req) {
        User user = find(id);
        requireCanManage(user);
        boolean self = CurrentUser.id().map(id::equals).orElse(false);
        if (self && !req.enabled()) {
            throw ApiException.badRequest("cannot_disable_self", "You cannot disable your own account.");
        }
        Set<Role> newRoles = resolveRoles(req.roleIds());
        requireCanGrant(newRoles);
        if (self && newRoles.stream().noneMatch(r -> r.getPermissions().contains(Permissions.USERS_WRITE))) {
            throw ApiException.badRequest("cannot_remove_own_admin", "You cannot remove your own user-management access.");
        }
        boolean wasEnabled = user.isEnabled();
        user.setFullName(req.fullName());
        user.setEnabled(req.enabled());
        user.setDisabledByAdmin(!req.enabled());
        user.setRoles(newRoles);
        if (!req.enabled()) {
            if (wasEnabled) {
                refreshTokens.revokeAllForUser(user.getId(), java.time.Instant.now());
            }
            events.publishEvent(new UserDisabled(user.getId()));
        }
        audit.record("USER_UPDATED", "user", id.toString(),
                "enabled=" + req.enabled() + ", roles=" + user.roleNames());
        return UserResponse.from(user);
    }

    @Transactional
    public UserResponse updateOwnName(UUID id, String fullName) {
        User user = find(id);
        user.setFullName(fullName);
        audit.record("PROFILE_UPDATED", "user", id.toString(), null);
        return UserResponse.from(user);
    }

    public User find(UUID id) {
        return users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
    }

    /** You can only hand out roles whose permissions you already hold. */
    private static void requireCanGrant(Set<Role> roles) {
        roles.stream().flatMap(r -> r.getPermissions().stream())
                .filter(p -> !CurrentUser.hasAuthority(p))
                .findFirst()
                .ifPresent(p -> {
                    throw ApiException.forbidden("You cannot give a role with permissions you do not have (" + p + ").");
                });
    }

    /** You cannot change someone who has permissions you lack (e.g. a user manager editing an admin). */
    private static void requireCanManage(User target) {
        target.permissions().stream()
                .filter(p -> !CurrentUser.hasAuthority(p))
                .findFirst()
                .ifPresent(p -> {
                    throw ApiException.forbidden("You cannot change a user who has more access than you.");
                });
    }

    private Set<Role> resolveRoles(Set<UUID> roleIds) {
        List<Role> found = roles.findAllById(roleIds);
        if (found.size() != roleIds.size()) {
            throw ApiException.badRequest("unknown_role", "One or more roles do not exist.");
        }
        return new HashSet<>(found);
    }
}
