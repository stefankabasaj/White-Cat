package com.whitecat.os.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.whitecat.os.config.AppProperties;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789abcdef0123456789";

    private static AppProperties props(String secret, Duration accessTtl) {
        return new AppProperties(
                new AppProperties.Jwt(secret, accessTtl, Duration.ofDays(30), "white-cat-os", Duration.ofSeconds(10)),
                new AppProperties.Cookies(false),
                new AppProperties.Cors(List.of("http://localhost:3000")),
                "http://localhost:3000",
                new AppProperties.Throttle("memory", 5, Duration.ofMinutes(15), 10));
    }

    @Test
    void roundTripsUserAndOrganization() {
        JwtService service = new JwtService(props(SECRET, Duration.ofMinutes(15)));
        UUID user = UUID.randomUUID();
        UUID org = UUID.randomUUID();

        var parsed = service.parse(service.createAccessToken(user, org));

        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(user);
        assertThat(parsed.get().organizationId()).isEqualTo(org);
    }

    @Test
    void rejectsTamperedToken() {
        JwtService service = new JwtService(props(SECRET, Duration.ofMinutes(15)));
        String token = service.createAccessToken(UUID.randomUUID(), UUID.randomUUID());
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");

        assertThat(service.parse(tampered)).isEmpty();
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        JwtService issuer = new JwtService(props("another-secret-0123456789abcdef0123456789ab", Duration.ofMinutes(15)));
        JwtService verifier = new JwtService(props(SECRET, Duration.ofMinutes(15)));

        assertThat(verifier.parse(issuer.createAccessToken(UUID.randomUUID(), UUID.randomUUID()))).isEmpty();
    }

    @Test
    void rejectsExpiredToken() {
        JwtService service = new JwtService(props(SECRET, Duration.ofSeconds(-5)));

        assertThat(service.parse(service.createAccessToken(UUID.randomUUID(), UUID.randomUUID()))).isEmpty();
    }

    @Test
    void rejectsGarbage() {
        JwtService service = new JwtService(props(SECRET, Duration.ofMinutes(15)));

        assertThat(service.parse("not-a-jwt")).isEmpty();
        assertThat(service.parse("")).isEmpty();
    }

    @Test
    void refusesToStartWithWeakOrMissingSecret() {
        assertThatThrownBy(() -> new JwtService(props("too-short", Duration.ofMinutes(15))))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService(props(null, Duration.ofMinutes(15))))
                .isInstanceOf(IllegalStateException.class);
    }
}
