package com.reviewalert.auth;

import java.time.Duration;

/** Too many failed logins for this email and address. The attempt was refused without checking the password. */
public class LoginBlockedException extends RuntimeException {

    private final Duration retryAfter;

    public LoginBlockedException(Duration retryAfter) {
        super("Too many failed logins. Try again later.");
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
