package com.whitecat.os.config;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("prod")
public class ProductionConfiguration {

    public ProductionConfiguration(AppProperties properties,
                                   @Value("${springdoc.api-docs.enabled:false}") boolean apiDocs,
                                   @Value("${springdoc.swagger-ui.enabled:false}") boolean swagger) {
        validate(properties, apiDocs, swagger);
    }

    static void validate(AppProperties properties, boolean apiDocs, boolean swagger) {
        if (!properties.cookies().secure()) {
            throw new IllegalStateException("Production requires COOKIE_SECURE=true");
        }
        if (!httpsOrigin(properties.frontendBaseUrl())) {
            throw new IllegalStateException("Production requires an HTTPS FRONTEND_BASE_URL without a path");
        }
        if (properties.cors().allowedOrigins().isEmpty()
                || properties.cors().allowedOrigins().stream().anyMatch(origin -> !httpsOrigin(origin))) {
            throw new IllegalStateException("Production requires explicit HTTPS CORS origins");
        }
        if (!"redis".equals(properties.throttle().mode())) {
            throw new IllegalStateException("Production requires THROTTLE_MODE=redis");
        }
        if (apiDocs || swagger) {
            throw new IllegalStateException("Production requires OPENAPI_ENABLED=false");
        }
        String secret = properties.jwt().secret();
        if (secret == null || secret.length() < 48 || secret.toLowerCase(java.util.Locale.ROOT).contains("ci-only-secret")) {
            throw new IllegalStateException("Production requires a fresh random JWT_SECRET of at least 48 characters");
        }
    }

    private static boolean httpsOrigin(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null && uri.getQuery() == null && uri.getFragment() == null
                    && (uri.getPath().isEmpty());
        } catch (IllegalArgumentException | NullPointerException e) {
            return false;
        }
    }
}
