package com.reviewalert.place;

import java.time.Duration;

/** The owner used up the place searches of this hour. */
public class PlaceSearchLimitException extends RuntimeException {

    private final Duration retryAfter;

    public PlaceSearchLimitException(Duration retryAfter) {
        super("Too many place searches. Try again later.");
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
