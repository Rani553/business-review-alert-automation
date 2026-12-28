package com.reviewalert.telegram;

/**
 * One update from Telegram, reduced to what the bot needs. {@code chatId}, {@code chatType} and
 * {@code text} are null when the update is not a plain message (an edited message, a sticker, ...),
 * but the update is still returned so the offset can move past it. The text can hold a link token,
 * so {@code toString} shows none of the content.
 */
public record TelegramUpdate(long updateId, String chatId, String chatType, String text) {

    @Override
    public String toString() {
        return "TelegramUpdate[updateId=" + updateId + "]";
    }
}
