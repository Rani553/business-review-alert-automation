package com.reviewalert.provider;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.reviewalert.review.ReviewData;

import tools.jackson.databind.JsonNode;

/** Turns the SerpApi `reviews[]` array into {@link ReviewData}. Skips reviews that cannot be used. */
final class SerpApiReviewMapper {

    private static final Logger log = LoggerFactory.getLogger(SerpApiReviewMapper.class);

    private static final String ANONYMOUS = "Anonymous";

    private SerpApiReviewMapper() {
    }

    static List<ReviewData> map(JsonNode root) {
        List<ReviewData> result = new ArrayList<>();
        JsonNode reviews = root.path("reviews");
        for (int index = 0; index < reviews.size(); index++) {
            toReview(reviews.get(index), index).ifPresent(result::add);
        }
        return result;
    }

    private static Optional<ReviewData> toReview(JsonNode node, int index) {
        String reviewId = text(node.path("review_id"));
        if (reviewId.isBlank()) {
            return skip(index, "review_id");
        }
        JsonNode rating = node.path("rating");
        if (!rating.isNumber()) {
            return skip(index, "rating");
        }
        Instant isoDate = parseDate(text(node.path("iso_date")));
        if (isoDate == null) {
            return skip(index, "iso_date");
        }
        String name = text(node.path("user").path("name"));
        return Optional.of(new ReviewData(
                reviewId,
                name.isBlank() ? ANONYMOUS : name,
                text(node.path("snippet")),
                rating.asInt(),
                isoDate));
    }

    private static Instant parseDate(String value) {
        try {
            return value.isBlank() ? null : Instant.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String text(JsonNode node) {
        return node.isString() ? node.asString() : "";
    }

    /** Logs the position and the problem only, never review text. */
    private static Optional<ReviewData> skip(int index, String field) {
        log.warn("Skipping SerpApi review at position {}: missing or invalid {}", index, field);
        return Optional.empty();
    }
}
