package com.reviewalert.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CycleSummaryTest {

    @Test
    void keepsTheCounts() {
        CycleSummary summary = new CycleSummary(3, 2, 1, 0, 1);

        assertThat(summary.businesses()).isEqualTo(3);
        assertThat(summary.checked()).isEqualTo(2);
        assertThat(summary.alerts()).isEqualTo(1);
        assertThat(summary.skipped()).isZero();
        assertThat(summary.failed()).isEqualTo(1);
    }

    @Test
    void theLogTextHasEveryCountAndNothingElse() {
        assertThat(new CycleSummary(3, 2, 1, 0, 1).logText())
                .isEqualTo("businesses=3 checked=2 alerts=1 skipped=0 failed=1");
    }

    @Test
    void hadFailuresIsTrueOnlyWhenABusinessFailed() {
        assertThat(new CycleSummary(3, 2, 1, 0, 1).hadFailures()).isTrue();
        assertThat(new CycleSummary(3, 3, 1, 0, 0).hadFailures()).isFalse();
    }

    @Test
    void anEmptyCycleHasAllZeros() {
        assertThat(CycleSummary.empty()).isEqualTo(new CycleSummary(0, 0, 0, 0, 0));
    }
}
