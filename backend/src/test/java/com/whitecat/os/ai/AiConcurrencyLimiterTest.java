package com.whitecat.os.ai;

import com.whitecat.os.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiConcurrencyLimiterTest {

    @Test
    void rejectsWorkWhenSaturatedWithoutExecutingIt() {
        var limiter = new AiConcurrencyLimiter(1);
        String result = limiter.execute(() -> {
            assertThatThrownBy(() -> limiter.execute(() -> {
                throw new AssertionError("Rejected work must not run");
            })).isInstanceOfSatisfying(ApiException.class, ex -> {
                assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                assertThat(ex.getCode()).isEqualTo("AI_BUSY");
            });
            return "admitted";
        });
        assertThat(result).isEqualTo("admitted");
        assertThat(limiter.execute(() -> "recovered")).isEqualTo("recovered");
    }

    @Test
    void releasesPermitAfterFailure() {
        var limiter = new AiConcurrencyLimiter(1);
        assertThatThrownBy(() -> limiter.execute(() -> {
            throw new IllegalStateException("provider failed");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(limiter.execute(() -> "recovered")).isEqualTo("recovered");
    }

    @Test
    void rejectsInvalidConfiguration() {
        assertThatThrownBy(() -> new AiConcurrencyLimiter(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
