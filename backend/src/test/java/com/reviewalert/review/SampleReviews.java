package com.reviewalert.review;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The real reviews from the SerpApi samples in test resources (copies of reference/), as
 * {@link ReviewData}, in the order SerpApi returned them (newest first). Built straight from the
 * JSON so the filter tests do not depend on the provider code.
 */
public final class SampleReviews {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private SampleReviews() {
    }

    public static List<ReviewData> mashi() {
        return load("serpapi-sample-mashi-biryani.json");
    }

    public static List<ReviewData> tunday() {
        return load("serpapi-sample-tunday-kababi.json");
    }

    public static ReviewData byName(List<ReviewData> reviews, String reviewerName) {
        return reviews.stream()
                .filter(review -> review.reviewerName().equals(reviewerName))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("No sample review by " + reviewerName));
    }

    private static List<ReviewData> load(String fileName) {
        try (InputStream in = SampleReviews.class.getClassLoader().getResourceAsStream(fileName)) {
            if (in == null) {
                throw new IllegalStateException("Missing test resource " + fileName);
            }
            JsonNode root = MAPPER.readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            JsonNode response = root.isArray() ? root.get(0) : root;
            List<ReviewData> reviews = new ArrayList<>();
            for (JsonNode node : response.path("reviews")) {
                reviews.add(new ReviewData(
                        node.path("review_id").asString(),
                        node.path("user").path("name").asString(),
                        node.path("snippet").asString(""),
                        node.path("rating").asInt(),
                        Instant.parse(node.path("iso_date").asString())));
            }
            return List.copyOf(reviews);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
