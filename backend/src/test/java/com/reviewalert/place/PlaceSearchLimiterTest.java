package com.reviewalert.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.reviewalert.auth.MutableClock;
import com.reviewalert.config.PlaceSearchProperties;

class PlaceSearchLimiterTest {

    private MutableClock clock;
    private PlaceSearchLimiter limiter;

    @BeforeEach
    void setUp() {
        clock = MutableClock.startingAt("2026-12-28T10:00:00Z");
        limiter = new PlaceSearchLimiter(clock, new PlaceSearchProperties(10));
    }

    private void useUp(int owner, int times) {
        for (int i = 0; i < times; i++) {
            limiter.acquire(owner);
        }
    }

    @Test
    void tenSearchesAreAllowedAndTheEleventhIsNot() {
        assertThatCode(() -> useUp(1, 10)).doesNotThrowAnyException();

        assertThatThrownBy(() -> limiter.acquire(1)).isInstanceOf(PlaceSearchLimitException.class);
    }

    @Test
    void theLimitComesFromTheSettings() {
        PlaceSearchLimiter two = new PlaceSearchLimiter(clock, new PlaceSearchProperties(2));

        two.acquire(1);
        two.acquire(1);

        assertThatThrownBy(() -> two.acquire(1)).isInstanceOf(PlaceSearchLimitException.class);
    }

    @Test
    void ownersAreCountedSeparately() {
        useUp(1, 10);

        assertThatCode(() -> limiter.acquire(2)).doesNotThrowAnyException();
    }

    @Test
    void aBlockedAttemptDoesNotExtendTheBlock() {
        useUp(1, 10);
        clock.advance(Duration.ofMinutes(30));
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> limiter.acquire(1)).isInstanceOf(PlaceSearchLimitException.class);
        }

        clock.advance(Duration.ofMinutes(30));

        assertThatCode(() -> limiter.acquire(1)).doesNotThrowAnyException();
    }

    @Test
    void retryAfterIsTheTimeUntilTheOldestSearchLeavesTheWindow() {
        limiter.acquire(1);
        clock.advance(Duration.ofMinutes(10));
        useUp(1, 9);
        clock.advance(Duration.ofMinutes(20));

        assertThatThrownBy(() -> limiter.acquire(1)).isInstanceOfSatisfying(PlaceSearchLimitException.class,
                e -> assertThat(e.getRetryAfter()).isEqualTo(Duration.ofMinutes(30)));
    }

    @Test
    void retryAfterIsRoundedUpToWholeSecondsAndIsAtLeastOne() {
        useUp(1, 10);
        clock.advance(Duration.ofMinutes(60).minusMillis(1));

        assertThatThrownBy(() -> limiter.acquire(1)).isInstanceOfSatisfying(PlaceSearchLimitException.class,
                e -> assertThat(e.getRetryAfter()).isEqualTo(Duration.ofSeconds(1)));
    }

    @Test
    void searchesLeaveTheWindowAfterAnHour() {
        useUp(1, 10);
        clock.advance(Duration.ofHours(1));

        assertThatCode(() -> useUp(1, 10)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limiter.acquire(1)).isInstanceOf(PlaceSearchLimitException.class);
    }

    @Test
    void expiredOwnersAreForgottenWhenTheMapGetsLarge() {
        for (int owner = 0; owner < 1100; owner++) {
            limiter.acquire(owner);
        }
        clock.advance(Duration.ofHours(2));

        limiter.acquire(5000);

        assertThat(limiter.trackedOwners()).isLessThan(10);
    }

    @Test
    void aLimitBelowOneIsRefused() {
        assertThatThrownBy(() -> new PlaceSearchProperties(0)).isInstanceOf(IllegalArgumentException.class);
    }
}
