package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.reviewalert.provider.ReviewProvider;
import com.reviewalert.review.ReviewData;

/**
 * Calls the real SerpApi once. Never runs by default and never in CI: it only runs when
 * RUN_LIVE_TESTS=true. Needs SERPAPI_KEY and LIVE_PLACE_ID in the environment.
 *
 * <p>It checks only the shape of the result and prints only the number of reviews. It never
 * prints review text, names, URLs or the key, not even when an assertion fails.
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_TESTS", matches = "true")
class SerpApiLiveTest {

    @Test
    void fetchesRealReviewsForTheGivenPlace() {
        SerpApiProperties properties = new SerpApiProperties(
                "https://serpapi.com", Duration.ofSeconds(20), requiredEnv("SERPAPI_KEY"));
        ReviewProvider provider = new SerpApiConfig().reviewProvider(properties);

        List<ReviewData> reviews = provider.fetchNewestReviews(requiredEnv("LIVE_PLACE_ID"));

        // Assert on counts only: AssertJ would print a failing review, which contains its text.
        long invalid = reviews.stream()
                .filter(review -> review.reviewId().isBlank() || review.starRating() < 1 || review.starRating() > 5)
                .count();
        assertThat(reviews.size()).as("number of reviews").isGreaterThanOrEqualTo(1);
        assertThat(invalid).as("reviews with a blank id or a rating outside 1 to 5").isZero();
        System.out.println("Live SerpApi check: " + reviews.size() + " reviews");
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new AssertionError(name + " is not set");
        }
        return value;
    }
}
