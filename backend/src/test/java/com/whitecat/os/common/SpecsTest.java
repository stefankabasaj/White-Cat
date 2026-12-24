package com.whitecat.os.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SpecsTest {

    @Test
    void treatsSqlLikeWildcardsAsLiteralCharacters() {
        assertThat(Specs.escapeLike("100%_off\\sale")).isEqualTo("100\\%\\_off\\\\sale");
        assertThat(Specs.escapeLike("ordinary text")).isEqualTo("ordinary text");
    }
}
