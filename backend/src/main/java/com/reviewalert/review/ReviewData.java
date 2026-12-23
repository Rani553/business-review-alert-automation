package com.reviewalert.review;

import java.time.Instant;

/** One review as fetched from a provider. Not a database entity. */
public record ReviewData(
        String reviewId,
        String reviewerName,
        String reviewText,
        int starRating,
        Instant isoDate) {
}
