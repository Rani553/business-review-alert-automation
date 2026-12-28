package com.reviewalert.telegram;

/** No connect link can be made, because the name of the bot (TELEGRAM_BOT_USERNAME) is not set. */
public class TelegramLinkingUnavailableException extends RuntimeException {

    public TelegramLinkingUnavailableException() {
        super("Telegram linking is not available");
    }
}
