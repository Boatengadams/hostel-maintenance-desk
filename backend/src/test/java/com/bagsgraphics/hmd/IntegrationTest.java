package com.bagsgraphics.hmd;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;

import com.bagsgraphics.hmd.auth.AuthController;
import com.bagsgraphics.hmd.notification.EmailSender;
import com.bagsgraphics.hmd.user.Role;
import com.bagsgraphics.hmd.user.RoleRepository;
import com.bagsgraphics.hmd.user.User;
import com.bagsgraphics.hmd.user.UserRepository;

/** Full app + real Postgres (Testcontainers). All subclasses share one context and one container. */
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-test-secret-test-secret-0123456789",
        "app.cookie.secure=false",
        "app.bootstrap.admin-email=" + IntegrationTest.ADMIN_EMAIL,
        "app.bootstrap.admin-password=" + IntegrationTest.ADMIN_PASSWORD,
        "app.storage.local-dir=target/test-uploads",
        "app.rate-limit.auth-per-minute=10000",
        "spring.flyway.locations=classpath:db/migration,classpath:db/demo"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {

    public static final String ADMIN_EMAIL = "admin@example.test";
    public static final String ADMIN_PASSWORD = "Admin-Password-1";
    public static final String PASSWORD = "User-Password-1";

    @Autowired protected MockMvc mvc;
    @Autowired protected UserRepository users;
    @Autowired protected RoleRepository roles;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected TransactionTemplate tx;

    @MockitoBean protected EmailSender emailSender;

    protected MvcResult login(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk()).andReturn();
    }

    protected String token(String email, String password) throws Exception {
        return JsonPath.read(login(email, password).getResponse().getContentAsString(), "$.accessToken");
    }

    protected String adminToken() throws Exception {
        return token(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }

    protected static Cookie refreshCookie(MvcResult result) {
        return result.getResponse().getCookie(AuthController.REFRESH_COOKIE);
    }

    /** Creates an enabled user with the USER role and a unique email. */
    protected User newUser() {
        return tx.execute(s -> {
            Role userRole = roles.findByName("USER").orElseThrow();
            User u = new User("user-" + UUID.randomUUID() + "@example.test", "Test User", passwordEncoder.encode(PASSWORD));
            u.setRoles(Set.of(userRole));
            return users.save(u);
        });
    }
}
