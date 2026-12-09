package com.whitecat.os.auth;

import com.whitecat.os.config.AppProperties;
import java.time.Duration;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** Builds the HttpOnly, path-scoped refresh cookie. */
@Component
public class RefreshCookieFactory {

    public static final String NAME = "wc_refresh";
    private static final String PATH = "/api/auth";

    private final AppProperties properties;

    public RefreshCookieFactory(AppProperties properties) {
        this.properties = properties;
    }

    public ResponseCookie create(String token) {
        return ResponseCookie.from(NAME, token)
                .httpOnly(true)
                .secure(properties.cookies().secure())
                .sameSite("Lax")
                .path(PATH)
                .maxAge(properties.jwt().refreshTtl())
                .build();
    }

    public ResponseCookie clear() {
        return ResponseCookie.from(NAME, "")
                .httpOnly(true)
                .secure(properties.cookies().secure())
                .sameSite("Lax")
                .path(PATH)
                .maxAge(Duration.ZERO)
                .build();
    }
}
