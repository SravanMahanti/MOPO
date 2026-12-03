package com.mopo.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Fail-fast secret validation for the {@code prod} profile.
 *
 * Runs before any other startup work (order 0). If a required secret is
 * missing or weak, the application refuses to start with a clear message
 * instead of silently running with a known/default credential.
 *
 * <p>Required in prod: {@code JWT_SECRET} (random, at least 32 chars),
 * {@code DATABASE_PASSWORD}. When Stripe is enabled, {@code STRIPE_API_KEY}
 * and {@code STRIPE_WEBHOOK_SECRET} are required too. Dev/test profiles are
 * intentionally exempt — they use their own local values.</p>
 */
@Component
@Profile("prod")
@Order(0)
public class StartupSecretsValidator implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupSecretsValidator.class);

    private final Environment environment;

    public StartupSecretsValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void run(String... args) {
        List<String> problems = new ArrayList<>();

        String jwtSecret = environment.getProperty("jwt.secret", "");
        if (jwtSecret == null || jwtSecret.isBlank()) {
            problems.add("JWT_SECRET is not set (must be a random string of at least 32 characters)");
        } else if (jwtSecret.length() < 32) {
            problems.add("JWT_SECRET is shorter than 32 characters — use a random 256-bit+ value");
        } else if (jwtSecret.contains("mopo-super-secret-key")) {
            problems.add("JWT_SECRET is still the old hard-coded default — rotate it immediately");
        }

        String dbPassword = environment.getProperty("spring.datasource.password", "");
        if (dbPassword == null || dbPassword.isBlank()) {
            problems.add("DATABASE_PASSWORD is not set");
        } else if ("mopo".equals(dbPassword)) {
            problems.add("DATABASE_PASSWORD is still the dev default 'mopo' — set a strong password");
        }

        if (environment.getProperty("stripe.enabled", Boolean.class, false)) {
            if (isBlank(environment.getProperty("stripe.api-key"))) {
                problems.add("STRIPE_API_KEY is not set but Stripe is enabled");
            }
            if (isBlank(environment.getProperty("stripe.webhook-secret"))) {
                problems.add("STRIPE_WEBHOOK_SECRET is not set but Stripe is enabled");
            }
        }

        if (environment.getProperty("mopo.demo.seed-data", Boolean.class, false)) {
            problems.add("mopo.demo.seed-data is enabled in the prod profile — demo seeding is dev-only");
        }

        if (!problems.isEmpty()) {
            throw new IllegalStateException(
                    "MOPO refused to start in the prod profile:%n  - %s%n"
                            .formatted(String.join("%n  - ", problems))
                    + "Set the missing values as environment variables (see .env.example and docs/deployment.md).");
        }

        log.info("Startup secret validation passed (prod profile).");
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
