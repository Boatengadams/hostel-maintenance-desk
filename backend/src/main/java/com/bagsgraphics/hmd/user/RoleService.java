package com.bagsgraphics.hmd.user;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.audit.AuditService;
import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.CurrentUser;
import com.bagsgraphics.hmd.user.UserDtos.PermissionResponse;
import com.bagsgraphics.hmd.user.UserDtos.RoleRequest;
import com.bagsgraphics.hmd.user.UserDtos.RoleResponse;

@Service
public class RoleService {

    private final RoleRepository roles;
    private final UserRepository users;
    private final AuditService audit;

    public RoleService(RoleRepository roles, UserRepository users, AuditService audit) {
        this.roles = roles;
        this.users = users;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> list() {
        return roles.findAllByOrderByNameAsc().stream().map(this::toResponse).toList();
    }

    public List<PermissionResponse> permissions() {
        return Permissions.ALL.entrySet().stream()
                .map(e -> new PermissionResponse(e.getKey(), e.getValue())).toList();
    }

    @Transactional
    public RoleResponse create(RoleRequest req) {
        if (roles.existsByName(req.name())) {
            throw ApiException.conflict("role_exists", "A role with this name already exists.");
        }
        validatePermissions(req);
        requireHolds(req.permissions());
        Role role = new Role(req.name(), req.description());
        role.setPermissions(req.permissions());
        roles.save(role);
        audit.record("ROLE_CREATED", "role", role.getId().toString(), "permissions=" + req.permissions());
        return toResponse(role);
    }

    @Transactional
    public RoleResponse update(UUID id, RoleRequest req) {
        Role role = find(id);
        validatePermissions(req);
        // You can't edit a role that holds more than you, or add permissions you don't hold.
        requireHolds(role.getPermissions());
        requireHolds(req.permissions());
        if (role.isSystemRole() && !role.getName().equals(req.name())) {
            throw ApiException.badRequest("system_role", "System roles cannot be renamed.");
        }
        if (!role.getName().equals(req.name()) && roles.existsByName(req.name())) {
            throw ApiException.conflict("role_exists", "A role with this name already exists.");
        }
        if ("ADMIN".equals(role.getName()) && !req.permissions().containsAll(Permissions.ALL.keySet())) {
            throw ApiException.badRequest("admin_role", "The ADMIN role must keep every permission.");
        }
        role.setName(req.name());
        role.setDescription(req.description());
        role.setPermissions(req.permissions());
        audit.record("ROLE_UPDATED", "role", id.toString(), "permissions=" + req.permissions());
        return toResponse(role);
    }

    @Transactional
    public void delete(UUID id) {
        Role role = find(id);
        requireHolds(role.getPermissions());
        if (role.isSystemRole()) {
            throw ApiException.badRequest("system_role", "System roles cannot be deleted.");
        }
        if (users.countByRoleId(id) > 0) {
            throw ApiException.conflict("role_in_use", "Remove this role from every user first.");
        }
        roles.delete(role);
        audit.record("ROLE_DELETED", "role", id.toString(), role.getName());
    }

    private Role find(UUID id) {
        return roles.findById(id).orElseThrow(() -> ApiException.notFound("Role"));
    }

    /** Stops privilege escalation: a caller may only grant, edit or delete permissions they hold themselves. */
    private static void requireHolds(java.util.Collection<String> permissions) {
        permissions.stream().filter(p -> !CurrentUser.hasAuthority(p)).findFirst().ifPresent(p -> {
            throw ApiException.forbidden("You cannot manage a role with permissions you do not have (" + p + ").");
        });
    }

    private void validatePermissions(RoleRequest req) {
        req.permissions().stream().filter(p -> !Permissions.isKnown(p)).findFirst().ifPresent(p -> {
            throw ApiException.badRequest("unknown_permission", "Unknown permission: " + p);
        });
    }

    private RoleResponse toResponse(Role r) {
        return new RoleResponse(r.getId(), r.getName(), r.getDescription(), r.isSystemRole(),
                new java.util.TreeSet<>(r.getPermissions()), users.countByRoleId(r.getId()));
    }
}
