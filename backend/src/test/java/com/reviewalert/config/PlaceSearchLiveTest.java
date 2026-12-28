package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import com.reviewalert.provider.PlaceResult;
import com.reviewalert.provider.PlaceSearchProvider;

/**
 * Makes one real place search on SerpApi. Never runs by default and never in CI: it only runs when
 * RUN_LIVE_TESTS=true. Needs SERPAPI_KEY and LIVE_QUERY (the text to search) in the environment.
 *
 * <p>It checks only the shape of the result and prints only the number of places. It never prints
 * titles, addresses, place ids or the key, not even when an assertion fails.
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_TESTS", matches = "true")
class PlaceSearchLiveTest {

    @Test
    void findsRealPlacesForTheGivenText() {
        SerpApiProperties properties = new SerpApiProperties(
                "https://serpapi.com", Duration.ofSeconds(20), requiredEnv("SERPAPI_KEY"));
        PlaceSearchProvider provider = new PlaceSearchConfig().placeSearchProvider(properties);

        List<PlaceResult> places = provider.search(requiredEnv("LIVE_QUERY"));

        // Assert on counts only: AssertJ would print a failing place, which contains its text.
        long withoutPlaceId = places.stream().filter(place -> place.placeId() == null || place.placeId().isBlank())
                .count();
        assertThat(places.size()).as("number of places").isBetween(1, 5);
        assertThat(withoutPlaceId).as("places without a place id").isZero();
        System.out.println("Live place search check: " + places.size() + " places");
    }

    private static String requiredEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new AssertionError(name + " is not set");
        }
        return value;
    }
}
