package com.bagsgraphics.hmd.user;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request and response shapes for the user and role endpoints. */
public final class UserDtos {

    private UserDtos() {}

    public record UserResponse(UUID id, String email, String fullName, boolean enabled,
                               Set<String> roles, Instant lastLoginAt, Instant createdAt) {
        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getEmail(), u.getFullName(), u.isEnabled(),
                    u.roleNames(), u.getLastLoginAt(), u.getCreatedAt());
        }
    }

    public record CreateUserRequest(
            @NotBlank @Email @Size(max = 254) String email,
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Size(min = 10, max = 128, message = "must be 10 to 128 characters") String password,
            @NotNull Set<UUID> roleIds) {}

    public record UpdateUserRequest(
            @NotBlank @Size(max = 120) String fullName,
            boolean enabled,
            @NotNull Set<UUID> roleIds) {}

    public record RoleResponse(UUID id, String name, String description, boolean system,
                               Set<String> permissions, long userCount) {}

    public record RoleRequest(
            @NotBlank @Size(max = 50) @Pattern(regexp = "[A-Z][A-Z0-9_]*", message = "use CAPITALS, digits and _") String name,
            @Size(max = 255) String description,
            @NotNull Set<String> permissions) {}

    public record PermissionResponse(String code, String description) {}

    public record PermissionsResponse(List<PermissionResponse> permissions) {}
}
