package com.whitecat.os.ai;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Configuration for the optional Anthropic Messages API integration. */
@ConfigurationProperties(prefix = "app.ai")
public record AiProperties(
        @DefaultValue("") String apiKey,
        @DefaultValue("") String model,
        @DefaultValue("https://api.anthropic.com") String baseUrl,
        @DefaultValue("1024") int maxOutputTokens,
        /** Request limit per organization and UTC calendar month. */
        @DefaultValue("200") int monthlyRequestLimit,
        @DefaultValue("PT45S") Duration timeout) {

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank() && model != null && !model.isBlank();
    }
}
