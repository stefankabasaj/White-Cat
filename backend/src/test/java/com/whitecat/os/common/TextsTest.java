package com.whitecat.os.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextsTest {

    @Test
    void normalizesEmails() {
        assertThat(Texts.normalizeEmail("  Jane.Doe@Example.COM ")).isEqualTo("jane.doe@example.com");
        assertThat(Texts.normalizeEmail(null)).isNull();
    }

    @Test
    void trimToNullTurnsBlankIntoNull() {
        assertThat(Texts.trimToNull("   ")).isNull();
        assertThat(Texts.trimToNull(null)).isNull();
        assertThat(Texts.trimToNull("  hi ")).isEqualTo("hi");
    }

    @Test
    void slugIsUrlSafeAndUnique() {
        String a = Texts.slugWithSuffix("Zażółć Gęślą & Co.");
        String b = Texts.slugWithSuffix("Zażółć Gęślą & Co.");

        assertThat(a).matches("[a-z0-9]+(-[a-z0-9]+)*");
        assertThat(a).startsWith("zazolc-gesla-co-");
        assertThat(a).isNotEqualTo(b);
        assertThat(Texts.slugWithSuffix("!!!")).startsWith("org-");
    }
}
