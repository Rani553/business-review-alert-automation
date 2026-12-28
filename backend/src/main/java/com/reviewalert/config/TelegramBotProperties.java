package com.reviewalert.config;

import java.time.Duration;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the Telegram linking (M10), next to {@link TelegramProperties} which keeps the bot
 * token. Polling is off by default: only one app instance may poll a bot (Telegram answers 409 to a
 * second poller), so only the deployed server switches it on. A blank switch means its default.
 */
@ConfigurationProperties(prefix = "app.telegram")
public record TelegramBotProperties(
        String botUsername,
        @DefaultValue Polling polling,
        @DefaultValue FirstCheck firstCheck) {

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{5,32}");

    public TelegramBotProperties {
        polling = polling == null ? new Polling(null, null) : polling;
        firstCheck = firstCheck == null ? new FirstCheck(null, null) : firstCheck;
    }

    /** How the bot polls Telegram for updates. */
    public record Polling(Boolean enabled, @DefaultValue("30s") Duration longPollTimeout) {

        public Polling {
            enabled = enabled != null && enabled;
            longPollTimeout = longPollTimeout == null ? Duration.ofSeconds(30) : longPollTimeout;
        }
    }

    /** The check that runs right after a business is linked. It spends real SerpApi searches. */
    public record FirstCheck(Boolean enabled, @DefaultValue("10m") Duration cooldown) {

        public FirstCheck {
            enabled = enabled == null || enabled;
            cooldown = cooldown == null ? Duration.ofMinutes(10) : cooldown;
        }
    }

    public boolean pollingEnabled() {
        return polling.enabled();
    }

    public Duration longPollTimeout() {
        return polling.longPollTimeout();
    }

    public boolean firstCheckEnabled() {
        return firstCheck.enabled();
    }

    public Duration firstCheckCooldown() {
        return firstCheck.cooldown();
    }

    /** The bot username without a leading "@", or empty when it is missing or does not look like a Telegram username. */
    public Optional<String> username() {
        if (botUsername == null) {
            return Optional.empty();
        }
        String name = botUsername.strip();
        if (name.startsWith("@")) {
            name = name.substring(1);
        }
        return USERNAME.matcher(name).matches() ? Optional.of(name) : Optional.empty();
    }
}
