package com.reviewalert.business;

import java.util.List;
import java.util.Optional;

/**
 * The businesses of one owner, and nothing else. Every method takes the owner id and only ever
 * sees that owner's businesses that are active or paused: another owner's business, a deleted
 * one, one without an owner and one that does not exist all look the same (nothing found). There
 * is deliberately no method that finds a business by its id alone.
 */
public interface OwnerBusinesses {

    /**
     * Creates an active business with no Telegram chat.
     *
     * @throws DuplicatePlaceException when this owner already has the place (active or paused)
     */
    BusinessResponse create(int ownerId, String placeId, String businessName);

    /** The owner's active and paused businesses, newest first. */
    List<BusinessResponse> list(int ownerId);

    Optional<BusinessResponse> find(int ownerId, int id);

    /** Sets the status ("active", "paused" or "deleted") of the owner's business. Empty when there is none. */
    Optional<BusinessResponse> updateStatus(int ownerId, int id, String status);
}
