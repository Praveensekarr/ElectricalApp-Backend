package com.balajielectricals.store.security;

import com.balajielectricals.store.config.AppProperties;
import com.balajielectricals.store.domain.AdminUser;
import com.balajielectricals.store.repository.AdminUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Creates the first store-manager account from ADMIN_USERNAME / ADMIN_PASSWORD. Never overwrites an existing
 * account, so changing the env var later does not silently reset a password.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
    private static final int MIN_PASSWORD_LENGTH = 12;

    private final AppProperties.Admin admin;
    private final AdminUserRepository users;
    private final PasswordEncoder encoder;

    public AdminBootstrap(AppProperties props, AdminUserRepository users, PasswordEncoder encoder) {
        this.admin = props.admin();
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        String username = admin.username() == null ? "" : admin.username().trim().toLowerCase(Locale.ROOT);
        String password = admin.password() == null ? "" : admin.password();

        if (username.isEmpty() || password.isEmpty()) {
            if (users.count() == 0) {
                log.warn("No admin account exists. Set ADMIN_USERNAME and ADMIN_PASSWORD and restart to create one.");
            }
            return;
        }
        if (users.findByUsername(username).isPresent()) {
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("ADMIN_PASSWORD must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        users.save(new AdminUser(username, encoder.encode(password)));
        log.info("Created admin account '{}'", username);
    }
}
