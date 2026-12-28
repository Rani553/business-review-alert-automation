package com.reviewalert.telegram;

import java.time.Instant;

/**
 * A freshly made connect link, as the owner sees it once. It carries the raw token inside the
 * deep link, so {@code toString} shows nothing of it.
 */
public record CreatedLink(String deepLink, Instant expiresAt) {

    @Override
    public String toString() {
        return "CreatedLink[expiresAt=" + expiresAt + "]";
    }
}
