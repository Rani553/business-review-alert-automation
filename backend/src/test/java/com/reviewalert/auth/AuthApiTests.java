package com.reviewalert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.nimbusds.jose.JWSAlgorithm;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The owner signup and login API, from the outside, through the real security filter chain. The same
 * tests run on the in-memory owner store (no Docker) and on real PostgreSQL (CI).
 */
@TestPropertySource(properties = "app.jwt.secret=" + AuthApiTests.SECRET)
@ExtendWith(OutputCaptureExtension.class)
abstract class AuthApiTests {

    static final String SECRET = "auth-api-tests-secret-0123456789-abcdefghij-0123456789-abcdefghij";
    static final Instant START = Instant.parse("2026-12-26T10:00:00Z");
    static final String PASSWORD = "correct-horse-battery";
    static final String INVALID_CREDENTIALS = "{\"status\":401,\"message\":\"Invalid email or password\"}";
    static final String AUTHENTICATION_REQUIRED = "{\"status\":401,\"message\":\"Authentication required\"}";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final AtomicInteger NEXT_EMAIL = new AtomicInteger();

    /** A clock the tests move, and a password encoder that counts its checks. Used by both test classes. */
    @TestConfiguration
    static class CommonBeans {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(START);
        }

        @Bean
        @Primary
        CountingPasswordEncoder countingPasswordEncoder() {
            return new CountingPasswordEncoder();
        }
    }

    static final class CountingPasswordEncoder implements PasswordEncoder {

        private final PasswordEncoder real = new BCryptPasswordEncoder();
        final AtomicInteger matchCalls = new AtomicInteger();

        @Override
        public String encode(CharSequence rawPassword) {
            return real.encode(rawPassword);
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            matchCalls.incrementAndGet();
            return real.matches(rawPassword, encodedPassword);
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    MutableClock clock;

    @Autowired
    CountingPasswordEncoder encoder;

    /** Deletes an owner behind the API's back, to test a token whose owner no longer exists. */
    abstract void removeOwner(String email);

    @BeforeEach
    void resetTheClock() {
        clock.set(START);
    }

    // --- helpers ---

    /** A new email for every call, so tests never see each other's owners or failed-login counters. */
    static String uniqueEmail() {
        return "owner" + NEXT_EMAIL.incrementAndGet() + "@example.com";
    }

    static String credentials(String email, String password) {
        return "{\"email\":" + quote(email) + ",\"password\":" + quote(password) + "}";
    }

    private static String quote(String value) {
        return value == null ? "null" : JSON.writeValueAsString(value);
    }

    MvcResult signup(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email, password))).andReturn();
    }

    MvcResult login(String email, String password) throws Exception {
        return login(email, password, "127.0.0.1");
    }

    MvcResult login(String email, String password, String remoteAddress) throws Exception {
        MockHttpServletRequestBuilder request = post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email, password)).with(r -> {
                    r.setRemoteAddr(remoteAddress);
                    return r;
                });
        return mvc.perform(request).andReturn();
    }

    MvcResult me(String token) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/me");
        if (token != null) {
            request = request.header("Authorization", "Bearer " + token);
        }
        return mvc.perform(request).andReturn();
    }

    static String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    static int status(MvcResult result) {
        return result.getResponse().getStatus();
    }

    static String tokenOf(MvcResult result) throws Exception {
        return JSON.readTree(body(result)).path("token").asString();
    }

    static JsonNode json(MvcResult result) throws Exception {
        return JSON.readTree(body(result));
    }

    String signedUpToken(String email) throws Exception {
        MvcResult result = signup(email, PASSWORD);
        assertThat(status(result)).isEqualTo(201);
        return tokenOf(result);
    }

    void failLogins(String email, int times) throws Exception {
        for (int i = 0; i < times; i++) {
            assertThat(status(login(email, "wrong-password-" + i))).isEqualTo(401);
        }
    }

    // --- signup, login, me ---

    @Test
    void signupThenLoginWorksAndTheTokenOpensMe() throws Exception {
        String email = uniqueEmail();

        MvcResult signup = signup(email, PASSWORD);
        MvcResult login = login(email, PASSWORD);

        assertThat(status(signup)).isEqualTo(201);
        assertThat(status(login)).isEqualTo(200);
        MvcResult me = me(tokenOf(login));
        assertThat(status(me)).isEqualTo(200);
        assertThat(json(me).path("email").asString()).isEqualTo(email);
        assertThat(json(me).path("id").asInt()).isPositive();
        assertThat(json(me).size()).isEqualTo(2);
    }

    @Test
    void theTokenFromSignupWorksStraightAway() throws Exception {
        String email = uniqueEmail();

        MvcResult signup = signup(email, PASSWORD);

        assertThat(json(signup).path("tokenType").asString()).isEqualTo("Bearer");
        assertThat(json(signup).path("expiresIn").asLong()).isEqualTo(86_400);
        assertThat(status(me(tokenOf(signup)))).isEqualTo(200);
    }

    @Test
    void theEmailIsStoredTrimmedAndLowercasedAndLoginIgnoresCaseAndSpaces() throws Exception {
        String email = uniqueEmail();

        assertThat(status(signup("  " + email.toUpperCase() + " ", PASSWORD))).isEqualTo(201);

        MvcResult login = login("  " + email.toUpperCase() + "  ", PASSWORD);
        assertThat(status(login)).isEqualTo(200);
        assertThat(json(me(tokenOf(login))).path("email").asString()).isEqualTo(email);
    }

    @Test
    void theTokenIdentifiesTheOwnerThatLoggedIn() throws Exception {
        String first = uniqueEmail();
        String second = uniqueEmail();
        signup(first, PASSWORD);
        signup(second, PASSWORD);

        assertThat(json(me(tokenOf(login(first, PASSWORD)))).path("email").asString()).isEqualTo(first);
        assertThat(json(me(tokenOf(login(second, PASSWORD)))).path("email").asString()).isEqualTo(second);
    }

    // --- signup rules ---

    @Test
    void aDuplicateEmailIs409EvenWithDifferentLetterCaseOrSpaces() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);

        for (String again : new String[] {email, email.toUpperCase(), "  " + email + "  "}) {
            MvcResult result = signup(again, "another-password-1");

            assertThat(status(result)).as(again).isEqualTo(409);
            assertThat(body(result)).isEqualTo("{\"status\":409,\"message\":\"Email already registered\"}");
        }
        assertThat(status(login(email, PASSWORD))).isEqualTo(200);
    }

    @Test
    void aShortPasswordIs400AndNamesTheField() throws Exception {
        MvcResult result = signup(uniqueEmail(), "short");

        assertThat(status(result)).isEqualTo(400);
        assertThat(json(result).path("message").asString()).isEqualTo("Invalid request");
        assertThat(json(result).path("fields").path("password").asString()).isEqualTo("must be at least 8 characters");
        assertThat(body(result)).doesNotContain("short");
    }

    @Test
    void aBadEmailIs400AndNamesTheField() throws Exception {
        MvcResult result = signup("not-an-email", PASSWORD);

        assertThat(status(result)).isEqualTo(400);
        assertThat(json(result).path("fields").path("email").asString()).isEqualTo("must be a valid email");
        assertThat(body(result)).doesNotContain("not-an-email").doesNotContain(PASSWORD);
    }

    @Test
    void missingFieldsAreReportedTogether() throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andReturn();

        assertThat(status(result)).isEqualTo(400);
        assertThat(json(result).path("fields").has("email")).isTrue();
        assertThat(json(result).path("fields").has("password")).isTrue();
    }

    @Test
    void aPasswordOver72BytesIs400() throws Exception {
        MvcResult result = signup(uniqueEmail(), "a".repeat(73));

        assertThat(status(result)).isEqualTo(400);
        assertThat(json(result).path("fields").path("password").asString()).isEqualTo("must be at most 72 bytes");
    }

    @Test
    void aBodyThatIsNotJsonIs400() throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON).content("nope"))
                .andReturn();

        assertThat(status(result)).isEqualTo(400);
        assertThat(body(result)).isEqualTo("{\"status\":400,\"message\":\"Malformed request body\"}");
    }

    // --- login failures ---

    @Test
    void aWrongPasswordAndAnUnknownEmailGiveExactlyTheSame401() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);

        MvcResult wrongPassword = login(email, "wrong-password-1");
        MvcResult unknownEmail = login(uniqueEmail(), "wrong-password-1");

        assertThat(status(wrongPassword)).isEqualTo(401);
        assertThat(status(unknownEmail)).isEqualTo(401);
        assertThat(body(wrongPassword)).isEqualTo(INVALID_CREDENTIALS).isEqualTo(body(unknownEmail));
    }

    @Test
    void anOddEmailOrPasswordOnLoginIsTheSame401NotA400() throws Exception {
        for (MvcResult result : List.of(login("not-an-email", "x"), login("a@b.co", "x"),
                login(uniqueEmail(), "a".repeat(500)))) {
            assertThat(status(result)).isEqualTo(401);
            assertThat(body(result)).isEqualTo(INVALID_CREDENTIALS);
        }
    }

    @Test
    void aLongerPasswordThatOnlyMatchesInTheFirst72BytesIsRefused() throws Exception {
        String email = uniqueEmail();
        String password72 = "p".repeat(72);
        assertThat(status(signup(email, password72))).isEqualTo(201);

        assertThat(status(login(email, password72))).isEqualTo(200);
        MvcResult longer = login(email, password72 + "-and-more-that-bcrypt-would-ignore");

        assertThat(status(longer)).isEqualTo(401);
        assertThat(body(longer)).isEqualTo(INVALID_CREDENTIALS);
    }

    @Test
    void aLoginWithoutAnEmailOrPasswordIs400() throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"\"}")).andReturn();

        assertThat(status(result)).isEqualTo(400);
    }

    @Test
    void anUnknownEmailStillCostsOnePasswordCheckSoTheTimeGivesNothingAway() throws Exception {
        String known = uniqueEmail();
        signup(known, PASSWORD);

        int before = encoder.matchCalls.get();
        login(uniqueEmail(), "wrong-password-1");
        int afterUnknown = encoder.matchCalls.get();
        login(known, "wrong-password-1");
        int afterWrong = encoder.matchCalls.get();

        assertThat(afterUnknown - before).isEqualTo(1);
        assertThat(afterWrong - afterUnknown).isEqualTo(1);
    }

    // --- tokens on /api/me ---

    @Test
    void meWithoutATokenIs401() throws Exception {
        MvcResult result = me(null);

        assertThat(status(result)).isEqualTo(401);
        assertThat(body(result)).isEqualTo(AUTHENTICATION_REQUIRED);
    }

    @Test
    void meWithAMalformedTamperedOrExpiredTokenIs401() throws Exception {
        String token = signedUpToken(uniqueEmail());

        assertThat(body(me("not-a-token"))).isEqualTo(AUTHENTICATION_REQUIRED);
        assertThat(body(me(TestTokens.tampered(token)))).isEqualTo(AUTHENTICATION_REQUIRED);
        assertThat(status(me(token))).isEqualTo(200);

        clock.advance(Duration.ofHours(24).plusSeconds(2));
        MvcResult expired = me(token);
        assertThat(status(expired)).isEqualTo(401);
        assertThat(body(expired)).isEqualTo(AUTHENTICATION_REQUIRED);
    }

    @Test
    void meWithATokenSignedWithAnotherSecretIs401() throws Exception {
        String forged = TestTokens.signed(JWSAlgorithm.HS256, "another-secret-0123456789-abcdefghijklmnopqrstuv",
                "1", START, START.plus(Duration.ofHours(1)));

        assertThat(status(me(forged))).isEqualTo(401);
    }

    @Test
    void meWithATokenWhoseSubjectIsNotAnOwnerIdIs401() throws Exception {
        String token = TestTokens.signed(JWSAlgorithm.HS256, SECRET, "not-a-number", START,
                START.plus(Duration.ofHours(1)));

        MvcResult result = me(token);

        assertThat(status(result)).isEqualTo(401);
        assertThat(body(result)).isEqualTo(AUTHENTICATION_REQUIRED);
    }

    @Test
    void meWithATokenOfAnOwnerThatNoLongerExistsIs401() throws Exception {
        String email = uniqueEmail();
        String token = signedUpToken(email);
        assertThat(status(me(token))).isEqualTo(200);

        removeOwner(email);

        MvcResult result = me(token);
        assertThat(status(result)).isEqualTo(401);
        assertThat(body(result)).isEqualTo(AUTHENTICATION_REQUIRED);
    }

    @Test
    void signupAndLoginAreOpenEvenWithAStaleToken() throws Exception {
        String email = uniqueEmail();

        MvcResult signup = mvc.perform(post("/api/auth/signup").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer stale.token.value").content(credentials(email, PASSWORD))).andReturn();
        MvcResult login = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer stale.token.value").content(credentials(email, PASSWORD))).andReturn();

        assertThat(status(signup)).isEqualTo(201);
        assertThat(status(login)).isEqualTo(200);
    }

    // --- the login limit ---

    @Test
    void theSixthFailedLoginIs429WithRetryAfter() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);

        failLogins(email, 5);
        MvcResult sixth = login(email, "wrong-password-6");

        assertThat(status(sixth)).isEqualTo(429);
        assertThat(body(sixth)).isEqualTo("{\"status\":429,\"message\":\"Too many failed logins. Try again later.\"}");
        assertThat(sixth.getResponse().getHeader("Retry-After")).isEqualTo("900");
    }

    @Test
    void whileBlockedEvenTheRightPasswordIsRefused() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);
        failLogins(email, 5);

        assertThat(status(login(email, PASSWORD))).isEqualTo(429);
    }

    @Test
    void theBlockEndsAfter15MinutesWithoutSleeping() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);
        failLogins(email, 5);

        clock.advance(Duration.ofMinutes(14).plusSeconds(59));
        assertThat(status(login(email, PASSWORD))).isEqualTo(429);

        clock.advance(Duration.ofSeconds(1));
        assertThat(status(login(email, PASSWORD))).isEqualTo(200);
    }

    @Test
    void aSuccessfulLoginClearsTheFailures() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);
        failLogins(email, 4);

        assertThat(status(login(email, PASSWORD))).isEqualTo(200);

        failLogins(email, 4);
        assertThat(status(login(email, PASSWORD))).isEqualTo(200);
    }

    @Test
    void anotherEmailOrAnotherAddressIsNotBlocked() throws Exception {
        String email = uniqueEmail();
        String other = uniqueEmail();
        signup(email, PASSWORD);
        signup(other, PASSWORD);
        failLogins(email, 5);

        assertThat(status(login(email, PASSWORD))).isEqualTo(429);
        assertThat(status(login(other, PASSWORD))).isEqualTo(200);
        assertThat(status(login(email, PASSWORD, "10.9.8.7"))).isEqualTo(200);
    }

    @Test
    void failuresForAnUnknownEmailAreLimitedToo() throws Exception {
        String unknown = uniqueEmail();

        failLogins(unknown, 5);

        assertThat(status(login(unknown, "wrong-password-6"))).isEqualTo(429);
    }

    @Test
    void theEmailInTheLimitIsNormalisedSoLetterCaseDoesNotHelpAnAttacker() throws Exception {
        String email = uniqueEmail();
        signup(email, PASSWORD);

        for (int i = 0; i < 5; i++) {
            login(i % 2 == 0 ? email : email.toUpperCase(), "wrong-password-" + i);
        }

        assertThat(status(login(email.toUpperCase(), PASSWORD))).isEqualTo(429);
    }

    // --- nothing secret in responses or logs ---

    @Test
    void thePasswordHashIsNeverInAnyResponse() throws Exception {
        String email = uniqueEmail();
        List<MvcResult> results = new java.util.ArrayList<>();
        results.add(signup(email, PASSWORD));
        results.add(signup(email, PASSWORD));
        results.add(signup("bad", "x"));
        MvcResult login = login(email, PASSWORD);
        results.add(login);
        results.add(login(email, "wrong-password-1"));
        results.add(me(tokenOf(login)));
        results.add(me(null));

        for (MvcResult result : results) {
            assertThat(body(result)).doesNotContain("$2a$").doesNotContain("$2b$").doesNotContain("$2y$")
                    .doesNotContainIgnoringCase("hash").doesNotContain(PASSWORD);
        }
    }

    @Test
    void noPasswordHashTokenOrEmailIsEverLogged(CapturedOutput output) throws Exception {
        String email = uniqueEmail();
        String password = "LOGGED-PASSWORD-MARKER-1";
        MvcResult signup = signup(email, password);
        MvcResult login = login(email, password);
        String token = tokenOf(login);
        String signupToken = tokenOf(signup);
        login(email, "WRONG-PASSWORD-MARKER-2");
        login(uniqueEmail(), "WRONG-PASSWORD-MARKER-3");
        signup("bad-email-marker", "SHORT-PW-MARKER");
        me(token);
        me(TestTokens.tampered(token));
        // one failed login for this email is already behind us, so 4 more reach the limit of 5
        failLogins(email, 4);
        login(email, password);

        String logs = output.getAll();
        assertThat(logs).doesNotContain("PASSWORD-MARKER").doesNotContain("SHORT-PW-MARKER")
                .doesNotContain("bad-email-marker").doesNotContain(email).doesNotContain(token)
                .doesNotContain(signupToken).doesNotContain("$2a$").doesNotContain("$2b$");
    }
}
