package com.reviewalert.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for the SerpApi review provider. The key comes from SERPAPI_KEY and is only
 * needed when the provider is actually used, so it may be empty at startup.
 */
@ConfigurationProperties(prefix = "app.serpapi")
public record SerpApiProperties(
        @DefaultValue("https://serpapi.com") String baseUrl,
        @DefaultValue("20s") Duration timeout,
        String apiKey) {

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** Never prints the key. */
    @Override
    public String toString() {
        return "SerpApiProperties[baseUrl=" + baseUrl + ", timeout=" + timeout
                + ", apiKey=" + (hasApiKey() ? "<set>" : "<not set>") + "]";
    }
}
