package com.mopo.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.*;

class InstagramOAuthStateServiceTest {

    private final InstagramOAuthStateService service = new InstagramOAuthStateService();

    @Test
    void generateStateProducesUniqueUrlSafeValues() {
        String a = service.generateState();
        String b = service.generateState();
        assertNotEquals(a, b);
        assertFalse(a.contains("+"));
        assertFalse(a.contains("/"));
        assertFalse(a.contains("="));
        assertTrue(a.length() >= 40);
    }

    @Test
    void matchingStateValidatesAndIsSingleUse() {
        MockHttpSession session = new MockHttpSession();
        String state = service.generateState();
        service.storeState(session, state);
        assertTrue(service.validateAndConsumeState(session, state));
        // Consumed: the same state must not validate twice.
        assertFalse(service.validateAndConsumeState(session, state));
    }

    @Test
    void mismatchedStateFails() {
        MockHttpSession session = new MockHttpSession();
        service.storeState(session, service.generateState());
        assertFalse(service.validateAndConsumeState(session, "attacker-forged-state"));
    }

    @Test
    void missingStateFails() {
        MockHttpSession session = new MockHttpSession();
        assertFalse(service.validateAndConsumeState(session, "anything"));
        assertFalse(service.validateAndConsumeState(session, null));
        assertFalse(service.validateAndConsumeState(null, "anything"));
    }

    @Test
    void failedValidationStillConsumesStoredState() {
        MockHttpSession session = new MockHttpSession();
        String state = service.generateState();
        service.storeState(session, state);
        assertFalse(service.validateAndConsumeState(session, "wrong"));
        // The stored state was consumed by the failed attempt, so even the
        // correct value no longer validates — an attacker cannot keep
        // guessing against the same stored state.
        assertFalse(service.validateAndConsumeState(session, state));
    }
}
