package com.reviewalert.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for the Telegram alert sender. The token comes from TELEGRAM_BOT_TOKEN and is only
 * needed when the sender is actually used, so it may be empty at startup.
 */
@ConfigurationProperties(prefix = "app.telegram")
public record TelegramProperties(
        @DefaultValue("https://api.telegram.org") String baseUrl,
        @DefaultValue("15s") Duration timeout,
        String botToken) {

    public boolean hasBotToken() {
        return botToken != null && !botToken.isBlank();
    }

    /** Never prints the token. */
    @Override
    public String toString() {
        return "TelegramProperties[baseUrl=" + baseUrl + ", timeout=" + timeout
                + ", botToken=" + (hasBotToken() ? "<set>" : "<not set>") + "]";
    }
}
