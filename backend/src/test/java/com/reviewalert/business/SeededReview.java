package com.reviewalert.business;

import java.time.Instant;

/** A review row for the API tests, put into the store behind the API's back, as the hourly job would. */
record SeededReview(String reviewerName, int rating, String text, String sentiment, Integer severity,
        String suggestedReply, boolean alerted, Instant reviewedAt, Instant createdAt) {

    static SeededReview at(String reviewerName, Instant reviewedAt, Instant createdAt) {
        return new SeededReview(reviewerName, 2, "Text of " + reviewerName, "Negative", 7, "Reply to " + reviewerName,
                true, reviewedAt, createdAt);
    }
}
