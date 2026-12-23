package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.reviewalert.ai.ReplySuggester;
import com.reviewalert.ai.ReviewAnalysis;
import com.reviewalert.review.ReviewData;

/**
 * Calls the real Groq API once. Never runs by default and never in CI: it only runs when
 * RUN_LIVE_TESTS=true. Needs GROQ_API_KEY in the environment; GROQ_MODEL is optional.
 *
 * <p>The review is made up. The test checks only the shape of the answer and prints only the
 * score and the length of the reply. It never prints the reply, the key or any URL.
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_TESTS", matches = "true")
class GroqLiveTest {

    private static final ReviewData MADE_UP_REVIEW = new ReviewData(
            "live-test-review", "Test Person",
            "We waited 50 minutes and the food came cold. The waiter was rude when we asked about it.",
            1, Instant.parse("2026-09-08T13:32:25Z"));

    @Test
    void returnsAScoreAndAReplyInTheExpectedShape() {
        GroqProperties properties = new GroqProperties(
                "https://api.groq.com/openai/v1", System.getenv("GROQ_MODEL"), Duration.ofSeconds(20),
                requiredEnv("GROQ_API_KEY"));
        ReplySuggester suggester = new GroqConfig().replySuggester(properties);

        ReviewAnalysis analysis = suggester.analyze("Test Cafe", MADE_UP_REVIEW);

        // Assert on numbers and booleans only: a failing AssertJ message would print the reply text.
        String reply = analysis.suggestedReply();
        boolean replyIsNonBlank = reply != null && !reply.isBlank();
        int replyLength = reply == null ? 0 : reply.length();
        assertThat(analysis.fallback()).as("fallback (see the WARN line for the reason)").isFalse();
        assertThat(analysis.severityScore()).as("severity score").isBetween(1, 10);
        assertThat(replyIsNonBlank).as("reply is not blank").isTrue();
        assertThat(replyLength).as("reply length").isLessThanOrEqualTo(600);
        System.out.println("Live Groq check: severity " + analysis.severityScore()
                + ", reply length " + replyLength);
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new AssertionError(name + " is not set");
        }
        return value;
    }
}
