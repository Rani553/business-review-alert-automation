package com.reviewalert.ai;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.reviewalert.review.ReviewData;

class ReplySuggesterTest {

    @Test
    void aTestFakeCanStandInForTheRealSuggester() {
        ReplySuggester fake = (businessName, review) -> new ReviewAnalysis(6, businessName + " " + review.reviewId(), false);
        ReviewData review = new ReviewData("r1", "name", "text", 2, Instant.parse("2026-09-08T13:32:25Z"));

        ReviewAnalysis analysis = fake.analyze("Cafe", review);

        assertThat(analysis.suggestedReply()).isEqualTo("Cafe r1");
    }
}
