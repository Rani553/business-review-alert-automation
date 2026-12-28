package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.reviewalert.auth.MutableClock;

class ChatThrottleTest {

    private final MutableClock clock = MutableClock.startingAt("2026-12-29T10:00:00Z");

    @Test
    void theLimitIsPerChatAndPerSlidingMinute() {
        ChatThrottle throttle = new ChatThrottle(clock, 2);

        assertThat(throttle.tryAcquire("a")).isTrue();
        clock.advance(Duration.ofSeconds(30));
        assertThat(throttle.tryAcquire("a")).isTrue();
        assertThat(throttle.tryAcquire("a")).isFalse();
        assertThat(throttle.tryAcquire("b")).isTrue();

        clock.advance(Duration.ofSeconds(31));
        assertThat(throttle.tryAcquire("a")).isTrue();
        assertThat(throttle.tryAcquire("a")).isFalse();
    }

    @Test
    void aRefusedMessageIsNotCounted() {
        ChatThrottle throttle = new ChatThrottle(clock, 1);
        throttle.tryAcquire("a");
        for (int i = 0; i < 20; i++) {
            clock.advance(Duration.ofSeconds(2));
            assertThat(throttle.tryAcquire("a")).isFalse();
        }

        clock.advance(Duration.ofSeconds(30));

        assertThat(throttle.tryAcquire("a")).isTrue();
    }

    @Test
    void chatsThatWentQuietAreForgottenWhenTheMapGetsLarge() {
        ChatThrottle throttle = new ChatThrottle(clock, 10);
        for (int i = 0; i < 1100; i++) {
            throttle.tryAcquire("chat" + i);
        }
        clock.advance(Duration.ofMinutes(5));

        throttle.tryAcquire("new");

        assertThat(throttle.trackedChats()).isLessThan(10);
    }
}
