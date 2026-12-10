package com.whitecat.os.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.whitecat.os.config.AppProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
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

        UUID version = UUID.randomUUID();
        var parsed = service.parse(service.createAccessToken(user, org, version));

        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(user);
        assertThat(parsed.get().organizationId()).isEqualTo(org);
        assertThat(parsed.get().credentialVersion()).isEqualTo(version);
    }

    @Test
    void rejectsTamperedToken() {
        JwtService service = new JwtService(props(SECRET, Duration.ofMinutes(15)));
        String token = service.createAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");

        assertThat(service.parse(tampered)).isEmpty();
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        JwtService issuer = new JwtService(props("another-secret-0123456789abcdef0123456789ab", Duration.ofMinutes(15)));
        JwtService verifier = new JwtService(props(SECRET, Duration.ofMinutes(15)));

        assertThat(verifier.parse(issuer.createAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()))).isEmpty();
    }

    @Test
    void rejectsExpiredToken() {
        JwtService service = new JwtService(props(SECRET, Duration.ofSeconds(-5)));

        assertThat(service.parse(service.createAccessToken(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()))).isEmpty();
    }

    @Test
    void rejectsSignedTokensWithoutRequiredLifetimeClaims() {
        JwtService service = new JwtService(props(SECRET, Duration.ofMinutes(15)));
        var key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        String noExpiration = Jwts.builder().issuer("white-cat-os").subject(UUID.randomUUID().toString())
                .claim("org", UUID.randomUUID().toString()).claim("cv", UUID.randomUUID().toString()).issuedAt(Date.from(now))
                .signWith(key, Jwts.SIG.HS256).compact();
        String noIssuedAt = Jwts.builder().issuer("white-cat-os").subject(UUID.randomUUID().toString())
                .claim("org", UUID.randomUUID().toString()).claim("cv", UUID.randomUUID().toString()).expiration(Date.from(now.plusSeconds(900)))
                .signWith(key, Jwts.SIG.HS256).compact();
        assertThat(service.parse(noExpiration)).isEmpty();
        assertThat(service.parse(noIssuedAt)).isEmpty();
    }

    @Test
    void rejectsTokensIssuedFarInTheFuture() {
        JwtService service = new JwtService(props(SECRET, Duration.ofMinutes(15)));
        var key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant future = Instant.now().plusSeconds(120);
        String token = Jwts.builder().issuer("white-cat-os").subject(UUID.randomUUID().toString())
                .claim("org", UUID.randomUUID().toString()).claim("cv", UUID.randomUUID().toString()).issuedAt(Date.from(future))
                .expiration(Date.from(future.plusSeconds(900))).signWith(key, Jwts.SIG.HS256).compact();
        assertThat(service.parse(token)).isEmpty();
    }

    @Test
    void rejectsLegacyTokenWithoutCredentialVersion() {
        JwtService service = new JwtService(props(SECRET, Duration.ofMinutes(15)));
        var key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        String token = Jwts.builder().issuer("white-cat-os").subject(UUID.randomUUID().toString())
                .claim("org", UUID.randomUUID().toString()).issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(900))).signWith(key, Jwts.SIG.HS256).compact();
        assertThat(service.parse(token)).isEmpty();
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
