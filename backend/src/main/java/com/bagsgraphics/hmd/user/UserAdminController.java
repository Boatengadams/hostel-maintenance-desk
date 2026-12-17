package com.bagsgraphics.hmd.user;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bagsgraphics.hmd.common.PageResponse;
import com.bagsgraphics.hmd.user.UserDtos.CreateUserRequest;
import com.bagsgraphics.hmd.user.UserDtos.PermissionResponse;
import com.bagsgraphics.hmd.user.UserDtos.RoleRequest;
import com.bagsgraphics.hmd.user.UserDtos.RoleResponse;
import com.bagsgraphics.hmd.user.UserDtos.UpdateUserRequest;
import com.bagsgraphics.hmd.user.UserDtos.UserResponse;

@RestController
@RequestMapping("/api/admin")
public class UserAdminController {

    private final UserService userService;
    private final RoleService roleService;

    public UserAdminController(UserService userService, RoleService roleService) {
        this.userService = userService;
        this.roleService = roleService;
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('users:read')")
    public PageResponse<UserResponse> users(@RequestParam(required = false) String q,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size) {
        return userService.search(q, PageResponse.pageable(page, size, Sort.by("fullName")));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasAuthority('users:read')")
    public UserResponse user(@PathVariable UUID id) {
        return userService.get(id);
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('users:write')")
    public UserResponse createUser(@Valid @RequestBody CreateUserRequest req) {
        return userService.create(req);
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasAuthority('users:write')")
    public UserResponse updateUser(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest req) {
        return userService.update(id, req);
    }

    @GetMapping("/roles")
    @PreAuthorize("hasAuthority('roles:read') or hasAuthority('users:write')")
    public List<RoleResponse> roles() {
        return roleService.list();
    }

    @GetMapping("/permissions")
    @PreAuthorize("hasAuthority('roles:read')")
    public List<PermissionResponse> permissions() {
        return roleService.permissions();
    }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAuthority('roles:write')")
    public RoleResponse createRole(@Valid @RequestBody RoleRequest req) {
        return roleService.create(req);
    }

    @PutMapping("/roles/{id}")
    @PreAuthorize("hasAuthority('roles:write')")
    public RoleResponse updateRole(@PathVariable UUID id, @Valid @RequestBody RoleRequest req) {
        return roleService.update(id, req);
    }

    @DeleteMapping("/roles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('roles:write')")
    public void deleteRole(@PathVariable UUID id) {
        roleService.delete(id);
    }
}
