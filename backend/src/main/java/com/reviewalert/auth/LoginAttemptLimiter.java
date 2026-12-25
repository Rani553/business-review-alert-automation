package com.reviewalert.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * Limits failed logins: 5 failures per email and IP address in a sliding window of 15 minutes. The
 * next attempt after that is blocked until the oldest failure leaves the window. A successful login
 * clears the counter of that email and address.
 *
 * <p>The counters are in memory only, so they reset when the app restarts, and they are per
 * instance (only one instance may run). Behind a proxy the address is the proxy's unless the
 * deployment passes the real one on: settle that at M15.
 */
@Component
public class LoginAttemptLimiter {

    static final int MAX_FAILURES = 5;
    static final Duration WINDOW = Duration.ofMinutes(15);
    private static final int CLEAN_UP_ABOVE = 1000;

    private final Clock clock;
    private final Map<String, ArrayDeque<Instant>> failures = new HashMap<>();

    public LoginAttemptLimiter(Clock clock) {
        this.clock = clock;
    }

    public synchronized boolean isBlocked(String email, String ip) {
        Instant now = clock.instant();
        removeExpiredKeysWhenLarge(now);
        return recentFailures(key(email, ip), now).size() >= MAX_FAILURES;
    }

    public synchronized void recordFailure(String email, String ip) {
        Instant now = clock.instant();
        removeExpiredKeysWhenLarge(now);
        String key = key(email, ip);
        recentFailures(key, now);
        failures.computeIfAbsent(key, k -> new ArrayDeque<>()).addLast(now);
    }

    public synchronized void recordSuccess(String email, String ip) {
        failures.remove(key(email, ip));
    }

    /** How long until the next attempt is allowed, rounded up to whole seconds, at least one. Zero when not blocked. */
    public synchronized Duration retryAfter(String email, String ip) {
        Instant now = clock.instant();
        ArrayDeque<Instant> recent = recentFailures(key(email, ip), now);
        if (recent.size() < MAX_FAILURES) {
            return Duration.ZERO;
        }
        List<Instant> oldestFirst = new ArrayList<>(recent);
        Instant allowedAgain = oldestFirst.get(oldestFirst.size() - MAX_FAILURES).plus(WINDOW);
        long millis = Duration.between(now, allowedAgain).toMillis();
        return Duration.ofSeconds(Math.max(1, (millis + 999) / 1000));
    }

    synchronized int trackedKeys() {
        return failures.size();
    }

    /** The failures of this key that are still inside the window. A key with none is dropped. */
    private ArrayDeque<Instant> recentFailures(String key, Instant now) {
        ArrayDeque<Instant> recent = failures.get(key);
        if (recent == null) {
            return new ArrayDeque<>();
        }
        while (!recent.isEmpty() && !recent.peekFirst().plus(WINDOW).isAfter(now)) {
            recent.removeFirst();
        }
        if (recent.isEmpty()) {
            failures.remove(key);
        }
        return recent;
    }

    private void removeExpiredKeysWhenLarge(Instant now) {
        if (failures.size() <= CLEAN_UP_ABOVE) {
            return;
        }
        for (Iterator<Map.Entry<String, ArrayDeque<Instant>>> it = failures.entrySet().iterator(); it.hasNext();) {
            ArrayDeque<Instant> recent = it.next().getValue();
            while (!recent.isEmpty() && !recent.peekFirst().plus(WINDOW).isAfter(now)) {
                recent.removeFirst();
            }
            if (recent.isEmpty()) {
                it.remove();
            }
        }
    }

    private static String key(String email, String ip) {
        return email + '\u0000' + (ip == null ? "unknown" : ip);
    }
}
