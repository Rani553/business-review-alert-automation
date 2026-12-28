package com.reviewalert.telegram;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * At most {@code limit} messages per chat in a sliding minute. It keeps a stranger from using the
 * bot to flood a chat or to try tokens quickly. In memory only, so it resets on restart.
 */
final class ChatThrottle {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final int CLEAN_UP_ABOVE = 1000;

    private final Clock clock;
    private final int limit;
    private final Map<String, ArrayDeque<Instant>> messages = new HashMap<>();

    ChatThrottle(Clock clock, int limit) {
        this.clock = clock;
        this.limit = limit;
    }

    /** @return false when this chat has used up its minute (the message is not counted then) */
    synchronized boolean tryAcquire(String chatId) {
        Instant now = clock.instant();
        removeExpiredChatsWhenLarge(now);
        ArrayDeque<Instant> recent = messages.computeIfAbsent(chatId, id -> new ArrayDeque<>());
        removeExpired(recent, now);
        if (recent.size() >= limit) {
            return false;
        }
        recent.addLast(now);
        return true;
    }

    synchronized int trackedChats() {
        return messages.size();
    }

    private static void removeExpired(ArrayDeque<Instant> recent, Instant now) {
        while (!recent.isEmpty() && !recent.peekFirst().plus(WINDOW).isAfter(now)) {
            recent.removeFirst();
        }
    }

    private void removeExpiredChatsWhenLarge(Instant now) {
        if (messages.size() <= CLEAN_UP_ABOVE) {
            return;
        }
        for (Iterator<ArrayDeque<Instant>> it = messages.values().iterator(); it.hasNext();) {
            ArrayDeque<Instant> recent = it.next();
            removeExpired(recent, now);
            if (recent.isEmpty()) {
                it.remove();
            }
        }
    }
}
