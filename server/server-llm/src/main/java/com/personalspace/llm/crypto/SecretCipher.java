package com.personalspace.llm.crypto;

import com.personalspace.llm.config.LlmProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 渠道 API Key 的加密与脱敏工具。
 *
 * <p>算法：AES-256-GCM；每条记录随机 12 字节 IV；AAD 使用不可变的 {@code channel_uid}，
 * 防止密文被跨渠道搬运。存储格式为 {@code <keyId>:base64(iv || ciphertext || tag)}。</p>
 */
@Component
public class SecretCipher {

    private static final Logger log = LoggerFactory.getLogger(SecretCipher.class);
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final int KEY_LENGTH = 32;

    private final SecretKeySpec key;
    private final String keyId;
    private final SecureRandom random = new SecureRandom();

    public SecretCipher(LlmProperties properties) {
        this.keyId = properties.getCrypto().getKeyId() == null || properties.getCrypto().getKeyId().isBlank()
                ? "v1" : properties.getCrypto().getKeyId().trim();
        String encoded = properties.getCrypto().getKey();
        byte[] raw;
        if (encoded == null || encoded.isBlank()) {
            raw = new byte[KEY_LENGTH];
            random.nextBytes(raw);
            log.warn("未配置 llm.crypto.key（LLM_SECRET_KEY_B64），已生成临时密钥；"
                    + "服务重启后已保存的 API Key 将无法解密，请尽快配置固定密钥");
        } else {
            try {
                raw = Base64.getDecoder().decode(encoded.trim());
            } catch (IllegalArgumentException ex) {
                throw new IllegalStateException("LLM_SECRET_KEY_B64 不是合法的 Base64", ex);
            }
            if (raw.length != KEY_LENGTH) {
                throw new IllegalStateException("LLM_SECRET_KEY_B64 必须是 32 字节密钥的 Base64");
            }
        }
        this.key = new SecretKeySpec(raw, "AES");
    }

    /**
     * 加密明文，返回带版本前缀的密文。
     *
     * @param plaintext API Key 明文
     * @param aad       附加认证数据（渠道 channel_uid）
     */
    public String encrypt(String plaintext, String aad) {
        if (plaintext == null || plaintext.isEmpty()) {
            throw new IllegalArgumentException("待加密内容不能为空");
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] cipherText = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + cipherText.length);
            buffer.put(iv);
            buffer.put(cipherText);
            return keyId + ":" + Base64.getEncoder().encodeToString(buffer.array());
        } catch (Exception ex) {
            throw new IllegalStateException("API Key 加密失败", ex);
        }
    }

    /**
     * 解密数据库中保存的密文。
     */
    public String decrypt(String stored, String aad) {
        if (stored == null || stored.isBlank()) {
            throw new IllegalStateException("密钥密文为空");
        }
        int split = stored.indexOf(':');
        if (split <= 0) {
            throw new IllegalStateException("密钥密文格式不正确");
        }
        String version = stored.substring(0, split);
        if (!keyId.equals(version)) {
            throw new IllegalStateException("密钥版本不匹配，当前版本 " + keyId + "，密文版本 " + version);
        }
        try {
            byte[] payload = Base64.getDecoder().decode(stored.substring(split + 1));
            if (payload.length <= IV_LENGTH + TAG_BITS / 8) {
                throw new IllegalStateException("密钥密文长度不正确");
            }
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(payload, 0, iv, 0, IV_LENGTH);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(payload, IV_LENGTH, payload.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IllegalStateException("密钥解密失败，请检查主密钥版本", ex);
        }
    }

    /**
     * 展示用掩码：前 3 位 + **** + 后 4 位（短 Key 做降级处理）。
     */
    public static String mask(String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            return "";
        }
        if (plaintext.length() <= 7) {
            return plaintext.substring(0, Math.min(2, plaintext.length())) + "****";
        }
        return plaintext.substring(0, 3) + "****" + plaintext.substring(plaintext.length() - 4);
    }

    /**
     * SHA-256 指纹前 16 位，用于重复检测与审计比对，不可逆推。
     */
    public static String fingerprint(String plaintext) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(plaintext.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.substring(0, 16);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }
}
