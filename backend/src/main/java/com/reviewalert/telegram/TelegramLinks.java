package com.reviewalert.telegram;

import java.time.Instant;
import java.util.Optional;

/**
 * Where link tokens (only their SHA-256 hashes) and the chat of a business are kept. The owner
 * methods take the owner id and check it in the query itself, so a business of another owner looks
 * exactly like one that does not exist.
 */
public interface TelegramLinks {

    /**
     * Stores a new open link for the owner's active or paused business and removes the older open
     * one, in one step.
     *
     * @return false when the owner has no such business (nothing was changed)
     */
    boolean createLink(int ownerId, int businessId, String tokenHash, Instant now, Instant expiresAt);

    /**
     * Uses up an open, unexpired token and sets the chat of its business, in one step. If the
     * business is gone (deleted), nothing changes and the token stays unused.
     *
     * @return the linked business, or empty for an unknown, used or expired token
     */
    Optional<LinkedBusiness> consume(String tokenHash, String chatId, Instant now);

    /**
     * Clears the chat of the owner's business and removes its open link.
     *
     * @return false when the owner has no such business; true also when it was not linked
     */
    boolean unlink(int ownerId, int businessId);
}
