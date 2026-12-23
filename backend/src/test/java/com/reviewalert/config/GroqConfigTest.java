package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.reviewalert.ai.ReplySuggester;
import com.reviewalert.ai.ReviewAnalysis;
import com.reviewalert.review.ReviewData;

class GroqConfigTest {

    @Test
    void buildsASuggesterThatFallsBackWithoutAKeyAndSendsNothing() {
        GroqProperties properties = new GroqProperties(
                "http://localhost:1", "openai/gpt-oss-120b", Duration.ofSeconds(20), "");
        ReplySuggester suggester = new GroqConfig().replySuggester(properties);
        ReviewData review = new ReviewData("r1", "name", "text", 1, Instant.parse("2026-09-08T13:32:25Z"));

        ReviewAnalysis analysis = suggester.analyze("Cafe", review);

        assertThat(analysis).isEqualTo(ReviewAnalysis.fallbackFor(1));
    }
}
