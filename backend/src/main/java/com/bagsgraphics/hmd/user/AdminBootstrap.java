package com.bagsgraphics.hmd.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Lazy;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bagsgraphics.hmd.common.AppProperties;

/** Creates the first admin from BOOTSTRAP_ADMIN_* when the users table is empty. */
// Scheduled jobs and start-up work must run even when the app starts lazily (render profile).
@Lazy(false)
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties props;

    public AdminBootstrap(UserRepository users, RoleRepository roles, PasswordEncoder passwordEncoder, AppProperties props) {
        this.users = users;
        this.roles = roles;
        this.passwordEncoder = passwordEncoder;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.count() > 0) {
            return;
        }
        AppProperties.Bootstrap b = props.bootstrap();
        if (b.adminEmail() == null || b.adminEmail().isBlank() || b.adminPassword() == null || b.adminPassword().length() < 10) {
            log.warn("No users exist and BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD (min 10 chars) are not set. No admin was created.");
            return;
        }
        Role admin = roles.findByName("ADMIN").orElseThrow(() -> new IllegalStateException("ADMIN role missing; check migrations"));
        User user = new User(b.adminEmail(), b.adminName(), passwordEncoder.encode(b.adminPassword()));
        user.getRoles().add(admin);
        users.save(user);
        log.info("Created first admin account {}", user.getEmail());
    }
}
