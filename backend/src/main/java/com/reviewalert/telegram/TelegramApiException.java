package com.reviewalert.telegram;

import java.time.Duration;

/**
 * A call to the Telegram Bot API failed. The message is short and fixed (plus Telegram's own
 * description, cut and without the bot token), there is never a cause, because Spring's exceptions
 * quote the request URL and the URL holds the bot token.
 */
public class TelegramApiException extends RuntimeException {

    /** What went wrong, so the polling loop can decide how long to wait. */
    public enum Kind {
        /** TELEGRAM_BOT_TOKEN is empty. */
        NOT_CONFIGURED,
        /** HTTP 401 or 404: the token is wrong. */
        UNAUTHORIZED,
        /** HTTP 409: another poller or a webhook is active. */
        CONFLICT,
        /** HTTP 429: too many requests. */
        RATE_LIMITED,
        /** Anything else, including timeouts. */
        FAILED
    }

    private final Kind kind;
    private final Duration retryAfter;

    public TelegramApiException(Kind kind, String message) {
        this(kind, message, Duration.ZERO);
    }

    public TelegramApiException(Kind kind, String message, Duration retryAfter) {
        super(message);
        this.kind = kind;
        this.retryAfter = retryAfter;
    }

    public Kind kind() {
        return kind;
    }

    /** What Telegram asked for on HTTP 429, otherwise zero. */
    public Duration retryAfter() {
        return retryAfter;
    }
}
