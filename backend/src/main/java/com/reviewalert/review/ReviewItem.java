package com.reviewalert.review;

import java.time.Instant;

/**
 * A review as the owner API shows it: exactly these fields. There is no internal id, no business
 * id and no Google review id. Severity, suggested reply and review date are null for reviews that
 * were only saved as baseline or saved before the review date was kept.
 */
public record ReviewItem(String reviewerName, Integer rating, String text, String sentiment, Integer severity,
        String suggestedReply, boolean alerted, Instant reviewedAt) {
}
