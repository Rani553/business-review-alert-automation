package com.reviewalert.auth;

/** A login failed. The same exception, and the same answer, for an unknown email and a wrong password. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}
