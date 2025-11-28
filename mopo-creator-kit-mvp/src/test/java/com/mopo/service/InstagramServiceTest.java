package com.mopo.service;

import com.mopo.config.InstagramConfig;
import com.mopo.entity.InstagramToken;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.InstagramTokenRepository;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class InstagramServiceTest {

    @Autowired
    private InstagramService instagramService;

    @Autowired
    private InstagramConfig instagramConfig;

    @Autowired
    private InstagramTokenRepository instagramTokenRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User testUser;

    @BeforeEach
    void setUp() {
        instagramTokenRepository.deleteAll();
        userRepository.deleteAll();

        testUser = new User("Test User", "test@example.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Test Company");
        userRepository.save(testUser);
    }

    @Test
    void testIsConfigured() {
        // In test profile, Instagram should not be configured
        assertFalse(instagramService.isConfigured());
    }

    @Test
    void testGetAuthorizationUrlThrowsWhenNotConfigured() {
        assertThrows(IllegalStateException.class, () -> {
            instagramService.getAuthorizationUrl();
        });
    }

    @Test
    void testGetTokenForUserWhenNoToken() {
        Optional<InstagramToken> token = instagramService.getTokenForUser(testUser);

        assertFalse(token.isPresent());
    }

    @Test
    void testGetTokenForUserWithValidToken() {
        InstagramToken token = new InstagramToken(
            "access_token",
            "ig_user_123",
            "testuser",
            testUser,
            LocalDateTime.now().plusDays(30)
        );
        instagramTokenRepository.save(token);

        Optional<InstagramToken> found = instagramService.getTokenForUser(testUser);

        assertTrue(found.isPresent());
        assertEquals("access_token", found.get().getAccessToken());
    }

    @Test
    void testGetTokenForUserWithExpiredToken() {
        InstagramToken token = new InstagramToken(
            "expired_token",
            "ig_user_123",
            "testuser",
            testUser,
            LocalDateTime.now().minusDays(1) // Expired
        );
        instagramTokenRepository.save(token);

        Optional<InstagramToken> found = instagramService.getTokenForUser(testUser);

        assertFalse(found.isPresent());
    }

    @Test
    void testDisconnectUser() {
        InstagramToken token = new InstagramToken(
            "access_token",
            "ig_user_123",
            "testuser",
            testUser,
            LocalDateTime.now().plusDays(30)
        );
        instagramTokenRepository.save(token);

        assertTrue(instagramTokenRepository.findByUser(testUser).isPresent());

        instagramService.disconnectUser(testUser);

        assertFalse(instagramTokenRepository.findByUser(testUser).isPresent());
    }

    @Test
    void testDisconnectUserWhenNoToken() {
        // Should not throw exception
        instagramService.disconnectUser(testUser);

        assertFalse(instagramTokenRepository.findByUser(testUser).isPresent());
    }

    @Test
    void testInstagramConfigDefaults() {
        assertNotNull(instagramConfig.getAuthorizationUrl());
        assertNotNull(instagramConfig.getTokenUrl());
        assertNotNull(instagramConfig.getGraphApiUrl());
        
        assertEquals("https://api.instagram.com/oauth/authorize", instagramConfig.getAuthorizationUrl());
        assertEquals("https://api.instagram.com/oauth/access_token", instagramConfig.getTokenUrl());
        assertEquals("https://graph.instagram.com", instagramConfig.getGraphApiUrl());
    }

    @Test
    void testInstagramConfigIsConfiguredFalseWhenMissing() {
        // In test profile, no Instagram credentials are set
        assertFalse(instagramConfig.isConfigured());
    }

    @Test
    void testMultipleUsersCanHaveTokens() {
        User user1 = testUser;
        User user2 = new User("User 2", "user2@example.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Company 2");
        userRepository.save(user2);

        InstagramToken token1 = new InstagramToken("token1", "ig_user1", "user1", user1, LocalDateTime.now().plusDays(30));
        instagramTokenRepository.save(token1);

        InstagramToken token2 = new InstagramToken("token2", "ig_user2", "user2", user2, LocalDateTime.now().plusDays(30));
        instagramTokenRepository.save(token2);

        Optional<InstagramToken> found1 = instagramService.getTokenForUser(user1);
        Optional<InstagramToken> found2 = instagramService.getTokenForUser(user2);

        assertTrue(found1.isPresent());
        assertEquals("token1", found1.get().getAccessToken());
        assertTrue(found2.isPresent());
        assertEquals("token2", found2.get().getAccessToken());
    }
}
