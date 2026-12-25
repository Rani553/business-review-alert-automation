package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CheckResultTest {

    @Test
    void hasTheThreeStatusesFromTheSpec() {
        assertThat(CheckStatus.values())
                .containsExactly(CheckStatus.DONE, CheckStatus.SKIPPED_NO_CHAT, CheckStatus.NO_REVIEWS);
    }

    @Test
    void doneKeepsTheCounts() {
        CheckResult result = CheckResult.done(5, 1, 4);

        assertThat(result.status()).isEqualTo(CheckStatus.DONE);
        assertThat(result.fetched()).isEqualTo(5);
        assertThat(result.alerted()).isEqualTo(1);
        assertThat(result.baselineSaved()).isEqualTo(4);
    }

    @Test
    void skippedNoChatHasNoCounts() {
        assertThat(CheckResult.skippedNoChat()).isEqualTo(new CheckResult(CheckStatus.SKIPPED_NO_CHAT, 0, 0, 0));
    }

    @Test
    void noReviewsHasNoCounts() {
        assertThat(CheckResult.noReviews()).isEqualTo(new CheckResult(CheckStatus.NO_REVIEWS, 0, 0, 0));
    }
}
