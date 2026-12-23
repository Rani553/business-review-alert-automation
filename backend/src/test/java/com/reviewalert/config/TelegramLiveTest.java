package com.reviewalert.config;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.reviewalert.alert.AlertMessage;
import com.reviewalert.alert.AlertSender;

/**
 * Sends one real, clearly made-up alert to a real Telegram chat. Never runs by default and never
 * in CI: it only runs when RUN_LIVE_TESTS=true. Needs TELEGRAM_BOT_TOKEN and LIVE_CHAT_ID in the
 * environment.
 *
 * <p>It passes when no exception is thrown. It prints only "sent", never the token, the chat id
 * or the URL. A failure shows the short exception message, which never contains the token.
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_TESTS", matches = "true")
class TelegramLiveTest {

    @Test
    void sendsAMadeUpAlertToTheGivenChat() {
        TelegramProperties properties = new TelegramProperties(
                "https://api.telegram.org", Duration.ofSeconds(15), requiredEnv("TELEGRAM_BOT_TOKEN"));
        AlertSender sender = new TelegramConfig().alertSender(properties);
        AlertMessage message = new AlertMessage(
                "Test Cafe (live test)", "Test Person", 1,
                "This is a made-up review from the Review Alert live test. Please ignore it.",
                "Thank you for your feedback. This is a made-up reply from the live test.");

        sender.send(requiredEnv("LIVE_CHAT_ID"), message);

        System.out.println("Live Telegram check: sent");
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new AssertionError(name + " is not set");
        }
        return value;
    }
}
