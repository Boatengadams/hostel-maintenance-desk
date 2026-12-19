package com.bagsgraphics.hmd.auth;

import java.util.Set;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bagsgraphics.hmd.common.ApiException;
import com.bagsgraphics.hmd.common.AppProperties;
import com.bagsgraphics.hmd.common.CurrentUser;
import com.bagsgraphics.hmd.user.User;
import com.bagsgraphics.hmd.user.UserService;

/**
 * Access tokens travel in the JSON body and live only in browser memory.
 * Refresh tokens live in an httpOnly, SameSite=Strict cookie scoped to /api/auth.
 * Cookie-using endpoints also require the X-BG-Client header, which a cross-site form cannot send.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    public static final String REFRESH_COOKIE = "bg_refresh";
    public static final String CLIENT_HEADER = "X-BG-Client";

    private final AuthService auth;
    private final UserService userService;
    private final AppProperties props;

    public AuthController(AuthService auth, UserService userService, AppProperties props) {
        this.auth = auth;
        this.userService = userService;
        this.props = props;
    }

    public record LoginRequest(@NotBlank @Email String email, @NotBlank @Size(max = 128) String password) {}

    public record ForgotRequest(@NotBlank @Email String email) {}

    public record ResetRequest(@NotBlank String token,
                               @NotBlank @Size(min = 10, max = 128, message = "must be 10 to 128 characters") String password) {}

    public record ChangePasswordRequest(@NotBlank String currentPassword,
                                        @NotBlank @Size(min = 10, max = 128, message = "must be 10 to 128 characters") String newPassword) {}

    public record UpdateProfileRequest(@NotBlank @Size(max = 120)
                                       @jakarta.validation.constraints.Pattern(regexp = "\\s*\\p{L}[\\p{L} .'-]*\\s*", message = "use letters, spaces and . ' - only") String fullName) {}

    public record MeResponse(UUID id, String email, String fullName, Set<String> roles, Set<String> permissions) {
        static MeResponse from(User u) {
            return new MeResponse(u.getId(), u.getEmail(), u.getFullName(), u.roleNames(), u.permissions());
        }
    }

    public record SessionResponse(String accessToken, long expiresIn, MeResponse user) {}

    @PostMapping("/login")
    public ResponseEntity<SessionResponse> login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        AuthService.Session s = auth.login(req.email(), req.password(), http.getRemoteAddr(), http.getHeader(HttpHeaders.USER_AGENT));
        return withCookie(s);
    }

    @PostMapping("/refresh")
    public ResponseEntity<SessionResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refresh,
                                                   @RequestHeader(name = CLIENT_HEADER, required = false) String client,
                                                   HttpServletRequest http) {
        requireClientHeader(client);
        AuthService.Session s = auth.refresh(refresh, http.getRemoteAddr(), http.getHeader(HttpHeaders.USER_AGENT));
        return withCookie(s);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refresh,
                                       @RequestHeader(name = CLIENT_HEADER, required = false) String client) {
        requireClientHeader(client);
        auth.logout(refresh);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", 0).toString()).build();
    }

    @PostMapping("/password/forgot")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgot(@Valid @RequestBody ForgotRequest req) {
        auth.requestPasswordReset(req.email());
    }

    @PostMapping("/password/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@Valid @RequestBody ResetRequest req) {
        auth.resetPassword(req.token(), req.password());
    }

    @GetMapping("/me")
    public MeResponse me() {
        return MeResponse.from(userService.find(CurrentUser.requireId()));
    }

    @PatchMapping("/me")
    public MeResponse updateMe(@Valid @RequestBody UpdateProfileRequest req) {
        UUID id = CurrentUser.requireId();
        userService.updateOwnName(id, req.fullName());
        return MeResponse.from(userService.find(id));
    }

    @PostMapping("/me/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        auth.changePassword(CurrentUser.requireId(), req.currentPassword(), req.newPassword());
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", 0).toString()).build();
    }

    private ResponseEntity<SessionResponse> withCookie(AuthService.Session s) {
        ResponseCookie c = cookie(s.refreshToken(), props.jwt().refreshTtl().toSeconds());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, c.toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new SessionResponse(s.accessToken(), s.expiresIn(), MeResponse.from(s.user())));
    }

    private ResponseCookie cookie(String value, long maxAgeSeconds) {
        return ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(props.cookie().secure())
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(maxAgeSeconds)
                .build();
    }

    private static void requireClientHeader(String client) {
        if (client == null || client.isBlank()) {
            throw ApiException.forbidden("Missing " + CLIENT_HEADER + " header.");
        }
    }
}
