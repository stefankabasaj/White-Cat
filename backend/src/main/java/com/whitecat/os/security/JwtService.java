package com.whitecat.os.security;

import com.whitecat.os.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.stereotype.Service;

/**
 * Issues and verifies short-lived access tokens (HS256). The token only identifies the user and
 * the active organization; the role is always re-read from the database per request.
 */
@Service
public class JwtService {

    private static final String ORG_CLAIM = "org";

    private final SecretKey key;
    private final AppProperties.Jwt config;

    public JwtService(AppProperties properties) {
        AppProperties.Jwt jwt = properties.jwt();
        String secret = jwt.secret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "JWT_SECRET (app.jwt.secret) must be set to at least 32 bytes. "
                            + "For local development run with the 'dev' Spring profile.");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.config = jwt;
    }

    public String createAccessToken(UUID userId, UUID organizationId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(config.issuer())
                .subject(userId.toString())
                .claim(ORG_CLAIM, organizationId.toString())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(config.accessTtl())))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    public long accessTtlSeconds() {
        return config.accessTtl().toSeconds();
    }

    public Optional<ParsedToken> parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(config.issuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            String org = claims.get(ORG_CLAIM, String.class);
            if (claims.getSubject() == null || org == null) {
                return Optional.empty();
            }
            return Optional.of(new ParsedToken(UUID.fromString(claims.getSubject()), UUID.fromString(org)));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public record ParsedToken(UUID userId, UUID organizationId) {
    }
}
