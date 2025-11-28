package com.mopo.entity;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class InstagramTokenTest {

    @Test
    void testDefaultConstructor() {
        InstagramToken token = new InstagramToken();
        
        assertNull(token.getId());
        assertNull(token.getAccessToken());
        assertNull(token.getInstagramUserId());
        assertNull(token.getInstagramUsername());
        assertNull(token.getExpiresAt());
        assertNotNull(token.getCreatedAt());
        assertNull(token.getUser());
    }

    @Test
    void testParameterizedConstructor() {
        User user = new User("Test User", "test@example.com", "password", UserRole.B2B_USER, "Test Company");
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(60);
        
        InstagramToken token = new InstagramToken("access_token_123", "ig_user_456", "testuser", user, expiresAt);
        
        assertEquals("access_token_123", token.getAccessToken());
        assertEquals("ig_user_456", token.getInstagramUserId());
        assertEquals("testuser", token.getInstagramUsername());
        assertEquals(user, token.getUser());
        assertEquals(expiresAt, token.getExpiresAt());
        assertNotNull(token.getCreatedAt());
    }

    @Test
    void testSettersAndGetters() {
        InstagramToken token = new InstagramToken();
        User user = new User("Test User", "test@example.com", "password", UserRole.B2B_USER, "Test Company");
        LocalDateTime expiresAt = LocalDateTime.of(2024, 8, 15, 10, 30);
        LocalDateTime createdAt = LocalDateTime.of(2024, 6, 15, 10, 30);
        
        token.setId(1L);
        token.setAccessToken("new_access_token");
        token.setInstagramUserId("ig_123");
        token.setInstagramUsername("newusername");
        token.setExpiresAt(expiresAt);
        token.setCreatedAt(createdAt);
        token.setUser(user);
        
        assertEquals(1L, token.getId());
        assertEquals("new_access_token", token.getAccessToken());
        assertEquals("ig_123", token.getInstagramUserId());
        assertEquals("newusername", token.getInstagramUsername());
        assertEquals(expiresAt, token.getExpiresAt());
        assertEquals(createdAt, token.getCreatedAt());
        assertEquals(user, token.getUser());
    }

    @Test
    void testIsExpiredWhenNotExpired() {
        User user = new User("Test User", "test@example.com", "password", UserRole.B2B_USER);
        LocalDateTime expiresAt = LocalDateTime.now().plusDays(30);
        
        InstagramToken token = new InstagramToken("token", "userId", "username", user, expiresAt);
        
        assertFalse(token.isExpired());
    }

    @Test
    void testIsExpiredWhenExpired() {
        User user = new User("Test User", "test@example.com", "password", UserRole.B2B_USER);
        LocalDateTime expiresAt = LocalDateTime.now().minusDays(1);
        
        InstagramToken token = new InstagramToken("token", "userId", "username", user, expiresAt);
        
        assertTrue(token.isExpired());
    }

    @Test
    void testIsExpiredWhenExpiresAtIsNull() {
        InstagramToken token = new InstagramToken();
        token.setExpiresAt(null);
        
        assertFalse(token.isExpired());
    }

    @Test
    void testCreatedAtIsSetOnCreation() {
        LocalDateTime before = LocalDateTime.now();
        InstagramToken token = new InstagramToken();
        LocalDateTime after = LocalDateTime.now();
        
        assertNotNull(token.getCreatedAt());
        assertTrue(!token.getCreatedAt().isBefore(before));
        assertTrue(!token.getCreatedAt().isAfter(after));
    }

    @Test
    void testUserAssociation() {
        InstagramToken token = new InstagramToken();
        assertNull(token.getUser());
        
        User user = new User("Studio Admin", "studio@mopo.com", "password", UserRole.B2B_USER, "Warner Bros");
        token.setUser(user);
        
        assertEquals(user, token.getUser());
        assertEquals("studio@mopo.com", token.getUser().getEmail());
        assertEquals(UserRole.B2B_USER, token.getUser().getRole());
    }

    @Test
    void testTokenRefreshScenario() {
        User user = new User("Test User", "test@example.com", "password", UserRole.B2B_USER);
        LocalDateTime initialExpiry = LocalDateTime.now().plusDays(60);
        
        InstagramToken token = new InstagramToken("initial_token", "userId", "username", user, initialExpiry);
        
        // Simulate token refresh
        LocalDateTime newExpiry = LocalDateTime.now().plusDays(60);
        token.setAccessToken("refreshed_token");
        token.setExpiresAt(newExpiry);
        
        assertEquals("refreshed_token", token.getAccessToken());
        assertEquals(newExpiry, token.getExpiresAt());
        assertFalse(token.isExpired());
    }
}
