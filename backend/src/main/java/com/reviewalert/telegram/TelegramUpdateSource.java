package com.reviewalert.telegram;

import java.util.List;

/** Where the bot gets its updates from. Today that is long polling; a webhook comes after the deploy (M15). */
public interface TelegramUpdateSource {

    /**
     * Makes polling possible: removes a webhook if the bot has one, and keeps the updates that are waiting.
     *
     * @throws TelegramApiException when Telegram could not be reached or refused
     */
    void prepare();

    /**
     * Waits up to the long-poll time for updates. Asking with an offset tells Telegram that every
     * update before it has been handled.
     *
     * @param offset the update id after the last handled one, or null for "everything not yet confirmed"
     * @throws TelegramApiException when Telegram could not be reached or refused
     */
    List<TelegramUpdate> fetch(Long offset);
}
