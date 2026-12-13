package com.whitecat.os.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The AI workspace talks to the Anthropic Messages API. Both an API key and a model ID are required
 * (it never fabricates answers). The key is read from the environment, never stored in the database.
 */
@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
        @DefaultValue("") String apiKey,
        @DefaultValue("") String model,
        @DefaultValue("https://api.anthropic.com") String baseUrl,
        @DefaultValue("1024") int maxOutputTokens,
        /** Requests per organization per calendar month (UTC); a cost guard, not a billing feature. */
        @DefaultValue("200") int monthlyRequestLimit,
        @DefaultValue("PT45S") Duration timeout) {

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank() && model != null && !model.isBlank();
    }
}
