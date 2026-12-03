package com.mopo.service;

import com.mopo.entity.EmailVerificationToken;
import com.mopo.entity.User;
import com.mopo.repository.EmailVerificationTokenRepository;
import com.mopo.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Email verification (Phase 1): issues single-use tokens and marks users
 * verified. The raw token is returned once to the caller (so it can be
 * emailed) and only its SHA-256 hash is persisted.
 *
 * <p>Verification is recorded on the user ({@code User.emailVerified}) but
 * is NOT yet enforced as a login gate: newly registered users still receive
 * JWTs immediately, with {@code emailVerified=false} visible in the
 * response. Blocking login (or sensitive actions) until verification is a
 * product decision for Sravan — it changes the signup UX, so it is
 * deliberately left open rather than silently imposed here.</p>
 */
@Service
public class EmailVerificationService {

    /** Tokens are valid for 24 hours. */
    public static final long TOKEN_VALIDITY_HOURS = 24;

    private final EmailVerificationTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final VerificationEmailSender emailSender;

    public EmailVerificationService(EmailVerificationTokenRepository tokenRepository,
                                    UserRepository userRepository,
                                    VerificationEmailSender emailSender) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.emailSender = emailSender;
    }

    /**
     * Creates a fresh verification token for {@code user}, invalidating any
     * previous ones, and asks the configured sender to deliver it. Returns
     * the raw token (needed by tests and by the sender; never persisted).
     */
    @Transactional
    public String createTokenAndSend(User user) {
        tokenRepository.deleteByUser(user);
        String rawToken = UUID.randomUUID().toString() + "-" + UUID.randomUUID().toString();
        EmailVerificationToken token = new EmailVerificationToken(
                user, sha256Hex(rawToken), LocalDateTime.now().plusHours(TOKEN_VALIDITY_HOURS));
        tokenRepository.save(token);
        emailSender.sendVerificationEmail(user, rawToken);
        return rawToken;
    }

    /**
     * Verifies {@code rawToken}: marks the token used and the user verified.
     * Returns the verified user, or empty when the token is unknown, expired,
     * or already used.
     */
    @Transactional
    public Optional<User> verifyToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        Optional<EmailVerificationToken> found = tokenRepository.findByTokenHash(sha256Hex(rawToken.trim()));
        if (found.isEmpty()) {
            return Optional.empty();
        }
        EmailVerificationToken token = found.get();
        if (token.isUsed() || token.isExpired()) {
            return Optional.empty();
        }
        token.setUsedAt(LocalDateTime.now());
        tokenRepository.save(token);
        User user = token.getUser();
        user.setEmailVerified(true);
        userRepository.save(user);
        return Optional.of(user);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
