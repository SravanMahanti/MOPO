package com.mopo.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserRoleTest {

    @Test
    void testB2BUserRoleExists() {
        assertNotNull(UserRole.B2B_USER);
        assertEquals("B2B_USER", UserRole.B2B_USER.name());
    }

    @Test
    void testB2CUserRoleExists() {
        assertNotNull(UserRole.B2C_USER);
        assertEquals("B2C_USER", UserRole.B2C_USER.name());
    }

    @Test
    void testAdminRoleExists() {
        assertNotNull(UserRole.ADMIN);
        assertEquals("ADMIN", UserRole.ADMIN.name());
    }

    @Test
    void testVerifiedActorRoleExists() {
        // P1c: actors verified by MOPO (manual, admin-only) post via magic link.
        assertNotNull(UserRole.VERIFIED_ACTOR);
        assertEquals("VERIFIED_ACTOR", UserRole.VERIFIED_ACTOR.name());
    }

    @Test
    void testEnumValues() {
        UserRole[] roles = UserRole.values();
        assertEquals(4, roles.length);
    }

    @Test
    void testValueOf() {
        assertEquals(UserRole.B2B_USER, UserRole.valueOf("B2B_USER"));
        assertEquals(UserRole.B2C_USER, UserRole.valueOf("B2C_USER"));
    }

    @Test
    void testInvalidValueOfThrowsException() {
        assertThrows(IllegalArgumentException.class, () -> UserRole.valueOf("INVALID_ROLE"));
    }
}
