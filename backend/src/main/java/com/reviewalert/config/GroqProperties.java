package com.reviewalert.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for the Groq reply suggester. The key comes from GROQ_API_KEY and is only needed
 * when the suggester is actually used, so it may be empty at startup. The model comes from
 * GROQ_MODEL.
 */
@ConfigurationProperties(prefix = "app.groq")
public record GroqProperties(
        @DefaultValue("https://api.groq.com/openai/v1") String baseUrl,
        @DefaultValue(DEFAULT_MODEL) String model,
        @DefaultValue("20s") Duration timeout,
        String apiKey) {

    static final String DEFAULT_MODEL = "openai/gpt-oss-120b";

    /** An empty GROQ_MODEL (for example "GROQ_MODEL=" in .env) means the default model. */
    public GroqProperties {
        if (model == null || model.isBlank()) {
            model = DEFAULT_MODEL;
        }
    }

    public boolean hasApiKey() {
        return apiKey != null && !apiKey.isBlank();
    }

    /** Never prints the key. */
    @Override
    public String toString() {
        return "GroqProperties[baseUrl=" + baseUrl + ", model=" + model + ", timeout=" + timeout
                + ", apiKey=" + (hasApiKey() ? "<set>" : "<not set>") + "]";
    }
}
