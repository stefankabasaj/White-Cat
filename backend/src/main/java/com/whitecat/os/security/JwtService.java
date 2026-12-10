package com.whitecat.os.security;

import com.whitecat.os.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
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
 * the active organization and credential version; roles are resolved from the database.
 */
@Service
public class JwtService {

    private static final String ORG_CLAIM = "org";
    private static final String CREDENTIAL_VERSION_CLAIM = "cv";

    private final SecretKey key;
    private final AppProperties.Jwt config;
    private final JwtParser parser;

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
        this.parser = Jwts.parser().verifyWith(key).requireIssuer(jwt.issuer()).build();
    }

    public String createAccessToken(UUID userId, UUID organizationId, UUID credentialVersion) {
        Instant now = Instant.now();
        return Jwts.builder()
                .issuer(config.issuer())
                .subject(userId.toString())
                .claim(ORG_CLAIM, organizationId.toString())
                .claim(CREDENTIAL_VERSION_CLAIM, credentialVersion.toString())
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
            var signed = parser.parseSignedClaims(token);
            if (!"HS256".equals(signed.getHeader().getAlgorithm())) {
                return Optional.empty();
            }
            Claims claims = signed.getPayload();
            String org = claims.get(ORG_CLAIM, String.class);
            String credentialVersion = claims.get(CREDENTIAL_VERSION_CLAIM, String.class);
            if (claims.getSubject() == null || org == null || credentialVersion == null || claims.getExpiration() == null
                    || claims.getIssuedAt() == null || !claims.getExpiration().after(claims.getIssuedAt())
                    || claims.getIssuedAt().toInstant().isAfter(Instant.now().plusSeconds(30))) {
                return Optional.empty();
            }
            return Optional.of(new ParsedToken(UUID.fromString(claims.getSubject()), UUID.fromString(org),
                    UUID.fromString(credentialVersion)));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public record ParsedToken(UUID userId, UUID organizationId, UUID credentialVersion) {
    }
}
