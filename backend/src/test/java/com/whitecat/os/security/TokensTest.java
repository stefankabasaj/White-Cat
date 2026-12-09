package com.whitecat.os.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TokensTest {

    @Test
    void opaqueTokensAreUniqueAndUrlSafe() {
        String a = Tokens.newOpaqueToken();
        String b = Tokens.newOpaqueToken();

        assertThat(a).isNotEqualTo(b).matches("[A-Za-z0-9_-]{43}");
    }

    @Test
    void sha256MatchesKnownVector() {
        assertThat(Tokens.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }
}
