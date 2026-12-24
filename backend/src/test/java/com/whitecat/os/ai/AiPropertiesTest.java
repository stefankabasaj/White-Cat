package com.whitecat.os.ai;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class AiPropertiesTest {

    @Test
    void requiresBothKeyAndModel() {
        assertThat(properties("", "model-id").configured()).isFalse();
        assertThat(properties("test-key", "").configured()).isFalse();
        assertThat(properties("test-key", " ").configured()).isFalse();
        assertThat(properties("test-key", "model-id").configured()).isTrue();
    }

    private AiProperties properties(String key, String model) {
        return new AiProperties(key, model, "https://example.invalid", 1024, 200, Duration.ofSeconds(45));
    }
}
