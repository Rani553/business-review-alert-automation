package com.reviewalert.review;

import java.util.List;

/**
 * What to do with the reviews of one check.
 *
 * @param toAlert    reviews to send as alerts, newest first
 * @param toBaseline reviews to save without alerting
 * @param firstRun   true when the business had no saved reviews yet
 */
public record FilterResult(List<ReviewData> toAlert, List<ReviewData> toBaseline, boolean firstRun) {

    public FilterResult {
        toAlert = List.copyOf(toAlert);
        toBaseline = List.copyOf(toBaseline);
    }
}
