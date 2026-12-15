package com.gymguide.crypto;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FieldCryptoTest {

    private final FieldCrypto crypto = new FieldCrypto(new byte[32]);

    @Test
    void roundTrips() {
        String c = crypto.encrypt("Sam Smith · 82.5 kg");
        assertThat(c).startsWith("v1:").doesNotContain("Sam");
        assertThat(crypto.decrypt(c)).isEqualTo("Sam Smith · 82.5 kg");
        assertThat(crypto.encrypt(null)).isNull();
        assertThat(crypto.decrypt(null)).isNull();
    }

    @Test
    void usesAFreshIvEachTime() {
        assertThat(crypto.encrypt("same")).isNotEqualTo(crypto.encrypt("same"));
    }

    @Test
    void detectsTampering() {
        byte[] raw = Base64.getDecoder().decode(crypto.encrypt("80").substring(3));
        raw[raw.length - 1] ^= 1;
        String tampered = "v1:" + Base64.getEncoder().encodeToString(raw);
        assertThatThrownBy(() -> crypto.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void wrongKeyCannotDecrypt() {
        byte[] other = new byte[32];
        other[0] = 1;
        String c = crypto.encrypt("secret");
        assertThatThrownBy(() -> new FieldCrypto(other).decrypt(c)).isInstanceOf(IllegalStateException.class);
    }
}
