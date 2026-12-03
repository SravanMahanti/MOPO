package com.mopo.service;

import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * CSRF protection for the Instagram OAuth flow (Phase 1).
 *
 * <p>The {@code state} value is generated when the user starts the connect
 * flow, stored in their HTTP session, sent to Instagram as the OAuth
 * {@code state} parameter, and validated — once — when Instagram redirects
 * back. A callback whose {@code state} does not match the session value is
 * rejected before any code exchange happens.</p>
 */
@Service
public class InstagramOAuthStateService {

    public static final String SESSION_ATTRIBUTE = "instagram_oauth_state";

    private static final SecureRandom RANDOM = new SecureRandom();

    /** Generates an unguessable state value (256 bits, URL-safe Base64). */
    public String generateState() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public void storeState(HttpSession session, String state) {
        session.setAttribute(SESSION_ATTRIBUTE, state);
    }

    /**
     * Validates {@code returnedState} against the value stored in the
     * session and consumes it (single-use). Returns {@code false} when there
     * is no stored state, the returned state is missing, or they differ.
     */
    public boolean validateAndConsumeState(HttpSession session, String returnedState) {
        if (session == null || returnedState == null || returnedState.isBlank()) {
            return false;
        }
        Object expected = session.getAttribute(SESSION_ATTRIBUTE);
        session.removeAttribute(SESSION_ATTRIBUTE);
        return expected instanceof String && constantTimeEquals((String) expected, returnedState);
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }
}
