package com.reviewalert.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.reviewalert.telegram.TelegramBotApiClient;

/**
 * The Telegram Bot API client of the linking. Its read timeout is longer than the long-poll time,
 * otherwise every quiet poll would time out. The token is checked at call time, so a missing one
 * does not stop the app unless polling is switched on (see {@link RequiredSettingsPostProcessor}).
 */
@Configuration
@EnableConfigurationProperties(TelegramBotProperties.class)
public class TelegramBotConfig {

    private static final Duration READ_MARGIN = Duration.ofSeconds(10);

    /** One object that is both the update source and the reply sender. */
    @Bean
    TelegramBotApiClient telegramBotApiClient(TelegramProperties telegram, TelegramBotProperties bot) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(telegram.timeout()).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(bot.longPollTimeout().plus(READ_MARGIN));
        RestClient restClient = RestClient.builder()
                .baseUrl(telegram.baseUrl())
                .requestFactory(requestFactory)
                .build();
        return new TelegramBotApiClient(restClient, telegram.botToken(), bot.longPollTimeout());
    }
}
