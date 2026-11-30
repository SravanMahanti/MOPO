package com.mopo.config;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates an admin user on startup when MOPO_ADMIN_EMAIL is configured.
 * Used in production to bootstrap the initial platform administrator
 * without relying on demo credentials.
 */
@Component
@Order(1)
@ConditionalOnProperty(name = "mopo.admin.email")
public class AdminBootstrap implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    @Value("${mopo.admin.email}")
    private String adminEmail;

    @Value("${mopo.admin.password}")
    private String adminPassword;

    @Value("${mopo.admin.name:MOPO Admin}")
    private String adminName;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminBootstrap(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (adminEmail == null || adminEmail.isBlank()) return;
        if (adminPassword == null || adminPassword.isBlank()) {
            // Fail fast: a half-configured admin bootstrap must never silently
            // leave a production deployment without its admin account.
            throw new IllegalStateException(
                    "MOPO_ADMIN_PASSWORD must be set when MOPO_ADMIN_EMAIL is configured");
        }
        if (adminPassword.length() < 12) {
            throw new IllegalStateException(
                    "MOPO_ADMIN_PASSWORD must be at least 12 characters long");
        }
        if (!adminEmail.contains("@")) {
            throw new IllegalStateException(
                    "MOPO_ADMIN_EMAIL must be a valid email address");
        }

        if (userRepository.existsByEmail(adminEmail)) {
            log.info("Admin user {} already exists, skipping bootstrap", adminEmail);
            return;
        }

        User admin = new User(adminName, adminEmail, passwordEncoder.encode(adminPassword),
                UserRole.ADMIN, "MOPO Platform");
        userRepository.save(admin);
        log.info("Admin user created: {}", adminEmail);
    }
}
