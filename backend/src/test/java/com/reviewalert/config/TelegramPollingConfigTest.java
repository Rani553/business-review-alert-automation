package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.junit.jupiter.api.extension.ExtendWith;

import com.reviewalert.telegram.BotReplies;
import com.reviewalert.telegram.FirstCheckTrigger;
import com.reviewalert.telegram.TelegramLinkService;
import com.reviewalert.telegram.TelegramPollingAnnouncer;
import com.reviewalert.telegram.TelegramPollingLoop;
import com.reviewalert.telegram.TelegramPollingRunner;
import com.reviewalert.telegram.TelegramUpdate;
import com.reviewalert.telegram.TelegramUpdateHandler;
import com.reviewalert.telegram.TelegramUpdateSource;

/** The polling is created only when it is switched on, and never in run-once mode. */
@ExtendWith(OutputCaptureExtension.class)
class TelegramPollingConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TelegramPollingConfig.class)
            .withBean(Clock.class, Clock::systemUTC)
            .withBean(TelegramUpdateSource.class, () -> new TelegramUpdateSource() {
                @Override
                public void prepare() {
                }

                @Override
                public List<TelegramUpdate> fetch(Long offset) {
                    return List.of();
                }
            })
            .withBean(BotReplies.class, () -> (chatId, text) -> { })
            .withBean(FirstCheckTrigger.class, () -> businessId -> { })
            .withBean(TelegramLinkService.class, () -> new TelegramLinkService(null, null, null));

    @Test
    void withoutTheSwitchNothingIsCreated() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(TelegramUpdateHandler.class);
            assertThat(context).doesNotHaveBean(TelegramPollingLoop.class);
            assertThat(context).doesNotHaveBean(TelegramPollingRunner.class);
        });
    }

    @Test
    void aBlankSwitchMeansOff() {
        runner.withPropertyValues("app.telegram.polling.enabled=").run(context -> {
            assertThat(context).doesNotHaveBean(TelegramPollingRunner.class);
        });
    }

    @Test
    void withTheSwitchOnTheHandlerTheLoopAndTheRunnerExist() {
        runner.withPropertyValues("app.telegram.polling.enabled=true").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(TelegramUpdateHandler.class);
            assertThat(context).hasSingleBean(TelegramPollingLoop.class);
            assertThat(context).hasSingleBean(TelegramPollingRunner.class);
            assertThat(context.getBean(TelegramPollingRunner.class).isRunning()).isTrue();
        });
    }

    @Test
    void runOnceNeverPollsEvenWithTheSwitchOn() {
        runner.withPropertyValues("app.telegram.polling.enabled=true", "app.run-once=true").run(context -> {
            assertThat(context).doesNotHaveBean(TelegramPollingRunner.class);
            assertThat(context).doesNotHaveBean(TelegramUpdateHandler.class);
        });
    }

    // --- the startup line ---

    @Test
    void theStartupLineSaysOnOrOffAndWhyOnlyOneInstanceMayPoll(CapturedOutput output) {
        new TelegramPollingAnnouncer(new TelegramBotProperties(null, new TelegramBotProperties.Polling(true, null), null),
                false).announce();
        new TelegramPollingAnnouncer(new TelegramBotProperties(null, null, null), false).announce();

        assertThat(output.getAll()).contains("Telegram polling is ON").contains("one instance")
                .contains("Telegram polling is OFF").contains("TELEGRAM_POLLING_ENABLED=true");
    }

    @Test
    void runOnceSaysNothing(CapturedOutput output) {
        new TelegramPollingAnnouncer(new TelegramBotProperties(null, null, null), true).announce();

        assertThat(output.getAll()).doesNotContain("Telegram polling");
    }
}
