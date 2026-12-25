package com.reviewalert.review;

import java.util.Set;

/**
 * Where the reviews of the businesses are saved. The business check depends only on this
 * interface, so its logic can be tested without a database.
 */
public interface ReviewStore {

    /** Every saved review id of one business, with no limit (decision 19). */
    Set<String> savedReviewIds(int businessId);

    /**
     * Saves the review in one short transaction of its own.
     *
     * @return true when a row was inserted, false when the business already had a review with this id
     * @throws RuntimeException for any other problem, such as a database that is down
     */
    boolean saveIfAbsent(NewReview review);
}
