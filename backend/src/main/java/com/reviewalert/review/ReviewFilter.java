package com.reviewalert.review;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Decides which fetched reviews alert and which are only saved as baseline.
 *
 * <p>Pure logic: no Spring, no database, no clock and no logging. It compares the star rating
 * directly instead of using {@link Sentiment}, so an odd rating from the API can never throw here.
 */
public final class ReviewFilter {

    private static final int HIGHEST_NEGATIVE_RATING = 3;

    private static final Comparator<ReviewData> NEWEST_FIRST =
            Comparator.comparing(ReviewData::isoDate).reversed();

    /**
     * @param fetched            reviews from the provider; a review id seen twice counts once (the first)
     * @param savedReviewIds     review ids already saved for this business; empty means a first run
     * @param businessSignupTime only used on a repeat run
     */
    public FilterResult apply(List<ReviewData> fetched, Set<String> savedReviewIds, Instant businessSignupTime) {
        Objects.requireNonNull(fetched, "fetched");
        Objects.requireNonNull(savedReviewIds, "savedReviewIds");
        List<ReviewData> reviews = withoutDuplicateIds(fetched);
        if (savedReviewIds.isEmpty()) {
            return firstRun(reviews);
        }
        Objects.requireNonNull(businessSignupTime, "businessSignupTime is needed on a repeat run");
        return repeatRun(reviews, savedReviewIds, businessSignupTime);
    }

    /** Alerts only the single newest negative review; everything else becomes baseline. */
    private FilterResult firstRun(List<ReviewData> reviews) {
        ReviewData newestNegative = reviews.stream()
                .filter(ReviewFilter::isNegative)
                // strictly newer wins, so a tie keeps the one that came first
                .reduce((best, next) -> next.isoDate().isAfter(best.isoDate()) ? next : best)
                .orElse(null);
        List<ReviewData> toAlert = newestNegative == null ? List.of() : List.of(newestNegative);
        List<ReviewData> toBaseline = reviews.stream().filter(review -> review != newestNegative).toList();
        return new FilterResult(toAlert, toBaseline, true);
    }

    /** Alerts new negative reviews dated on or after signup; other new reviews become baseline. */
    private FilterResult repeatRun(List<ReviewData> reviews, Set<String> saved, Instant signupTime) {
        Map<Boolean, List<ReviewData>> split = reviews.stream()
                .filter(review -> !saved.contains(review.reviewId()))
                .collect(Collectors.partitioningBy(review -> isNegative(review) && !review.isoDate().isBefore(signupTime)));
        List<ReviewData> toAlert = split.get(true).stream().sorted(NEWEST_FIRST).toList();
        return new FilterResult(toAlert, split.get(false), false);
    }

    private static boolean isNegative(ReviewData review) {
        return review.starRating() <= HIGHEST_NEGATIVE_RATING;
    }

    private static List<ReviewData> withoutDuplicateIds(List<ReviewData> reviews) {
        Set<String> seen = new HashSet<>();
        List<ReviewData> unique = new ArrayList<>();
        for (ReviewData review : reviews) {
            if (seen.add(review.reviewId())) {
                unique.add(review);
            }
        }
        return unique;
    }
}
