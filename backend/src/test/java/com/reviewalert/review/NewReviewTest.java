package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class NewReviewTest {

    @Test
    void keepsTheGivenValues() {
        Instant date = Instant.parse("2026-09-08T13:32:25Z");

        NewReview review = new NewReview(3, "g-1", "Asha", "Cold food", 2, "Negative", 7, "Sorry.", true, date);

        assertThat(review.businessId()).isEqualTo(3);
        assertThat(review.reviewId()).isEqualTo("g-1");
        assertThat(review.reviewerName()).isEqualTo("Asha");
        assertThat(review.reviewText()).isEqualTo("Cold food");
        assertThat(review.starRating()).isEqualTo(2);
        assertThat(review.sentiment()).isEqualTo("Negative");
        assertThat(review.severityScore()).isEqualTo(7);
        assertThat(review.suggestedReply()).isEqualTo("Sorry.");
        assertThat(review.alerted()).isTrue();
        assertThat(review.reviewedAt()).isEqualTo(date);
    }

    @Test
    void toStringShowsTheIdsButNotNamesTextOrReply() {
        String text = new NewReview(3, "g-1", "Secret Name", "SECRET-TEXT", 2, "Negative", 7, "SECRET-REPLY", true,
                null).toString();

        assertThat(text).contains("businessId=3").contains("reviewId=g-1").contains("alerted=true");
        assertThat(text).doesNotContain("Secret Name").doesNotContain("SECRET-TEXT").doesNotContain("SECRET-REPLY");
    }
}
