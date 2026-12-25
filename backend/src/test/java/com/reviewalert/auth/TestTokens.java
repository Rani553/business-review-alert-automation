package com.reviewalert.auth;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;

/** Builds tokens the way an attacker or an old client might, for the security tests. */
final class TestTokens {

    private TestTokens() {
    }

    static String signed(JWSAlgorithm algorithm, String secret, String subject, Instant issuedAt, Instant expiresAt) {
        try {
            SignedJWT jwt = new SignedJWT(new JWSHeader(algorithm), claims(subject, issuedAt, expiresAt));
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A correctly signed token that leaves out the subject or the expiry. */
    static String signedWithout(String secret, boolean withSubject, boolean withExpiry, Instant issuedAt) {
        try {
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder().issueTime(Date.from(issuedAt));
            if (withSubject) {
                claims.subject("7");
            }
            if (withExpiry) {
                claims.expirationTime(Date.from(issuedAt.plusSeconds(3600)));
            }
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims.build());
            jwt.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A token that claims to need no signature at all. */
    static String unsigned(String subject, Instant issuedAt, Instant expiresAt) {
        return new PlainJWT(claims(subject, issuedAt, expiresAt)).serialize();
    }

    /** Changes one character inside the signature part. */
    static String tampered(String token) {
        int last = token.length() - 1;
        char replacement = token.charAt(last) == 'A' ? 'B' : 'A';
        return token.substring(0, last) + replacement;
    }

    private static JWTClaimsSet claims(String subject, Instant issuedAt, Instant expiresAt) {
        return new JWTClaimsSet.Builder().subject(subject).issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(expiresAt)).build();
    }
}
