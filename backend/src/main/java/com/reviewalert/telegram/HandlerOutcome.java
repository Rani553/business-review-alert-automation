package com.reviewalert.telegram;

/** What the bot did with one update. Only this (and a business id) is ever logged, never the content. */
public enum HandlerOutcome {
    /** A valid token: the chat is connected to a business. */
    LINKED,
    /** A token that is unknown, used, expired or for a deleted business: the bot said "invalid or expired". */
    INVALID,
    /** Any other text in a private chat: the bot sent the help text. */
    HELP,
    /** A group, a channel or something that is not a text message: no reply, nothing changed. */
    IGNORED,
    /** The chat sent too many messages in a minute: no reply, nothing changed. */
    THROTTLED
}
