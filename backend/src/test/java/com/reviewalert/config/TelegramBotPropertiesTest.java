package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class TelegramBotPropertiesTest {

    @Configuration
    @EnableConfigurationProperties(TelegramBotProperties.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Config.class);

    @Test
    void theDefaultsAreSafe() {
        runner.run(context -> {
            TelegramBotProperties properties = context.getBean(TelegramBotProperties.class);
            assertThat(properties.pollingEnabled()).isFalse();
            assertThat(properties.longPollTimeout()).isEqualTo(Duration.ofSeconds(30));
            assertThat(properties.firstCheckEnabled()).isTrue();
            assertThat(properties.firstCheckCooldown()).isEqualTo(Duration.ofMinutes(10));
            assertThat(properties.username()).isEmpty();
        });
    }

    @Test
    void theSettingsAreRead() {
        runner.withPropertyValues("app.telegram.polling.enabled=true", "app.telegram.polling.long-poll-timeout=20s",
                "app.telegram.first-check.enabled=false", "app.telegram.first-check.cooldown=5m",
                "app.telegram.bot-username=MyDevBot").run(context -> {
                    TelegramBotProperties properties = context.getBean(TelegramBotProperties.class);
                    assertThat(properties.pollingEnabled()).isTrue();
                    assertThat(properties.longPollTimeout()).isEqualTo(Duration.ofSeconds(20));
                    assertThat(properties.firstCheckEnabled()).isFalse();
                    assertThat(properties.firstCheckCooldown()).isEqualTo(Duration.ofMinutes(5));
                    assertThat(properties.username()).contains("MyDevBot");
                });
    }

    @Test
    void aBlankSwitchMeansItsDefault() {
        runner.withPropertyValues("app.telegram.polling.enabled=", "app.telegram.first-check.enabled=").run(context -> {
            TelegramBotProperties properties = context.getBean(TelegramBotProperties.class);
            assertThat(properties.pollingEnabled()).isFalse();
            assertThat(properties.firstCheckEnabled()).isTrue();
        });
    }

    @Test
    void theUsernameLosesAnAtSignAndIsCheckedForShape() {
        assertThat(new TelegramBotProperties("@MyDevBot", null, null).username()).contains("MyDevBot");
        assertThat(new TelegramBotProperties("  my_bot_1  ", null, null).username()).contains("my_bot_1");
        for (String bad : new String[] {null, "", "  ", "abcd", "has space", "bad-dash", "x".repeat(33), "ünicode_bot"}) {
            assertThat(new TelegramBotProperties(bad, null, null).username()).as("username %s", bad).isEmpty();
        }
    }
}
