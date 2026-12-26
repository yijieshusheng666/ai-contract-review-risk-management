package com.aiclm.security;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/** 新写入的数据使用独立的环境密钥。历史明文记录仍可读取。 */
public final class StorageCipher {
    private static final String PREFIX = "aiclm:gcm:v1:";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int NONCE_LENGTH = 12;
    private final SecretKeySpec key;

    public StorageCipher(String encodedKey) {
        if (encodedKey == null || encodedKey.isBlank()) {
            key = null;
        } else {
            byte[] raw = Base64.getDecoder().decode(encodedKey);
            if (raw.length != 32) throw new IllegalArgumentException("DATA_KEY 必须是 32 字节密钥的 Base64 编码");
            key = new SecretKeySpec(raw, "AES");
        }
    }

    public boolean enabled() {
        return key != null;
    }

    public String encode(String plain) {
        if (plain == null || !enabled()) return plain;
        return PREFIX + Base64.getEncoder().encodeToString(encrypt(plain.getBytes(StandardCharsets.UTF_8), "text"));
    }

    public String decode(String stored) {
        if (stored == null || !stored.startsWith(PREFIX)) return stored;
        return new String(decrypt(Base64.getDecoder().decode(stored.substring(PREFIX.length())), "text"),
                StandardCharsets.UTF_8);
    }

    public byte[] encrypt(byte[] plain, String context) {
        byte[] nonce = new byte[NONCE_LENGTH];
        RANDOM.nextBytes(nonce);
        byte[] data = transform(Cipher.ENCRYPT_MODE, nonce, plain, context);
        return ByteBuffer.allocate(nonce.length + data.length).put(nonce).put(data).array();
    }

    public byte[] decrypt(byte[] stored, String context) {
        if (stored.length < NONCE_LENGTH + 16) throw new IllegalStateException("文件不完整");
        ByteBuffer input = ByteBuffer.wrap(stored);
        byte[] nonce = new byte[NONCE_LENGTH];
        input.get(nonce);
        byte[] data = new byte[input.remaining()];
        input.get(data);
        return transform(Cipher.DECRYPT_MODE, nonce, data, context);
    }

    private byte[] transform(int mode, byte[] nonce, byte[] data, String context) {
        if (!enabled()) throw new IllegalStateException("读取加密数据需要原 DATA_KEY");
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("数据保护操作失败，请检查存储密钥和文件完整性", e);
        }
    }
}
