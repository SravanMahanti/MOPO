package com.mopo.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SupercutStatusTest {

    @Test
    void testPendingStatusExists() {
        assertNotNull(SupercutStatus.PENDING);
        assertEquals("PENDING", SupercutStatus.PENDING.name());
    }

    @Test
    void testProcessingStatusExists() {
        assertNotNull(SupercutStatus.PROCESSING);
        assertEquals("PROCESSING", SupercutStatus.PROCESSING.name());
    }

    @Test
    void testReadyStatusExists() {
        assertNotNull(SupercutStatus.READY);
        assertEquals("READY", SupercutStatus.READY.name());
    }

    @Test
    void testPublishedStatusExists() {
        assertNotNull(SupercutStatus.PUBLISHED);
        assertEquals("PUBLISHED", SupercutStatus.PUBLISHED.name());
    }

    @Test
    void testFailedStatusExists() {
        assertNotNull(SupercutStatus.FAILED);
        assertEquals("FAILED", SupercutStatus.FAILED.name());
    }

    @Test
    void testEnumValues() {
        SupercutStatus[] statuses = SupercutStatus.values();
        assertEquals(5, statuses.length);
    }

    @Test
    void testValueOf() {
        assertEquals(SupercutStatus.PENDING, SupercutStatus.valueOf("PENDING"));
        assertEquals(SupercutStatus.PROCESSING, SupercutStatus.valueOf("PROCESSING"));
        assertEquals(SupercutStatus.READY, SupercutStatus.valueOf("READY"));
        assertEquals(SupercutStatus.PUBLISHED, SupercutStatus.valueOf("PUBLISHED"));
        assertEquals(SupercutStatus.FAILED, SupercutStatus.valueOf("FAILED"));
    }

    @Test
    void testInvalidValueOfThrowsException() {
        assertThrows(IllegalArgumentException.class, () -> SupercutStatus.valueOf("INVALID_STATUS"));
    }

    @Test
    void testOrdinalValues() {
        assertEquals(0, SupercutStatus.PENDING.ordinal());
        assertEquals(1, SupercutStatus.PROCESSING.ordinal());
        assertEquals(2, SupercutStatus.READY.ordinal());
        assertEquals(3, SupercutStatus.PUBLISHED.ordinal());
        assertEquals(4, SupercutStatus.FAILED.ordinal());
    }
}
