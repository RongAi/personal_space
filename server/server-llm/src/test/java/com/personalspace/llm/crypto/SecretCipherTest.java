package com.personalspace.llm.crypto;

import com.personalspace.llm.config.LlmProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecretCipherTest {

    private SecretCipher cipher;

    @BeforeEach
    void setUp() {
        LlmProperties properties = new LlmProperties();
        byte[] key = new byte[32];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) (i + 1);
        }
        properties.getCrypto().setKey(Base64.getEncoder().encodeToString(key));
        properties.getCrypto().setKeyId("v1");
        cipher = new SecretCipher(properties);
    }

    @Test
    void encryptDecryptRoundTrip() {
        String plain = "sk-1234567890abcdef";
        String aad = "0f3f5a9e-1d2c-4b6a-9f00-112233445566";

        String encrypted = cipher.encrypt(plain, aad);

        assertTrue(encrypted.startsWith("v1:"));
        assertNotEquals(plain, encrypted);
        assertEquals(plain, cipher.decrypt(encrypted, aad));
    }

    @Test
    void decryptWithDifferentAadFails() {
        String encrypted = cipher.encrypt("sk-secret-key", "channel-a");

        assertThrows(IllegalStateException.class, () -> cipher.decrypt(encrypted, "channel-b"));
    }

    @Test
    void maskKeepsHeadAndTail() {
        assertEquals("sk-****a1b2", SecretCipher.mask("sk-1234567890a1b2"));
        assertEquals("ab****", SecretCipher.mask("abc"));
        assertEquals("", SecretCipher.mask(null));
    }

    @Test
    void fingerprintIsStableAndShort() {
        String fingerprint = SecretCipher.fingerprint("sk-1234567890");

        assertEquals(16, fingerprint.length());
        assertEquals(fingerprint, SecretCipher.fingerprint("sk-1234567890"));
        assertNotEquals(fingerprint, SecretCipher.fingerprint("sk-1234567891"));
    }
}
