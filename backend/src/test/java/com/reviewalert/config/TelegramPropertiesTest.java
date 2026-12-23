package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class TelegramPropertiesTest {

    private TelegramProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("app.telegram", TelegramProperties.class);
    }

    @Test
    void usesDefaultsWhenNothingIsSet() {
        TelegramProperties properties = bind(Map.of());

        assertThat(properties.baseUrl()).isEqualTo("https://api.telegram.org");
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(15));
        assertThat(properties.hasBotToken()).isFalse();
    }

    @Test
    void readsConfiguredValues() {
        TelegramProperties properties = bind(Map.of(
                "app.telegram.base-url", "http://localhost:9999",
                "app.telegram.timeout", "5s",
                "app.telegram.bot-token", "abc"));

        assertThat(properties.baseUrl()).isEqualTo("http://localhost:9999");
        assertThat(properties.timeout()).isEqualTo(Duration.ofSeconds(5));
        assertThat(properties.hasBotToken()).isTrue();
    }

    @Test
    void blankTokenCountsAsNotSet() {
        assertThat(bind(Map.of("app.telegram.bot-token", "  ")).hasBotToken()).isFalse();
    }

    @Test
    void toStringNeverContainsTheToken() {
        TelegramProperties properties = bind(Map.of("app.telegram.bot-token", "123456:super-secret-token"));

        assertThat(properties.toString()).doesNotContain("super-secret-token").contains("<set>");
    }

    @Test
    void toStringSaysWhenNoTokenIsSet() {
        assertThat(bind(Map.of()).toString()).contains("<not set>");
    }
}
