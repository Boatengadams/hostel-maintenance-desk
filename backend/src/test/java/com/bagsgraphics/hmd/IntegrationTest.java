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
    @Autowired protected org.springframework.jdbc.core.JdbcTemplate jdbc;

    /** Demo hostels from db/demo (loaded in tests). */
    public static final UUID HALL_A = UUID.fromString("a0000000-0000-0000-0000-000000000001");
    public static final UUID HALL_B = UUID.fromString("a0000000-0000-0000-0000-000000000002");

    protected UUID roomId(UUID hostelId, String roomNo) {
        return jdbc.queryForObject("select id from rooms where hostel_id = ? and room_no = ?", UUID.class, hostelId, roomNo);
    }

    protected UUID categoryId(String name) {
        return jdbc.queryForObject("select id from categories where name = ?", UUID.class, name);
    }

    private User newUserWithRole(String role) {
        return tx.execute(s -> {
            Role r = roles.findByName(role).orElseThrow();
            User u = new User(role.toLowerCase() + "-" + UUID.randomUUID() + "@example.test", role + " Person", passwordEncoder.encode(PASSWORD));
            u.setRoles(Set.of(r));
            return users.save(u);
        });
    }

    /** A verified student with a profile in the given room. */
    protected User newResident(UUID hostelId, String roomNo) {
        User u = newUserWithRole("RESIDENT");
        jdbc.update("insert into residents (user_id, room_id, phone, notice_accepted_at, created_at, updated_at) values (?, ?, '+233241234567', now(), now(), now())",
                u.getId(), roomId(hostelId, roomNo));
        return u;
    }

    protected User newManager(UUID... hostelIds) {
        User u = newUserWithRole("MANAGER");
        for (UUID h : hostelIds) {
            jdbc.update("insert into hostel_managers (user_id, hostel_id) values (?, ?)", u.getId(), h);
        }
        return u;
    }

    protected User newArtisan(String... trades) {
        User u = newUserWithRole("ARTISAN");
        jdbc.update("insert into artisans (user_id, phone, active, created_at, updated_at) values (?, '+233201112222', true, now(), now())", u.getId());
        for (String t : trades) {
            jdbc.update("insert into artisan_categories (artisan_id, category_id) values (?, ?)", u.getId(), categoryId(t));
        }
        return u;
    }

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
