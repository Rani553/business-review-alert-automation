package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class SerpApiPropertiesTest {

    private SerpApiProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("app.serpapi", SerpApiProperties.class);
    }

    @Test
    void usesDefaultsWhenNothingIsSet() {
        SerpApiProperties properties = bind(Map.of());

        assertThat(properties.baseUrl()).isEqualTo("https://serpapi.com");
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(20));
        assertThat(properties.hasApiKey()).isFalse();
    }

    @Test
    void readsConfiguredValues() {
        SerpApiProperties properties = bind(Map.of(
                "app.serpapi.base-url", "http://localhost:9999",
                "app.serpapi.timeout", "5s",
                "app.serpapi.api-key", "abc"));

        assertThat(properties.baseUrl()).isEqualTo("http://localhost:9999");
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.hasApiKey()).isTrue();
    }

    @Test
    void blankKeyCountsAsNotSet() {
        assertThat(bind(Map.of("app.serpapi.api-key", "  ")).hasApiKey()).isFalse();
    }

    @Test
    void toStringNeverContainsTheKey() {
        SerpApiProperties properties = bind(Map.of("app.serpapi.api-key", "super-secret-key"));

        assertThat(properties.toString()).doesNotContain("super-secret-key").contains("<set>");
    }
}
