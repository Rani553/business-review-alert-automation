package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

/** The fake must follow the contract, and fail on demand. */
class InMemoryReviewStoreTest extends ReviewStoreContract {

    private final InMemoryReviewStore store = new InMemoryReviewStore();

    @Override
    ReviewStore store() {
        return store;
    }

    @Override
    int firstBusinessId() {
        return 1;
    }

    @Override
    int secondBusinessId() {
        return 2;
    }

    @Override
    boolean alertedFlagOf(int businessId, String reviewId) {
        return store.row(businessId, reviewId).alerted();
    }

    @Test
    void failNextSavesFailsTheGivenNumberOfTimesAndThenWorks() {
        store.failNextSaves(2);

        assertThatThrownBy(() -> store.saveIfAbsent(review(1, "a", true))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> store.saveIfAbsent(review(1, "a", true))).isInstanceOf(IllegalStateException.class);
        assertThat(store.saveIfAbsent(review(1, "a", true))).isTrue();
        assertThat(store.saveAttempts()).isEqualTo(3);
        assertThat(store.rows()).hasSize(1);
    }

    @Test
    void aFailedSaveStoresNothing() {
        store.failNextSaves(1);

        assertThatThrownBy(() -> store.saveIfAbsent(review(1, "a", true))).isInstanceOf(IllegalStateException.class);

        assertThat(store.rows()).isEmpty();
    }

    @Test
    void failSavesWhenFailsOnlyTheMatchingReviews() {
        store.failSavesWhen(review -> review.reviewId().equals("bad"));

        assertThat(store.saveIfAbsent(review(1, "good", true))).isTrue();
        assertThatThrownBy(() -> store.saveIfAbsent(review(1, "bad", true))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> store.saveIfAbsent(review(1, "bad", true))).isInstanceOf(IllegalStateException.class);
        assertThat(store.rows()).extracting(NewReview::reviewId).containsExactly("good");
    }

    @Test
    void theFailureMessageQuotesTheReviewTextLikeARealDatabaseCanDo() {
        store.failNextSaves(1);

        assertThatThrownBy(() -> store.saveIfAbsent(review(1, "a", true))).hasMessageContaining("Cold food");
    }
}
