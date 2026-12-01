package com.mopo.service;

import com.mopo.entity.EmailVerificationToken;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.EmailVerificationTokenRepository;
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
class EmailVerificationServiceTest {

    @Autowired
    private EmailVerificationService emailVerificationService;

    @Autowired
    private EmailVerificationTokenRepository tokenRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User testUser;

    @BeforeEach
    void setUp() {
        tokenRepository.deleteAll();
        userRepository.deleteAll();
        testUser = new User("Verify Me", "verify@example.com",
                passwordEncoder.encode("Str0ng!Passw0rd"), UserRole.B2C_USER);
        userRepository.save(testUser);
    }

    @Test
    void createAndVerifyMarksUserVerified() {
        assertFalse(testUser.isEmailVerified());
        String rawToken = emailVerificationService.createTokenAndSend(testUser);

        assertNotNull(rawToken);
        assertFalse(rawToken.isBlank());

        Optional<User> verified = emailVerificationService.verifyToken(rawToken);
        assertTrue(verified.isPresent());
        assertTrue(verified.get().isEmailVerified());
        assertTrue(userRepository.findById(testUser.getId()).orElseThrow().isEmailVerified());
    }

    @Test
    void onlyTheHashIsStoredNeverTheRawToken() {
        String rawToken = emailVerificationService.createTokenAndSend(testUser);
        EmailVerificationToken stored = tokenRepository.findAll().get(0);
        assertNotEquals(rawToken, stored.getTokenHash());
        assertEquals(EmailVerificationService.sha256Hex(rawToken), stored.getTokenHash());
    }

    @Test
    void unknownTokenDoesNotVerify() {
        assertTrue(emailVerificationService.verifyToken("no-such-token").isEmpty());
        assertFalse(userRepository.findById(testUser.getId()).orElseThrow().isEmailVerified());
    }

    @Test
    void tokenIsSingleUse() {
        String rawToken = emailVerificationService.createTokenAndSend(testUser);
        assertTrue(emailVerificationService.verifyToken(rawToken).isPresent());
        // Second use of the same token must fail.
        assertTrue(emailVerificationService.verifyToken(rawToken).isEmpty());
    }

    @Test
    void expiredTokenDoesNotVerify() {
        String rawToken = emailVerificationService.createTokenAndSend(testUser);
        EmailVerificationToken stored = tokenRepository.findAll().get(0);
        stored.setExpiresAt(LocalDateTime.now().minusHours(1));
        tokenRepository.save(stored);

        assertTrue(emailVerificationService.verifyToken(rawToken).isEmpty());
        assertFalse(userRepository.findById(testUser.getId()).orElseThrow().isEmailVerified());
    }

    @Test
    void newTokenInvalidatesPreviousToken() {
        String first = emailVerificationService.createTokenAndSend(testUser);
        emailVerificationService.createTokenAndSend(testUser);
        // The first token was deleted when the second was issued.
        assertTrue(emailVerificationService.verifyToken(first).isEmpty());
        assertEquals(1, tokenRepository.count());
    }
}
