package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.reviewalert.provider.ReviewProviderException;
import com.reviewalert.review.InMemoryReviewStore;
import com.reviewalert.review.SampleReviews;

class BusinessCheckServiceTest {

    final FakeReviewProvider provider = new FakeReviewProvider();
    final InMemoryReviewStore store = new InMemoryReviewStore();
    final FakeReplySuggester suggester = new FakeReplySuggester();
    final FakeAlertSender sender = new FakeAlertSender();
    final BusinessCheckService service = new BusinessCheckService(provider, store, suggester, sender);

    void assertNothingHappened() {
        assertThat(provider.placeIdsAsked()).isEmpty();
        assertThat(suggester.reviewIdsAnalysed()).isEmpty();
        assertThat(sender.attempts()).isZero();
        assertThat(store.saveAttempts()).isZero();
    }

    // --- business without a chat id ---

    @Test
    void aBusinessWithoutAChatIdIsSkippedAndNothingIsFetchedOrSaved() {
        provider.returning(SampleReviews.mashi());

        for (String missing : new String[] {null, "", "   "}) {
            CheckResult result = service.check(Businesses.withChat(1, missing));

            assertThat(result).isEqualTo(CheckResult.skippedNoChat());
        }
        assertNothingHappened();
    }

    // --- provider ---

    @Test
    void theProviderIsAskedForThePlaceIdOfTheBusiness() {
        service.check(Businesses.withChat(7, "chat-7"));

        assertThat(provider.placeIdsAsked()).containsExactly("place-7");
    }

    @Test
    void aProviderFailureGoesUpToTheCallerAndNothingIsSaved() {
        ReviewProviderException failure = new ReviewProviderException("SerpApi returned HTTP 500");
        provider.throwing(failure);

        assertThatThrownBy(() -> service.check(Businesses.withChat(1, "chat-1"))).isSameAs(failure);

        assertThat(suggester.reviewIdsAnalysed()).isEmpty();
        assertThat(sender.attempts()).isZero();
        assertThat(store.saveAttempts()).isZero();
    }

    @Test
    void anEmptyProviderListGivesNoReviewsAndSavesNothing() {
        provider.returning(List.of());

        CheckResult result = service.check(Businesses.withChat(1, "chat-1"));

        assertThat(result).isEqualTo(CheckResult.noReviews());
        assertThat(suggester.reviewIdsAnalysed()).isEmpty();
        assertThat(sender.attempts()).isZero();
        assertThat(store.saveAttempts()).isZero();
    }
}
