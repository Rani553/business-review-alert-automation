package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class GroqPropertiesTest {

    private GroqProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("app.groq", GroqProperties.class);
    }

    @Test
    void usesDefaultsWhenNothingIsSet() {
        GroqProperties properties = bind(Map.of());

        assertThat(properties.baseUrl()).isEqualTo("https://api.groq.com/openai/v1");
        assertThat(properties.model()).isEqualTo("openai/gpt-oss-120b");
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(20));
        assertThat(properties.hasApiKey()).isFalse();
    }

    @Test
    void readsConfiguredValues() {
        GroqProperties properties = bind(Map.of(
                "app.groq.base-url", "http://localhost:9999",
                "app.groq.model", "some/other-model",
                "app.groq.timeout", "5s",
                "app.groq.api-key", "abc"));

        assertThat(properties.baseUrl()).isEqualTo("http://localhost:9999");
        assertThat(properties.model()).isEqualTo("some/other-model");
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.hasApiKey()).isTrue();
    }

    @Test
    void blankModelFallsBackToTheDefault() {
        // GROQ_MODEL= in .env gives an empty string, not a missing value
        assertThat(bind(Map.of("app.groq.model", "  ")).model()).isEqualTo("openai/gpt-oss-120b");
        assertThat(bind(Map.of("app.groq.model", "")).model()).isEqualTo("openai/gpt-oss-120b");
    }

    @Test
    void blankKeyCountsAsNotSet() {
        assertThat(bind(Map.of("app.groq.api-key", "  ")).hasApiKey()).isFalse();
    }

    @Test
    void toStringNeverContainsTheKey() {
        GroqProperties properties = bind(Map.of("app.groq.api-key", "super-secret-key"));

        assertThat(properties.toString()).doesNotContain("super-secret-key").contains("<set>");
    }

    @Test
    void toStringSaysWhenNoKeyIsSet() {
        assertThat(bind(Map.of()).toString()).contains("<not set>");
    }
}
