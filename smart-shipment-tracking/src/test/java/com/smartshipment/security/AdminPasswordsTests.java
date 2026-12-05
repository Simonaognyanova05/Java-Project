package com.smartshipment.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AdminPasswordsTests {
    @Test
    void generatedHashesUseDifferentSaltsAndVerifyOnlyTheOriginalPassword() {
        var encoder = AdminPasswords.encoder();
        String password = "Тестова парола за админ";
        String hash = encoder.encode(password);
        assertThat(encoder.encode(password)).isNotEqualTo(hash);

        assertThat(AdminPasswords.isValidHash(hash)).isTrue();
        assertThat(encoder.matches(password, hash)).isTrue();
        assertThat(encoder.matches("wrong password", hash)).isFalse();
    }

    @Test
    void rejectsMissingPlaintextOrMalformedHashes() {
        for (String invalid : new String[] {null, "", "plaintext-password", "$argon2id$v=19$m=19456,t=2,p=1$broken"}) {
            assertThat(AdminPasswords.isValidHash(invalid)).isFalse();
        }
    }
}
