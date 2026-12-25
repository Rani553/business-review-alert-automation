package com.reviewalert.auth;

/** The answer of signup and login. The text form never shows the token. */
public record TokenResponse(String token, String tokenType, long expiresIn) {

    static TokenResponse of(JwtService.IssuedToken issued) {
        return new TokenResponse(issued.value(), "Bearer", issued.expiresInSeconds());
    }

    @Override
    public String toString() {
        return "TokenResponse[expiresIn=" + expiresIn + "]";
    }
}
