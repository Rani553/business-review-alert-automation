package com.reviewalert.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * The body of {@code POST /api/auth/login}. Only presence is checked: a wrong or oddly formed email
 * or password must give the same 401 as any other failed login, with no hint.
 */
public record LoginRequest(
        @NotBlank(message = "is required") String email,
        @NotBlank(message = "is required") String password) {

    public LoginRequest {
        email = SignupRequest.normalise(email);
    }

    /** Shows nothing: neither the email nor the password may end up in a log line. */
    @Override
    public String toString() {
        return "LoginRequest[]";
    }
}
