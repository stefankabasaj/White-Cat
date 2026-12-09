package com.whitecat.os.config;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue Jwt jwt,
        @DefaultValue Cookies cookies,
        @DefaultValue Cors cors,
        @DefaultValue("http://localhost:3000") String frontendBaseUrl,
        @DefaultValue Throttle throttle) {

    public record Jwt(
            String secret,
            @DefaultValue("PT15M") Duration accessTtl,
            @DefaultValue("P30D") Duration refreshTtl,
            @DefaultValue("white-cat-os") String issuer,
            /** Window in which a just-rotated refresh token may be replayed (two tabs racing) without alarm. */
            @DefaultValue("PT10S") Duration refreshReuseGrace) {
    }

    public record Cookies(@DefaultValue("false") boolean secure) {
    }

    public record Cors(@DefaultValue("http://localhost:3000") List<String> allowedOrigins) {
    }

    public record Throttle(
            @DefaultValue("memory") String mode,
            @DefaultValue("5") int maxAttempts,
            @DefaultValue("PT15M") Duration window,
            @DefaultValue("10") int registerAttempts) {
    }
}
