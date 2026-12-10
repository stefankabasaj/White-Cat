package com.whitecat.os.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProductionConfigurationTest {

    private AppProperties properties(boolean secure, String url, List<String> origins, String mode, String secret) {
        return new AppProperties(
                new AppProperties.Jwt(secret, Duration.ofMinutes(15), Duration.ofDays(30), "white-cat-os", Duration.ZERO),
                new AppProperties.Cookies(secure), new AppProperties.Cors(origins), url,
                new AppProperties.Throttle(mode, 5, Duration.ofMinutes(15), 10));
    }

    @Test
    void rejectsUnsafeProductionSettings() {
        String url = "https://workspace.example.test";
        String secret = "test-secret-for-validation-only-".repeat(2);
        assertThrows(IllegalStateException.class, () -> ProductionConfiguration.validate(
                properties(false, url, List.of(url), "redis", secret), false, false));
        assertThrows(IllegalStateException.class, () -> ProductionConfiguration.validate(
                properties(true, "http://localhost:3000", List.of(url), "redis", secret), false, false));
        assertThrows(IllegalStateException.class, () -> ProductionConfiguration.validate(
                properties(true, url, List.of("*"), "redis", secret), false, false));
        assertThrows(IllegalStateException.class, () -> ProductionConfiguration.validate(
                properties(true, url, List.of(url), "memory", secret), false, false));
        assertThrows(IllegalStateException.class, () -> ProductionConfiguration.validate(
                properties(true, url, List.of(url), "redis", secret), true, false));
        assertThrows(IllegalStateException.class, () -> ProductionConfiguration.validate(
                properties(true, url, List.of(url), "redis", "short"), false, false));
        assertDoesNotThrow(() -> ProductionConfiguration.validate(
                properties(true, url, List.of(url), "redis", secret), false, false));
    }
}
