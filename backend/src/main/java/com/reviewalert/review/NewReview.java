package com.reviewalert.review;

import java.time.Instant;

/**
 * One review row to save. {@code severityScore}, {@code suggestedReply} and {@code reviewedAt}
 * may be null.
 */
public record NewReview(
        int businessId,
        String reviewId,
        String reviewerName,
        String reviewText,
        int starRating,
        String sentiment,
        Integer severityScore,
        String suggestedReply,
        boolean alerted,
        Instant reviewedAt) {

    /** Leaves out the reviewer name, the review text and the reply, so a log line never shows them. */
    @Override
    public String toString() {
        return "NewReview[businessId=" + businessId + ", reviewId=" + reviewId + ", alerted=" + alerted + "]";
    }
}
