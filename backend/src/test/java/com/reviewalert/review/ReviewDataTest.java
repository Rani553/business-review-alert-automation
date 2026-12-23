package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class ReviewDataTest {

    private final ReviewData review = new ReviewData(
            "review-1", "Secret Reviewer", "Secret review text", 1, Instant.parse("2026-09-08T13:32:25Z"));

    @Test
    void toStringShowsIdRatingAndDate() {
        assertThat(review.toString())
                .contains("review-1")
                .contains("starRating=1")
                .contains("2026-09-08T13:32:25Z");
    }

    @Test
    void toStringNeverShowsTheReviewerNameOrTheText() {
        assertThat(review.toString())
                .doesNotContain("Secret Reviewer")
                .doesNotContain("Secret review text");
    }

    @Test
    void equalsStillComparesAllFields() {
        ReviewData sameIdOtherText = new ReviewData(
                "review-1", "Secret Reviewer", "Different text", 1, Instant.parse("2026-09-08T13:32:25Z"));

        assertThat(review).isNotEqualTo(sameIdOtherText);
        assertThat(review).isEqualTo(new ReviewData(
                "review-1", "Secret Reviewer", "Secret review text", 1, Instant.parse("2026-09-08T13:32:25Z")));
    }
}
