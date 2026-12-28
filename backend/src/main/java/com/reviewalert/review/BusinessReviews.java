package com.reviewalert.review;

/**
 * Reads the reviews of one business for its owner. The owner id is part of the query itself, so
 * even a caller that forgets to check the business first gets nothing for someone else's business.
 */
public interface BusinessReviews {

    /**
     * Newest first by the review date (reviews without one last), then by the time they were saved.
     * An empty page when the owner has no active or paused business with this id.
     */
    ReviewPage page(int ownerId, int businessId, int page, int size);
}
