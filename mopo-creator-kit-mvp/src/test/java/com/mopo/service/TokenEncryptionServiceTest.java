package com.mopo.service;

import org.junit.jupiter.api.Test;

import javax.crypto.KeyGenerator;
import java.security.SecureRandom;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class TokenEncryptionServiceTest {

    private static TokenEncryptionService serviceWithRandomKey() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256, new SecureRandom());
        return new TokenEncryptionService(generator.generateKey());
    }

    @Test
    void roundTripPreservesPlaintext() throws Exception {
        TokenEncryptionService service = serviceWithRandomKey();
        String token = "IGQVJXR2x5b2ZABCD1234efgh";
        String encrypted = service.encrypt(token);
        assertNotEquals(token, encrypted);
        assertTrue(service.isEncrypted(encrypted));
        assertEquals(token, service.decrypt(encrypted));
    }

    @Test
    void samePlaintextEncryptsDifferentlyEachTime() throws Exception {
        TokenEncryptionService service = serviceWithRandomKey();
        assertNotEquals(service.encrypt("same-token"), service.encrypt("same-token"));
    }

    @Test
    void legacyPlaintextPassesThroughUnchanged() throws Exception {
        TokenEncryptionService service = serviceWithRandomKey();
        assertEquals("old-plaintext-token", service.decrypt("old-plaintext-token"));
        assertFalse(service.isEncrypted("old-plaintext-token"));
        assertNull(service.decrypt(null));
        assertNull(service.encrypt(null));
    }

    @Test
    void wrongKeyCannotDecrypt() throws Exception {
        TokenEncryptionService serviceA = serviceWithRandomKey();
        TokenEncryptionService serviceB = serviceWithRandomKey();
        String encrypted = serviceA.encrypt("secret-token");
        assertThrows(IllegalStateException.class, () -> serviceB.decrypt(encrypted));
    }

    @Test
    void tamperedCiphertextFails() throws Exception {
        TokenEncryptionService service = serviceWithRandomKey();
        String encrypted = service.encrypt("secret-token");
        // Flip a character inside the Base64 payload (after the prefix).
        String tampered = encrypted.substring(0, 10)
                + (encrypted.charAt(10) == 'A' ? 'B' : 'A')
                + encrypted.substring(11);
        assertThrows(IllegalStateException.class, () -> service.decrypt(tampered));
    }

    @Test
    void base64KeyConstructorRoundTrip() throws Exception {
        KeyGenerator generator = KeyGenerator.getInstance("AES");
        generator.init(256, new SecureRandom());
        String base64 = Base64.getEncoder().encodeToString(generator.generateKey().getEncoded());
        // Simulate the Spring constructor path via the key bytes.
        javax.crypto.SecretKey key = new javax.crypto.spec.SecretKeySpec(
                Base64.getDecoder().decode(base64), "AES");
        TokenEncryptionService service = new TokenEncryptionService(key);
        assertEquals("abc", service.decrypt(service.encrypt("abc")));
    }

    @Test
    void rejectsNon256BitKey() throws Exception {
        javax.crypto.SecretKey shortKey = new javax.crypto.spec.SecretKeySpec(
                new byte[16], "AES");
        assertThrows(IllegalArgumentException.class, () -> new TokenEncryptionService(shortKey));
        assertThrows(IllegalArgumentException.class, () -> new TokenEncryptionService(null));
    }
}
