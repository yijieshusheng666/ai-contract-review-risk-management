package com.aiclm.security;

import org.junit.jupiter.api.Test;

import java.security.SecureRandom;
import java.util.Base64;

import static org.assertj.core.api.Assertions.*;

class StorageCipherTest {
    @Test
    void readsHistoricalPlaintextAndProtectsNewValues() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        var cipher = new StorageCipher(Base64.getEncoder().encodeToString(key));
        String text = "测试合同正文";
        String stored = cipher.encode(text);
        assertThat(stored).doesNotContain(text).isNotEqualTo(cipher.encode(text));
        assertThat(cipher.decode(stored)).isEqualTo(text);
        assertThat(cipher.decode(text)).isEqualTo(text);
        assertThatIllegalStateException().isThrownBy(() -> new StorageCipher(null).decode(stored));
    }

    @Test
    void attachmentCanOnlyBeOpenedInOriginalContext() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        var cipher = new StorageCipher(Base64.getEncoder().encodeToString(key));
        var stored = cipher.encrypt(new byte[]{1, 2, 3}, "contract_1");
        assertThat(cipher.decrypt(stored, "contract_1")).containsExactly(1, 2, 3);
        assertThatIllegalStateException().isThrownBy(() -> cipher.decrypt(stored, "contract_2"));
    }
}
