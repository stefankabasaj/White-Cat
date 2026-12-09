package com.whitecat.os.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.whitecat.os.common.ApiException;
import org.junit.jupiter.api.Test;

class PasswordPolicyTest {

    @Test
    void acceptsTenToSeventyTwoBytes() {
        assertThatCode(() -> PasswordPolicy.requireAcceptable("a".repeat(10))).doesNotThrowAnyException();
        assertThatCode(() -> PasswordPolicy.requireAcceptable("a".repeat(72))).doesNotThrowAnyException();
    }

    @Test
    void rejectsShortPasswords() {
        assertThatThrownBy(() -> PasswordPolicy.requireAcceptable("a".repeat(9))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> PasswordPolicy.requireAcceptable(null)).isInstanceOf(ApiException.class);
    }

    @Test
    void countsBytesNotCharacters() {
        // 40 Cyrillic letters are 40 characters but 80 bytes in UTF-8: too long for BCrypt
        String cyrillic = "ж".repeat(40);
        assertThat(PasswordPolicy.fitsBcrypt(cyrillic)).isFalse();
        assertThatThrownBy(() -> PasswordPolicy.requireAcceptable(cyrillic)).isInstanceOf(ApiException.class);
        // 36 Cyrillic letters = 72 bytes: still fine
        assertThat(PasswordPolicy.fitsBcrypt("ж".repeat(36))).isTrue();
    }
}
