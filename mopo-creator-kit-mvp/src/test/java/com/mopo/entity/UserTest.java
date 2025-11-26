package com.mopo.entity;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UserTest {

    @Test
    void testDefaultConstructor() {
        User user = new User();
        assertNull(user.getId());
        assertNull(user.getName());
        assertNull(user.getEmail());
        assertNull(user.getPassword());
        assertNull(user.getRole());
        assertNull(user.getCompanyName());
    }

    @Test
    void testNameOnlyConstructor() {
        User user = new User("John Doe");
        assertEquals("John Doe", user.getName());
        assertNull(user.getEmail());
        assertNull(user.getPassword());
        assertNull(user.getRole());
    }

    @Test
    void testBasicConstructor() {
        User user = new User("John Doe", "john@example.com", "password123", UserRole.B2C_USER);
        assertEquals("John Doe", user.getName());
        assertEquals("john@example.com", user.getEmail());
        assertEquals("password123", user.getPassword());
        assertEquals(UserRole.B2C_USER, user.getRole());
        assertNull(user.getCompanyName());
    }

    @Test
    void testFullConstructor() {
        User user = new User("Studio Admin", "admin@studio.com", "securepass", UserRole.B2B_USER, "Warner Bros");
        assertEquals("Studio Admin", user.getName());
        assertEquals("admin@studio.com", user.getEmail());
        assertEquals("securepass", user.getPassword());
        assertEquals(UserRole.B2B_USER, user.getRole());
        assertEquals("Warner Bros", user.getCompanyName());
    }

    @Test
    void testSettersAndGetters() {
        User user = new User();
        
        user.setId(1L);
        user.setName("Test User");
        user.setEmail("test@example.com");
        user.setPassword("testpassword");
        user.setRole(UserRole.B2C_USER);
        user.setCompanyName("Test Company");

        assertEquals(1L, user.getId());
        assertEquals("Test User", user.getName());
        assertEquals("test@example.com", user.getEmail());
        assertEquals("testpassword", user.getPassword());
        assertEquals(UserRole.B2C_USER, user.getRole());
        assertEquals("Test Company", user.getCompanyName());
    }

    @Test
    void testB2BUserWithCompany() {
        User user = new User("Studio User", "studio@mopo.com", "pass123", UserRole.B2B_USER, "Paramount");
        assertEquals(UserRole.B2B_USER, user.getRole());
        assertEquals("Paramount", user.getCompanyName());
    }

    @Test
    void testB2CUserWithoutCompany() {
        User user = new User("Fan User", "fan@mopo.com", "pass123", UserRole.B2C_USER, null);
        assertEquals(UserRole.B2C_USER, user.getRole());
        assertNull(user.getCompanyName());
    }
}
