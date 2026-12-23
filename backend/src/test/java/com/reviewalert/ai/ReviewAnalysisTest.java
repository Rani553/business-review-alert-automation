package com.reviewalert.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ReviewAnalysisTest {

    @Test
    void keepsTheGivenValues() {
        ReviewAnalysis analysis = new ReviewAnalysis(8, "Sorry to hear that.", false);

        assertThat(analysis.severityScore()).isEqualTo(8);
        assertThat(analysis.suggestedReply()).isEqualTo("Sorry to hear that.");
        assertThat(analysis.fallback()).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"1,9", "2,7", "3,5", "4,1", "5,1"})
    void fallbackSeverityComesFromTheStars(int stars, int expectedSeverity) {
        ReviewAnalysis analysis = ReviewAnalysis.fallbackFor(stars);

        assertThat(analysis.severityScore()).isEqualTo(expectedSeverity);
        assertThat(analysis.suggestedReply()).isNull();
        assertThat(analysis.fallback()).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"0,9", "-3,9", "6,1", "100,1"})
    void fallbackDoesNotThrowForOddRatings(int stars, int expectedSeverity) {
        ReviewAnalysis analysis = ReviewAnalysis.fallbackFor(stars);

        assertThat(analysis.severityScore()).isEqualTo(expectedSeverity);
        assertThat(analysis.suggestedReply()).isNull();
        assertThat(analysis.fallback()).isTrue();
    }
}
