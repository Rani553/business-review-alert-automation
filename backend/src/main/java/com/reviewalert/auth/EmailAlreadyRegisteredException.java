package com.reviewalert.auth;

/** Another owner already has this email. The message is fixed and has no email in it. */
public class EmailAlreadyRegisteredException extends RuntimeException {

    public EmailAlreadyRegisteredException() {
        super("Email already registered");
    }
}
