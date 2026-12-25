package com.reviewalert.auth;

import java.time.Instant;

/** An owner as the rest of the app sees it. The text form never shows the password hash. */
public record OwnerAccount(int id, String email, String passwordHash, Instant createdAt) {

    @Override
    public String toString() {
        return "OwnerAccount[id=" + id + "]";
    }
}
