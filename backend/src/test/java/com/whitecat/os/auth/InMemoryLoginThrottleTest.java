package com.whitecat.os.auth;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.whitecat.os.common.ApiException;
import com.whitecat.os.config.AppProperties;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class InMemoryLoginThrottleTest {

    private static InMemoryLoginThrottle throttle(int max) {
        return new InMemoryLoginThrottle(new AppProperties(
                new AppProperties.Jwt("x".repeat(40), Duration.ofMinutes(15), Duration.ofDays(30),
                        "white-cat-os", Duration.ofSeconds(10)),
                new AppProperties.Cookies(false),
                new AppProperties.Cors(List.of()),
                "http://localhost:3000",
                new AppProperties.Throttle("memory", max, Duration.ofMinutes(15), 10)));
    }

    @Test
    void locksOutAfterMaxFailures() {
        InMemoryLoginThrottle throttle = throttle(3);
        for (int i = 0; i < 3; i++) {
            throttle.check("k");
            throttle.recordFailure("k");
        }

        assertThatThrownBy(() -> throttle.check("k")).isInstanceOf(ApiException.class);
    }

    @Test
    void keysAreIndependentAndResetClears() {
        InMemoryLoginThrottle throttle = throttle(2);
        throttle.recordFailure("a");
        throttle.recordFailure("a");

        assertThatThrownBy(() -> throttle.check("a")).isInstanceOf(ApiException.class);
        assertThatCode(() -> throttle.check("b")).doesNotThrowAnyException();

        throttle.reset("a");
        assertThatCode(() -> throttle.check("a")).doesNotThrowAnyException();
    }

    @Test
    void perCallLimitOverridesDefaultSoAccountKeysCanBeLooser() {
        InMemoryLoginThrottle throttle = throttle(2);
        for (int i = 0; i < 3; i++) {
            throttle.recordFailure("account");
        }

        assertThatThrownBy(() -> throttle.check("account")).isInstanceOf(ApiException.class);
        assertThatCode(() -> throttle.check("account", 10)).doesNotThrowAnyException();
        assertThatThrownBy(() -> throttle.check("account", 3)).isInstanceOf(ApiException.class);
    }
}
