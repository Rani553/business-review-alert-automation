package com.reviewalert.place;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.stereotype.Component;

import com.reviewalert.config.PlaceSearchProperties;

/**
 * Limits place searches per owner: at most {@code maxPerHour} in a sliding window of one hour.
 * Every search spends a real SerpApi search, so the check comes before the provider is called.
 * A blocked attempt is not recorded, so it does not extend the block.
 *
 * <p>The counters are in memory only: they reset when the app restarts and are per instance (only
 * one instance may run). The key is the owner id from the token, never an address.
 */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class PlaceSearchLimiter {

    static final Duration WINDOW = Duration.ofHours(1);
    private static final int CLEAN_UP_ABOVE = 1000;

    private final Clock clock;
    private final int maxPerHour;
    private final Map<Integer, ArrayDeque<Instant>> searches = new HashMap<>();

    public PlaceSearchLimiter(Clock clock, PlaceSearchProperties properties) {
        this.clock = clock;
        this.maxPerHour = properties.maxPerHour();
    }

    /**
     * Records one search for this owner.
     *
     * @throws PlaceSearchLimitException when the owner has used the whole hour's allowance
     */
    public synchronized void acquire(int ownerId) {
        Instant now = clock.instant();
        removeExpiredOwnersWhenLarge(now);
        ArrayDeque<Instant> recent = searches.computeIfAbsent(ownerId, id -> new ArrayDeque<>());
        removeExpired(recent, now);
        if (recent.size() >= maxPerHour) {
            throw new PlaceSearchLimitException(retryAfter(recent.peekFirst(), now));
        }
        recent.addLast(now);
    }

    synchronized int trackedOwners() {
        return searches.size();
    }

    private static Duration retryAfter(Instant oldest, Instant now) {
        long millis = Duration.between(now, oldest.plus(WINDOW)).toMillis();
        return Duration.ofSeconds(Math.max(1, (millis + 999) / 1000));
    }

    private static void removeExpired(ArrayDeque<Instant> recent, Instant now) {
        while (!recent.isEmpty() && !recent.peekFirst().plus(WINDOW).isAfter(now)) {
            recent.removeFirst();
        }
    }

    private void removeExpiredOwnersWhenLarge(Instant now) {
        if (searches.size() <= CLEAN_UP_ABOVE) {
            return;
        }
        for (Iterator<ArrayDeque<Instant>> it = searches.values().iterator(); it.hasNext();) {
            ArrayDeque<Instant> recent = it.next();
            removeExpired(recent, now);
            if (recent.isEmpty()) {
                it.remove();
            }
        }
    }
}
