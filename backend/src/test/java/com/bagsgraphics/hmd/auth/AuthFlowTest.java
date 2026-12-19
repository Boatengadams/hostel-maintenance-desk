package com.bagsgraphics.hmd.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import com.bagsgraphics.hmd.IntegrationTest;
import com.bagsgraphics.hmd.user.User;

class AuthFlowTest extends IntegrationTest {

    @Test
    void loginReturnsAccessTokenAndHttpOnlyStrictRefreshCookie() throws Exception {
        MvcResult r = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        Cookie c = refreshCookie(r);
        assertThat(c).isNotNull();
        assertThat(c.isHttpOnly()).isTrue();
        assertThat(c.getPath()).isEqualTo("/api/auth");
        assertThat(r.getResponse().getHeader("Set-Cookie")).contains("SameSite=Strict");
        assertThat(r.getResponse().getContentAsString()).contains("\"accessToken\"").contains("users:write");
    }

    @Test
    void wrongPasswordAndUnknownEmailGiveTheSameAnswer() throws Exception {
        String a = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + ADMIN_EMAIL + "\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        String b = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.test\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertThat(a).isEqualTo(b);
    }

    @Test
    void meNeedsAValidToken() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("unauthenticated"));
        mvc.perform(get("/api/auth/me").header("Authorization", bearer("not-a-jwt"))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(adminToken())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ADMIN_EMAIL))
                .andExpect(jsonPath("$.roles[0]").value("ADMIN"));
    }

    @Test
    void refreshRotatesAndReuseEndsTheWholeSession() throws Exception {
        User u = newUser();
        Cookie first = refreshCookie(login(u.getEmail(), PASSWORD));

        MvcResult r2 = mvc.perform(post("/api/auth/refresh").cookie(first).header(AuthController.CLIENT_HEADER, "web"))
                .andExpect(status().isOk()).andReturn();
        Cookie second = refreshCookie(r2);
        assertThat(second.getValue()).isNotEqualTo(first.getValue());

        // Reusing the old token is treated as theft...
        mvc.perform(post("/api/auth/refresh").cookie(first).header(AuthController.CLIENT_HEADER, "web"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("session_revoked"));
        // ...so the newest token in the family stops working too.
        mvc.perform(post("/api/auth/refresh").cookie(second).header(AuthController.CLIENT_HEADER, "web"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshAndLogoutRequireTheClientHeader() throws Exception {
        Cookie c = refreshCookie(login(ADMIN_EMAIL, ADMIN_PASSWORD));
        mvc.perform(post("/api/auth/refresh").cookie(c)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout").cookie(c)).andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/refresh")
                .header(AuthController.CLIENT_HEADER, "web")).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshAndClearsCookie() throws Exception {
        User u = newUser();
        Cookie c = refreshCookie(login(u.getEmail(), PASSWORD));
        MvcResult out = mvc.perform(post("/api/auth/logout").cookie(c).header(AuthController.CLIENT_HEADER, "web"))
                .andExpect(status().isNoContent()).andReturn();
        assertThat(out.getResponse().getHeader("Set-Cookie")).contains("Max-Age=0");
        mvc.perform(post("/api/auth/refresh").cookie(c).header(AuthController.CLIENT_HEADER, "web"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void forgotAndResetPassword() throws Exception {
        User u = newUser();
        // Someone locks the account by guessing; the owner's reset must still get them back in.
        for (int i = 0; i < LoginAttempts.MAX_FAILURES; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"%s\",\"password\":\"guess-%d\"}".formatted(u.getEmail(), i))).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + u.getEmail().toUpperCase() + "\"}")).andExpect(status().isAccepted());
        // Unknown emails get the same answer.
        mvc.perform(post("/api/auth/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"ghost@example.test\"}")).andExpect(status().isAccepted());

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(emailSender, timeout(5000)).send(eq(u.getEmail()), anyString(), body.capture());
        Matcher m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(body.getValue());
        assertThat(m.find()).isTrue();
        String token = m.group(1);

        mvc.perform(post("/api/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"password\":\"short\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.password").exists());
        mvc.perform(post("/api/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"password\":\"Brand-New-Pass-9\"}")).andExpect(status().isNoContent());
        // Single use.
        mvc.perform(post("/api/auth/password/reset").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"" + token + "\",\"password\":\"Another-Pass-99\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid_reset_token"));

        login(u.getEmail(), "Brand-New-Pass-9");
    }

    @Test
    void changePasswordChecksCurrentAndEndsSessions() throws Exception {
        User u = newUser();
        MvcResult r = login(u.getEmail(), PASSWORD);
        String token = com.jayway.jsonpath.JsonPath.read(r.getResponse().getContentAsString(), "$.accessToken");

        mvc.perform(post("/api/auth/me/password").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"wrong-one-123\",\"newPassword\":\"Changed-Pass-77\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("wrong_password"));
        mvc.perform(post("/api/auth/me/password").header("Authorization", bearer(token)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"Changed-Pass-77\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/auth/refresh").cookie(refreshCookie(r)).header(AuthController.CLIENT_HEADER, "web"))
                .andExpect(status().isUnauthorized());
        login(u.getEmail(), "Changed-Pass-77");
    }

    @Test
    void updateOwnName() throws Exception {
        User u = newUser();
        mvc.perform(patch("/api/auth/me").header("Authorization", bearer(token(u.getEmail(), PASSWORD)))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"  New Name  \"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("New Name"));
    }

    @Test
    void securityHeadersArePresent() throws Exception {
        mvc.perform(get("/api/auth/me").header("Authorization", bearer(adminToken())))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "no-referrer"));
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void parallelRefreshesWithOneTokenLetOnlyOneThrough() throws Exception {
        User u = newUser();
        Cookie c = refreshCookie(login(u.getEmail(), PASSWORD));
        var pool = java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            var calls = java.util.stream.IntStream.range(0, 4).mapToObj(i -> pool.submit(() ->
                    mvc.perform(post("/api/auth/refresh").cookie(c).header(AuthController.CLIENT_HEADER, "web"))
                            .andReturn().getResponse().getStatus())).toList();
            long ok = 0;
            for (var f : calls) {
                if (f.get() == 200) ok++;
            }
            assertThat(ok).isLessThanOrEqualTo(1);
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void tenWrongPasswordsLockThatAccountNotEveryone() throws Exception {
        User u = newUser();
        for (int i = 0; i < 10; i++) {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"%s\",\"password\":\"wrong-one-%d\"}".formatted(u.getEmail(), i))).andExpect(status().isUnauthorized());
        }
        // Even the right password is refused for now; another account is unaffected.
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(u.getEmail(), PASSWORD)))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("rate_limited"));
        login(newUser().getEmail(), PASSWORD);
    }

    @Test
    void overlongPasswordsAndLinkNamesAreRefusedCleanly() throws Exception {
        User u = newUser();
        String t = token(u.getEmail(), PASSWORD);
        String long80 = "a".repeat(40) + "é".repeat(20); // 80 bytes in UTF-8, 60 characters
        mvc.perform(post("/api/auth/me/password").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(PASSWORD, long80)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("password_too_long"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(u.getEmail(), long80))).andExpect(status().isUnauthorized());
        mvc.perform(patch("/api/auth/me").header("Authorization", bearer(t)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Pay at https://evil.example\"}")).andExpect(status().isBadRequest());
    }
}
