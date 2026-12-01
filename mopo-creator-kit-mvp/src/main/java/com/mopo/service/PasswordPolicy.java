package com.mopo.service;

import java.util.Optional;

/**
 * Server-side password rules for registration (Phase 1).
 *
 * <p>Rules: at least 12 characters, with at least one upper-case letter, one
 * lower-case letter, one digit, and one special (non-alphanumeric) character.
 * The same rules are enforced by {@code AuthApiController} on
 * {@code POST /api/v1/auth/register}. The legacy Thymeleaf form register
 * ({@code POST /register} in {@code AuthController}) does NOT yet enforce
 * these rules — see the Phase 1 report; it should inherit them when that
 * form is migrated or removed (Phase 2).</p>
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;

    public static final String REQUIREMENTS_MESSAGE =
            "Password must be at least 12 characters and include an upper-case letter, "
            + "a lower-case letter, a digit, and a special character";

    private PasswordPolicy() {
    }

    /** Returns empty when the password satisfies the policy, otherwise the reason it fails. */
    public static Optional<String> validate(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            return Optional.of(REQUIREMENTS_MESSAGE);
        }
        boolean hasUpper = false;
        boolean hasLower = false;
        boolean hasDigit = false;
        boolean hasSpecial = false;
        for (char c : password.toCharArray()) {
            if (Character.isUpperCase(c)) {
                hasUpper = true;
            } else if (Character.isLowerCase(c)) {
                hasLower = true;
            } else if (Character.isDigit(c)) {
                hasDigit = true;
            } else {
                hasSpecial = true;
            }
        }
        if (!hasUpper || !hasLower || !hasDigit || !hasSpecial) {
            return Optional.of(REQUIREMENTS_MESSAGE);
        }
        return Optional.empty();
    }

    public static boolean isValid(String password) {
        return validate(password).isEmpty();
    }
}
