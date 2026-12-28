package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;

/**
 * The whole application with polling switched on, on a real PostgreSQL: every bean the polling
 * needs is found. The source is a quiet stub, so nothing talks to Telegram.
 */
@SpringBootTest
@Testcontainers
@Import(TelegramPollingWiringDatabaseTest.QuietSource.class)
@TestPropertySource(properties = {"app.jwt.secret=wiring-test-secret-0123456789-abcdefghij-0123456789",
    "app.telegram.polling.enabled=true", "app.scheduler.enabled=false",
    // Dummy values: polling on requires them at startup (see RequiredSettingsPostProcessor). The source is a
    // stub and no first check runs, so nothing ever uses them.
    "TELEGRAM_BOT_TOKEN=dummy-token", "TELEGRAM_BOT_USERNAME=MyDevBot", "SERPAPI_KEY=dummy-key",
    "GROQ_API_KEY=dummy-key"})
class TelegramPollingWiringDatabaseTest {

    @TestConfiguration
    static class QuietSource {
        @Bean
        @Primary
        TelegramUpdateSource quietSource() {
            return new TelegramUpdateSource() {
                @Override
                public void prepare() {
                }

                @Override
                public List<TelegramUpdate> fetch(Long offset) {
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                    return List.of();
                }
            };
        }
    }

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    ApplicationContext context;

    @Test
    void thePollingBeansExistAndTheRunnerIsRunning() {
        assertThat(context.getBean(TelegramUpdateHandler.class)).isNotNull();
        assertThat(context.getBean(TelegramPollingLoop.class)).isNotNull();
        assertThat(context.getBean(TelegramPollingRunner.class).isRunning()).isTrue();
        assertThat(context.getBean(FirstCheckTrigger.class)).isInstanceOf(BackgroundFirstCheck.class);
    }
}
