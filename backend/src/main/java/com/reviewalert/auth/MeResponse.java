package com.reviewalert.auth;

/** The owner that is logged in. Nothing else about the account is ever returned. */
public record MeResponse(int id, String email) {
}
