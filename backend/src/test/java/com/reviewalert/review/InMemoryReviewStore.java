package com.reviewalert.review;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * A fake {@link ReviewStore} for the service tests. It enforces the same unique rule as the
 * database ((business id, review id) once) and the same NOT NULL on the review text, and it can be
 * told to fail, so the save-retry tests are real. The failure message quotes the review text on
 * purpose, like a real database error can, so the log tests prove that it is never logged.
 */
public final class InMemoryReviewStore implements ReviewStore {

    private final Map<String, NewReview> rows = new LinkedHashMap<>();
    private int failuresLeft;
    private Predicate<NewReview> failWhen = review -> false;
    private int saveAttempts;

    /** The next {@code count} calls of {@link #saveIfAbsent} throw, then saving works again. */
    public void failNextSaves(int count) {
        failuresLeft = count;
    }

    /** Every save of a review that matches throws, until this is called again. */
    public void failSavesWhen(Predicate<NewReview> matches) {
        failWhen = matches;
    }

    @Override
    public Set<String> savedReviewIds(int businessId) {
        return rowsOf(businessId).stream().map(NewReview::reviewId).collect(Collectors.toSet());
    }

    @Override
    public boolean saveIfAbsent(NewReview review) {
        saveAttempts++;
        if (failuresLeft > 0 || failWhen.test(review)) {
            failuresLeft = Math.max(0, failuresLeft - 1);
            throw new IllegalStateException("simulated database failure for text: " + review.reviewText());
        }
        if (review.reviewText() == null) {
            throw new IllegalArgumentException("null value in column review_text");
        }
        return rows.putIfAbsent(key(review.businessId(), review.reviewId()), review) == null;
    }

    public List<NewReview> rows() {
        return new ArrayList<>(rows.values());
    }

    public List<NewReview> rowsOf(int businessId) {
        return rows.values().stream().filter(row -> row.businessId() == businessId).toList();
    }

    public NewReview row(int businessId, String reviewId) {
        return rows.get(key(businessId, reviewId));
    }

    public int saveAttempts() {
        return saveAttempts;
    }

    private static String key(int businessId, String reviewId) {
        return businessId + "/" + reviewId;
    }
}
