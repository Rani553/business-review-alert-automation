package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class FilterResultTest {

    private static ReviewData review(String id) {
        return new ReviewData(id, "name", "text", 1, Instant.parse("2026-09-08T13:32:25Z"));
    }

    @Test
    void keepsTheGivenValues() {
        FilterResult result = new FilterResult(List.of(review("a")), List.of(review("b")), true);

        assertThat(result.toAlert()).extracting(ReviewData::reviewId).containsExactly("a");
        assertThat(result.toBaseline()).extracting(ReviewData::reviewId).containsExactly("b");
        assertThat(result.firstRun()).isTrue();
    }

    @Test
    void copiesTheListsSoLaterChangesDoNotShowThrough() {
        List<ReviewData> alerts = new ArrayList<>(List.of(review("a")));
        List<ReviewData> baseline = new ArrayList<>(List.of(review("b")));

        FilterResult result = new FilterResult(alerts, baseline, false);
        alerts.add(review("x"));
        baseline.clear();

        assertThat(result.toAlert()).hasSize(1);
        assertThat(result.toBaseline()).hasSize(1);
    }

    @Test
    void theListsCannotBeChanged() {
        FilterResult result = new FilterResult(
                new ArrayList<>(List.of(review("a"))), new ArrayList<>(List.of(review("b"))), false);

        assertThatThrownBy(() -> result.toAlert().add(review("x"))).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> result.toBaseline().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void nullListsAreRejected() {
        assertThatThrownBy(() -> new FilterResult(null, List.of(), false)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new FilterResult(List.of(), null, false)).isInstanceOf(NullPointerException.class);
    }
}
