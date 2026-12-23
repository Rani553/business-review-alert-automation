package com.reviewalert.review;

import java.time.Instant;

/** One review as fetched from a provider. Not a database entity. */
public record ReviewData(
        String reviewId,
        String reviewerName,
        String reviewText,
        int starRating,
        Instant isoDate) {

    /** Leaves out the reviewer name and the review text, so a log line or a test failure never shows them. */
    @Override
    public String toString() {
        return "ReviewData[reviewId=" + reviewId + ", starRating=" + starRating + ", isoDate=" + isoDate + "]";
    }
}
