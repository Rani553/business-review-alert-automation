package com.reviewalert.auth;

import java.util.Locale;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The body of {@code POST /api/auth/signup}. The email is trimmed and lowercased first, so the
 * validation and the database see the same value. The messages are ours and never contain the
 * submitted value.
 */
public record SignupRequest(
        @NotBlank(message = "is required") @Email(message = "must be a valid email")
        @Size(max = 254, message = "must be at most 254 characters") String email,
        @NotBlank(message = "is required") @Size(min = 8, message = "must be at least 8 characters")
        @MaxUtf8Bytes(value = 72, message = "must be at most 72 bytes") String password) {

    public SignupRequest {
        email = normalise(email);
    }

    static String normalise(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    /** Shows nothing: neither the email nor the password may end up in a log line. */
    @Override
    public String toString() {
        return "SignupRequest[]";
    }
}
