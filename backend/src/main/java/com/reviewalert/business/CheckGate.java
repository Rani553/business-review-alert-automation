package com.reviewalert.business;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Keeps two checks of the same business from running at the same time: the check right after a
 * business is linked (M10) and the hourly cycle. A second check at once could send the same alert
 * twice, because Telegram is called before the review is saved. In memory only: only one instance
 * of the app may run.
 */
@Component
public class CheckGate {

    private final Set<Integer> running = ConcurrentHashMap.newKeySet();

    /** @return true when the caller may check this business now; it must call {@link #leave} afterwards */
    public boolean tryEnter(int businessId) {
        return running.add(businessId);
    }

    public void leave(int businessId) {
        running.remove(businessId);
    }
}
