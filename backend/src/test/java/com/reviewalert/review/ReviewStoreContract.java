package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/**
 * What every {@link ReviewStore} must do. It runs against the real database store and against the
 * in-memory fake, so the fake cannot drift from the SQL.
 */
abstract class ReviewStoreContract {

    abstract ReviewStore store();

    abstract int firstBusinessId();

    abstract int secondBusinessId();

    abstract boolean alertedFlagOf(int businessId, String reviewId);

    NewReview review(int businessId, String reviewId, boolean alerted) {
        return new NewReview(businessId, reviewId, "Asha", "Cold food", 1, "Negative", alerted ? 8 : null,
                alerted ? "Sorry." : null, alerted, Instant.parse("2026-09-08T13:32:25Z"));
    }

    @Test
    void aNewReviewIsSavedAndItsIdIsListed() {
        assertThat(store().saveIfAbsent(review(firstBusinessId(), "g-1", true))).isTrue();

        assertThat(store().savedReviewIds(firstBusinessId())).containsExactly("g-1");
    }

    @Test
    void aBusinessWithoutReviewsHasNoSavedIds() {
        assertThat(store().savedReviewIds(firstBusinessId())).isEmpty();
    }

    @Test
    void theSameReviewOfTheSameBusinessIsNotSavedTwice() {
        assertThat(store().saveIfAbsent(review(firstBusinessId(), "g-1", true))).isTrue();

        assertThat(store().saveIfAbsent(review(firstBusinessId(), "g-1", true))).isFalse();
        assertThat(store().savedReviewIds(firstBusinessId())).hasSize(1);
    }

    @Test
    void aSecondSaveDoesNotChangeTheFirstRow() {
        store().saveIfAbsent(review(firstBusinessId(), "g-1", true));

        store().saveIfAbsent(review(firstBusinessId(), "g-1", false));

        assertThat(alertedFlagOf(firstBusinessId(), "g-1")).isTrue();
    }

    @Test
    void theSameReviewIdIsAllowedForTwoBusinesses() {
        assertThat(store().saveIfAbsent(review(firstBusinessId(), "shared", true))).isTrue();
        assertThat(store().saveIfAbsent(review(secondBusinessId(), "shared", false))).isTrue();

        assertThat(store().savedReviewIds(firstBusinessId())).containsExactly("shared");
        assertThat(store().savedReviewIds(secondBusinessId())).containsExactly("shared");
    }

    @Test
    void savedIdsAreListedPerBusinessOnly() {
        store().saveIfAbsent(review(firstBusinessId(), "a", true));
        store().saveIfAbsent(review(firstBusinessId(), "b", false));
        store().saveIfAbsent(review(secondBusinessId(), "c", false));

        assertThat(store().savedReviewIds(firstBusinessId())).containsExactlyInAnyOrder("a", "b");
        assertThat(store().savedReviewIds(secondBusinessId())).containsExactly("c");
    }

    @Test
    void aMissingReviewTextIsAnErrorAndNothingIsSaved() {
        NewReview withoutText = new NewReview(firstBusinessId(), "g-null", "Asha", null, 1, "Negative", null, null,
                false, null);

        assertThatThrownBy(() -> store().saveIfAbsent(withoutText)).isInstanceOf(RuntimeException.class);
        assertThat(store().savedReviewIds(firstBusinessId())).isEmpty();
    }

    @Test
    void optionalFieldsMayBeNull() {
        NewReview baseline = new NewReview(firstBusinessId(), "g-opt", null, "", 4, "Positive", null, null, false, null);

        assertThat(store().saveIfAbsent(baseline)).isTrue();
    }
}
