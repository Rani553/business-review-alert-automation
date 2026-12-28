package com.reviewalert.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import com.reviewalert.telegram.BotReplies;
import com.reviewalert.telegram.FirstCheckTrigger;
import com.reviewalert.telegram.TelegramLinkService;
import com.reviewalert.telegram.TelegramPollingLoop;
import com.reviewalert.telegram.TelegramPollingRunner;
import com.reviewalert.telegram.TelegramUpdateHandler;
import com.reviewalert.telegram.TelegramUpdateSource;

/**
 * Everything that polls Telegram. It exists only when {@code app.telegram.polling.enabled} is true
 * and the app is not in run-once mode, so a local run or a second instance never polls by accident.
 */
@Configuration
@Conditional(PollingEnabledCondition.class)
public class TelegramPollingConfig {

    @Bean
    TelegramUpdateHandler telegramUpdateHandler(TelegramLinkService links, BotReplies replies,
            FirstCheckTrigger firstCheck, Clock clock) {
        return new TelegramUpdateHandler(links, replies, firstCheck, clock);
    }

    @Bean
    TelegramPollingLoop telegramPollingLoop(TelegramUpdateSource source, TelegramUpdateHandler handler, Clock clock) {
        return new TelegramPollingLoop(source, handler::handle, clock, Math::random, duration -> Thread.sleep(duration));
    }

    @Bean
    TelegramPollingRunner telegramPollingRunner(TelegramPollingLoop loop) {
        return new TelegramPollingRunner(loop);
    }
}
