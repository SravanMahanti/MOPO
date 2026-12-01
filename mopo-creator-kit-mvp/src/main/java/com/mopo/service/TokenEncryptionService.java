package com.mopo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM encryption for secrets stored at rest (Phase 1: Instagram
 * access tokens). Key comes from the {@code MOPO_ENCRYPTION_KEY} environment
 * variable (via {@code mopo.encryption.key}): a Base64-encoded 32-byte key,
 * generated with {@code openssl rand -base64 32}.
 *
 * <p>Fail-fast behaviour mirrors {@code JwtTokenProvider}: in the
 * {@code prod} profile the app refuses to start without a valid key; in
 * dev/test an ephemeral random key is generated (with a loud warning) so
 * local work and tests can run — tokens encrypted with it do not survive
 * restarts. A key that is explicitly set but undecodable or the wrong length
 * is a configuration error and fails startup in every profile.</p>
 *
 * <p>Stored values carry the prefix {@code enc:v1:} followed by
 * Base64(IV || ciphertext || GCM tag). Values without the prefix are treated
 * as legacy plaintext and returned unchanged, so tokens stored before this
 * change keep working and are re-encrypted on their next refresh or
 * re-connect. No secrets store (Vault / AWS / GCP) is used: that needs a
 * provider decision from Sravan, and an env-var key is the correct
 * free-tier step for a single-instance Render deploy.</p>
 */
@Service
public class TokenEncryptionService {

    public static final String PREFIX = "enc:v1:";

    private static final Logger log = LoggerFactory.getLogger(TokenEncryptionService.class);
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_TAG_BITS = 128;
    private static final int IV_BYTES = 12;
    private static final int KEY_BYTES = 32;

    private final SecretKey key;

    @Autowired
    public TokenEncryptionService(@Value("${mopo.encryption.key:}") String base64Key,
                                  Environment environment) {
        this.key = resolveKey(base64Key, environment.acceptsProfiles(Profiles.of("prod")));
    }

    /** Test / programmatic construction with an explicit key. */
    public TokenEncryptionService(SecretKey key) {
        if (key == null || !"AES".equals(key.getAlgorithm()) || key.getEncoded().length != KEY_BYTES) {
            throw new IllegalArgumentException("TokenEncryptionService requires a 256-bit AES key");
        }
        this.key = key;
    }

    private static SecretKey resolveKey(String base64Key, boolean prod) {
        if (base64Key == null || base64Key.isBlank()) {
            if (prod) {
                throw new IllegalStateException(
                        "MOPO_ENCRYPTION_KEY must be set in production (Base64-encoded 256-bit key). "
                        + "Generate one with: openssl rand -base64 32");
            }
            log.warn("MOPO_ENCRYPTION_KEY is not set — using an ephemeral dev-only key. "
                    + "Encrypted tokens will not survive restarts and this must never be used in production.");
            try {
                KeyGenerator generator = KeyGenerator.getInstance("AES");
                generator.init(256, new SecureRandom());
                return generator.generateKey();
            } catch (Exception e) {
                throw new IllegalStateException("Failed to generate an ephemeral encryption key", e);
            }
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64Key.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("MOPO_ENCRYPTION_KEY is not valid Base64", e);
        }
        if (decoded.length != KEY_BYTES) {
            throw new IllegalStateException(
                    "MOPO_ENCRYPTION_KEY must decode to 32 bytes (256-bit key); got " + decoded.length + " bytes. "
                    + "Generate one with: openssl rand -base64 32");
        }
        return new SecretKeySpec(decoded, "AES");
    }

    public boolean isEncrypted(String value) {
        return value != null && value.startsWith(PREFIX);
    }

    /** Encrypts {@code plaintext}; returns the {@code enc:v1:}-prefixed stored form. */
    public String encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            new SecureRandom().nextBytes(iv);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] combined = new byte[IV_BYTES + ciphertext.length];
            System.arraycopy(iv, 0, combined, 0, IV_BYTES);
            System.arraycopy(ciphertext, 0, combined, IV_BYTES, ciphertext.length);
            return PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to encrypt value", e);
        }
    }

    /**
     * Decrypts a stored value. Values without the {@code enc:v1:} prefix are
     * legacy plaintext and are returned unchanged.
     */
    public String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        if (!isEncrypted(stored)) {
            return stored;
        }
        try {
            byte[] combined = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            if (combined.length <= IV_BYTES) {
                throw new IllegalStateException("Encrypted value is too short to contain an IV");
            }
            byte[] iv = new byte[IV_BYTES];
            System.arraycopy(combined, 0, iv, 0, IV_BYTES);
            byte[] ciphertext = new byte[combined.length - IV_BYTES];
            System.arraycopy(combined, IV_BYTES, ciphertext, 0, ciphertext.length);
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to decrypt value — wrong key or tampered data", e);
        }
    }
}
