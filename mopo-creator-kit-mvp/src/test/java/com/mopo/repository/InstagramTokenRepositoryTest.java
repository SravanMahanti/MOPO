package com.mopo.repository;

import com.mopo.entity.InstagramToken;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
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
class InstagramTokenRepositoryTest {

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
    void testSaveInstagramToken() {
        InstagramToken token = new InstagramToken(
            "access_token_123",
            "ig_user_456",
            "testuser",
            testUser,
            LocalDateTime.now().plusDays(60)
        );
        InstagramToken savedToken = instagramTokenRepository.save(token);
        
        assertNotNull(savedToken.getId());
        assertEquals("access_token_123", savedToken.getAccessToken());
        assertEquals(testUser, savedToken.getUser());
    }

    @Test
    void testFindById() {
        InstagramToken token = new InstagramToken(
            "access_token_123",
            "ig_user_456",
            "testuser",
            testUser,
            LocalDateTime.now().plusDays(60)
        );
        InstagramToken savedToken = instagramTokenRepository.save(token);

        Optional<InstagramToken> found = instagramTokenRepository.findById(savedToken.getId());
        
        assertTrue(found.isPresent());
        assertEquals("access_token_123", found.get().getAccessToken());
    }

    @Test
    void testFindByUser() {
        InstagramToken token = new InstagramToken(
            "access_token_123",
            "ig_user_456",
            "testuser",
            testUser,
            LocalDateTime.now().plusDays(60)
        );
        instagramTokenRepository.save(token);

        Optional<InstagramToken> found = instagramTokenRepository.findByUser(testUser);
        
        assertTrue(found.isPresent());
        assertEquals("testuser", found.get().getInstagramUsername());
    }

    @Test
    void testFindByUserNotFound() {
        User otherUser = new User("Other User", "other@example.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Other Company");
        userRepository.save(otherUser);

        Optional<InstagramToken> found = instagramTokenRepository.findByUser(otherUser);
        
        assertFalse(found.isPresent());
    }

    @Test
    void testFindByUserId() {
        InstagramToken token = new InstagramToken(
            "access_token_123",
            "ig_user_456",
            "testuser",
            testUser,
            LocalDateTime.now().plusDays(60)
        );
        instagramTokenRepository.save(token);

        Optional<InstagramToken> found = instagramTokenRepository.findByUserId(testUser.getId());
        
        assertTrue(found.isPresent());
        assertEquals("access_token_123", found.get().getAccessToken());
    }

    @Test
    void testFindByUserIdNotFound() {
        Optional<InstagramToken> found = instagramTokenRepository.findByUserId(999L);
        
        assertFalse(found.isPresent());
    }

    @Test
    void testDeleteByUser() {
        InstagramToken token = new InstagramToken(
            "access_token_123",
            "ig_user_456",
            "testuser",
            testUser,
            LocalDateTime.now().plusDays(60)
        );
        instagramTokenRepository.save(token);

        assertTrue(instagramTokenRepository.findByUser(testUser).isPresent());

        instagramTokenRepository.deleteByUser(testUser);

        assertFalse(instagramTokenRepository.findByUser(testUser).isPresent());
    }

    @Test
    void testUpdateToken() {
        InstagramToken token = new InstagramToken(
            "old_access_token",
            "ig_user_456",
            "testuser",
            testUser,
            LocalDateTime.now().plusDays(60)
        );
        InstagramToken savedToken = instagramTokenRepository.save(token);

        savedToken.setAccessToken("new_access_token");
        savedToken.setExpiresAt(LocalDateTime.now().plusDays(90));
        InstagramToken updatedToken = instagramTokenRepository.save(savedToken);

        assertEquals("new_access_token", updatedToken.getAccessToken());
        assertEquals(savedToken.getId(), updatedToken.getId());
    }

    @Test
    void testDeleteToken() {
        InstagramToken token = new InstagramToken(
            "access_token_123",
            "ig_user_456",
            "testuser",
            testUser,
            LocalDateTime.now().plusDays(60)
        );
        InstagramToken savedToken = instagramTokenRepository.save(token);
        Long tokenId = savedToken.getId();

        instagramTokenRepository.deleteById(tokenId);

        assertFalse(instagramTokenRepository.findById(tokenId).isPresent());
    }

    @Test
    void testTokenWithAllFields() {
        InstagramToken token = new InstagramToken();
        token.setAccessToken("full_access_token");
        token.setInstagramUserId("ig_full_user_123");
        token.setInstagramUsername("fulluser");
        token.setUser(testUser);
        token.setExpiresAt(LocalDateTime.of(2024, 12, 31, 23, 59, 59));

        InstagramToken savedToken = instagramTokenRepository.save(token);

        assertNotNull(savedToken.getId());
        assertEquals("full_access_token", savedToken.getAccessToken());
        assertEquals("ig_full_user_123", savedToken.getInstagramUserId());
        assertEquals("fulluser", savedToken.getInstagramUsername());
        assertEquals(testUser, savedToken.getUser());
        assertEquals(LocalDateTime.of(2024, 12, 31, 23, 59, 59), savedToken.getExpiresAt());
        assertNotNull(savedToken.getCreatedAt());
    }

    @Test
    void testMultipleUsersWithTokens() {
        User user1 = testUser;
        User user2 = new User("User 2", "user2@example.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Company 2");
        userRepository.save(user2);

        InstagramToken token1 = new InstagramToken("token1", "ig_user1", "user1", user1, LocalDateTime.now().plusDays(60));
        instagramTokenRepository.save(token1);

        InstagramToken token2 = new InstagramToken("token2", "ig_user2", "user2", user2, LocalDateTime.now().plusDays(60));
        instagramTokenRepository.save(token2);

        Optional<InstagramToken> foundToken1 = instagramTokenRepository.findByUser(user1);
        Optional<InstagramToken> foundToken2 = instagramTokenRepository.findByUser(user2);

        assertTrue(foundToken1.isPresent());
        assertEquals("token1", foundToken1.get().getAccessToken());
        assertTrue(foundToken2.isPresent());
        assertEquals("token2", foundToken2.get().getAccessToken());
    }
}
