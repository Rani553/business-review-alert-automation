package com.reviewalert.telegram;

/** Sends the bot's plain text answers to a chat. */
public interface BotReplies {

    /** @throws TelegramApiException when the message was not delivered */
    void reply(String chatId, String text);
}
