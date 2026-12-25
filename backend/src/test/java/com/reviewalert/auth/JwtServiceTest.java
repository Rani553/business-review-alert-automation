package com.reviewalert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtException;

import com.nimbusds.jose.JWSAlgorithm;
import com.reviewalert.config.JwtConfig;
import com.reviewalert.config.JwtProperties;

class JwtServiceTest {

    static final String SECRET = "unit-test-secret-0123456789-abcdefghij-0123456789-abcdefghij-xyz";
    static final Instant START = Instant.parse("2026-12-26T10:00:00Z");

    final MutableClock clock = new MutableClock(START);
    final JwtProperties properties = new JwtProperties(SECRET, Duration.ofHours(24));
    final JwtConfig config = new JwtConfig();
    final SecretKey key = config.jwtSecretKey(properties);
    final JwtEncoder encoder = config.jwtEncoder(key);
    final JwtDecoder decoder = config.jwtDecoder(key, clock);
    final JwtService service = new JwtService(encoder, clock, properties);

    // --- what a token holds ---

    @Test
    void aTokenHasTheOwnerIdAsSubjectAndExpiresAfter24Hours() {
        JwtService.IssuedToken issued = service.issue(7);

        Jwt jwt = decoder.decode(issued.value());

        assertThat(jwt.getSubject()).isEqualTo("7");
        assertThat(jwt.getIssuedAt()).isEqualTo(START);
        assertThat(jwt.getExpiresAt()).isEqualTo(START.plus(Duration.ofHours(24)));
        assertThat(issued.expiresInSeconds()).isEqualTo(86_400);
    }

    @Test
    void theTokenIsSignedWithHs256() {
        Jwt jwt = decoder.decode(service.issue(7).value());

        assertThat(jwt.getHeaders().get("alg")).isEqualTo("HS256");
    }

    @Test
    void theIssueTimeComesFromTheClock() {
        clock.advance(Duration.ofHours(3));

        Jwt jwt = decoder.decode(service.issue(1).value());

        assertThat(jwt.getIssuedAt()).isEqualTo(START.plus(Duration.ofHours(3)));
    }

    @Test
    void theExpiryComesFromTheSettingAndNotFromAConstant() {
        JwtService shortLived = new JwtService(encoder, clock, new JwtProperties(SECRET, Duration.ofMinutes(5)));

        Jwt jwt = decoder.decode(shortLived.issue(1).value());

        assertThat(jwt.getExpiresAt()).isEqualTo(START.plus(Duration.ofMinutes(5)));
        assertThat(shortLived.issue(1).expiresInSeconds()).isEqualTo(300);
    }

    // --- checking a token ---

    @Test
    void aTokenIsValidUntilItsExpiryAndNotAfter() {
        String token = service.issue(7).value();

        clock.advance(Duration.ofHours(23).plusMinutes(59).plusSeconds(59));
        assertThat(decoder.decode(token).getSubject()).isEqualTo("7");

        clock.advance(Duration.ofSeconds(2));
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void aTamperedTokenIsRejected() {
        String token = TestTokens.tampered(service.issue(7).value());

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void aTokenSignedWithAnotherSecretIsRejected() {
        String token = TestTokens.signed(JWSAlgorithm.HS256, "another-secret-0123456789-abcdefghijklmn", "7",
                START, START.plus(Duration.ofHours(1)));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void aTokenSignedWithAnotherAlgorithmIsRejectedEvenWithTheRightSecret() {
        String token = TestTokens.signed(JWSAlgorithm.HS512, SECRET, "7", START, START.plus(Duration.ofHours(1)));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void aTokenWithoutASignatureIsRejected() {
        String token = TestTokens.unsigned("7", START, START.plus(Duration.ofHours(1)));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void aSignedTokenWithoutAnExpiryIsRejectedBecauseItWouldNeverEnd() {
        String token = TestTokens.signedWithout(SECRET, true, false, START);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void aSignedTokenWithoutASubjectIsRejected() {
        String token = TestTokens.signedWithout(SECRET, false, true, START);

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void aSignedTokenWithABlankSubjectIsRejected() {
        for (String blank : new String[] {"", "   "}) {
            String token = TestTokens.signed(JWSAlgorithm.HS256, SECRET, blank, START, START.plus(Duration.ofHours(1)));

            assertThatThrownBy(() -> decoder.decode(token)).as("subject '" + blank + "'")
                    .isInstanceOf(JwtException.class);
        }
    }

    @Test
    void aSignedTokenWithBothIsAccepted() {
        String token = TestTokens.signedWithout(SECRET, true, true, START);

        assertThat(decoder.decode(token).getSubject()).isEqualTo("7");
    }

    @Test
    void garbageIsRejected() {
        for (String garbage : new String[] {"", "abc", "a.b.c", "a.b", "....", "eyJhbGciOiJIUzI1NiJ9.e30."}) {
            assertThatThrownBy(() -> decoder.decode(garbage)).as(garbage).isInstanceOf(JwtException.class);
        }
    }

    @Test
    void thereIsNoClockSkewForExpiry() {
        String token = TestTokens.signed(JWSAlgorithm.HS256, SECRET, "7", START.minus(Duration.ofHours(1)),
                START.minusSeconds(1));

        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    // --- the secret ---

    @Test
    void aSecretOfLessThan32BytesIsRefusedWithoutShowingIt() {
        assertThatThrownBy(() -> config.jwtSecretKey(new JwtProperties("short-secret-VALUE", Duration.ofHours(1))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("JWT_SECRET must be at least 32 bytes long");
    }

    @Test
    void aMissingSecretIsRefused() {
        assertThatThrownBy(() -> config.jwtSecretKey(new JwtProperties(null, Duration.ofHours(1))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> config.jwtSecretKey(new JwtProperties("   ", Duration.ofHours(1))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void theSettingsTextFormNeverShowsTheSecret() {
        assertThat(properties.toString()).doesNotContain(SECRET).contains("<set>");
        assertThat(new JwtProperties(null, Duration.ofHours(1)).toString()).contains("<not set>");
    }

    @Test
    void theDefaultExpiryIs24Hours() {
        org.springframework.boot.context.properties.bind.Binder binder = new org.springframework.boot.context.properties
                .bind.Binder(new org.springframework.boot.context.properties.source.MapConfigurationPropertySource(
                        java.util.Map.of("app.jwt.secret", SECRET)));

        assertThat(binder.bindOrCreate("app.jwt", JwtProperties.class).expiry()).isEqualTo(Duration.ofHours(24));
    }
}
