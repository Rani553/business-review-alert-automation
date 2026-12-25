package com.reviewalert.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class LoginAttemptLimiterTest {

    static final String EMAIL = "asha@example.com";
    static final String IP = "10.0.0.1";

    final MutableClock clock = MutableClock.startingAt("2026-12-26T10:00:00Z");
    final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

    void fail(int times) {
        for (int i = 0; i < times; i++) {
            limiter.recordFailure(EMAIL, IP);
        }
    }

    @Test
    void fourFailuresDoNotBlockAndFiveDo() {
        fail(4);
        assertThat(limiter.isBlocked(EMAIL, IP)).isFalse();

        fail(1);
        assertThat(limiter.isBlocked(EMAIL, IP)).isTrue();
    }

    @Test
    void aNewKeyIsNotBlocked() {
        assertThat(limiter.isBlocked(EMAIL, IP)).isFalse();
    }

    @Test
    void anotherEmailOrAnotherIpIsCountedSeparately() {
        fail(5);

        assertThat(limiter.isBlocked(EMAIL, IP)).isTrue();
        assertThat(limiter.isBlocked("other@example.com", IP)).isFalse();
        assertThat(limiter.isBlocked(EMAIL, "10.0.0.2")).isFalse();
    }

    @Test
    void theBlockEndsExactlyWhenTheOldestFailureLeavesTheWindow() {
        fail(5);

        clock.advance(Duration.ofMinutes(14).plusSeconds(59));
        assertThat(limiter.isBlocked(EMAIL, IP)).isTrue();

        clock.advance(Duration.ofSeconds(1));
        assertThat(limiter.isBlocked(EMAIL, IP)).isFalse();
    }

    @Test
    void theWindowSlides_failuresSpreadOverTimeLeaveOneByOne() {
        for (int minute = 0; minute < 5; minute++) {
            limiter.recordFailure(EMAIL, IP);
            clock.advance(Duration.ofMinutes(1));
        }
        assertThat(limiter.isBlocked(EMAIL, IP)).isTrue();

        // now 5 minutes in: the first failure (minute 0) leaves the window at minute 15
        clock.advance(Duration.ofMinutes(10));

        assertThat(limiter.isBlocked(EMAIL, IP)).isFalse();
        limiter.recordFailure(EMAIL, IP);
        assertThat(limiter.isBlocked(EMAIL, IP)).isTrue();
    }

    @Test
    void failuresOlderThanTheWindowDoNotCount() {
        fail(4);
        clock.advance(Duration.ofMinutes(16));

        fail(1);

        assertThat(limiter.isBlocked(EMAIL, IP)).isFalse();
    }

    @Test
    void aSuccessfulLoginClearsTheCounter() {
        fail(4);

        limiter.recordSuccess(EMAIL, IP);
        fail(4);

        assertThat(limiter.isBlocked(EMAIL, IP)).isFalse();
    }

    @Test
    void aSuccessForOneKeyDoesNotClearAnotherKey() {
        fail(5);

        limiter.recordSuccess("other@example.com", IP);

        assertThat(limiter.isBlocked(EMAIL, IP)).isTrue();
    }

    @Test
    void retryAfterIsTheTimeUntilTheOldestFailureLeavesTheWindowRoundedUp() {
        fail(5);
        clock.advance(Duration.ofMinutes(10).plusMillis(400));

        // 15 minutes minus 10 minutes 0.4 seconds is 4 minutes 59.6 seconds, rounded up to 5 minutes
        assertThat(limiter.retryAfter(EMAIL, IP)).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void retryAfterIsAtLeastOneSecondWhileBlocked() {
        fail(5);
        clock.advance(Duration.ofMinutes(15).minusMillis(10));

        assertThat(limiter.isBlocked(EMAIL, IP)).isTrue();
        assertThat(limiter.retryAfter(EMAIL, IP)).isEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void retryAfterIsZeroWhenNotBlocked() {
        fail(2);

        assertThat(limiter.retryAfter(EMAIL, IP)).isEqualTo(Duration.ZERO);
    }

    @Test
    void anUnknownAddressIsStillCounted() {
        for (int i = 0; i < 5; i++) {
            limiter.recordFailure(EMAIL, null);
        }

        assertThat(limiter.isBlocked(EMAIL, null)).isTrue();
        assertThat(limiter.isBlocked(EMAIL, IP)).isFalse();
    }

    @Test
    void expiredKeysAreRemovedSoTheMemoryDoesNotGrowForever() {
        for (int i = 0; i < 1500; i++) {
            limiter.recordFailure("user" + i + "@example.com", IP);
        }
        assertThat(limiter.trackedKeys()).isEqualTo(1500);

        clock.advance(Duration.ofMinutes(16));
        limiter.isBlocked(EMAIL, IP);

        assertThat(limiter.trackedKeys()).isLessThan(10);
    }

    @Test
    void aKeyWithoutFailuresIsNotKept() {
        limiter.recordFailure(EMAIL, IP);
        limiter.recordSuccess(EMAIL, IP);

        assertThat(limiter.trackedKeys()).isZero();
    }
}
