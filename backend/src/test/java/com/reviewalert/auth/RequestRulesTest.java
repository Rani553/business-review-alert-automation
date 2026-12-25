package com.reviewalert.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class RequestRulesTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final Validator VALIDATOR = FACTORY.getValidator();

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    private static Set<String> invalidFields(Object request) {
        Set<String> fields = new java.util.TreeSet<>();
        for (ConstraintViolation<Object> violation : VALIDATOR.validate(request)) {
            fields.add(violation.getPropertyPath().toString());
        }
        return fields;
    }

    private static SignupRequest signup(String email, String password) {
        return new SignupRequest(email, password);
    }

    // --- email ---

    @Test
    void theEmailIsTrimmedAndLowercasedBeforeAnythingElse() {
        assertThat(signup("  Asha.Rao@Example.COM \n", "password-1").email()).isEqualTo("asha.rao@example.com");
        assertThat(new LoginRequest("  Asha@Example.com ", "x").email()).isEqualTo("asha@example.com");
    }

    @Test
    void aMissingEmailStaysMissingAndIsInvalid() {
        assertThat(signup(null, "password-1").email()).isNull();
        assertThat(invalidFields(signup(null, "password-1"))).containsExactly("email");
    }

    @Test
    void normalEmailsAreValid() {
        for (String email : new String[] {"asha@example.com", "asha.rao+reviews@mail.example.co.in", "A@B.IO"}) {
            assertThat(invalidFields(signup(email, "password-1"))).as(email).isEmpty();
        }
    }

    @Test
    void badEmailsAreInvalid() {
        for (String email : new String[] {"", "   ", "not-an-email", "a@", "@b.com", "a b@c.com", "a@@b.com"}) {
            assertThat(invalidFields(signup(email, "password-1"))).as(email).containsExactly("email");
        }
    }

    @Test
    void anEmailOver254CharactersIsInvalid() {
        String tooLong = "a".repeat(250) + "@b.co";

        assertThat(tooLong.length()).isGreaterThan(254);
        assertThat(invalidFields(signup(tooLong, "password-1"))).contains("email");
    }

    // --- password ---

    @Test
    void aPasswordOfEightCharactersIsValidAndSevenIsNot() {
        assertThat(invalidFields(signup("a@b.co", "12345678"))).isEmpty();
        assertThat(invalidFields(signup("a@b.co", "1234567"))).containsExactly("password");
    }

    @Test
    void aMissingOrBlankPasswordIsInvalid() {
        assertThat(invalidFields(signup("a@b.co", null))).containsExactly("password");
        assertThat(invalidFields(signup("a@b.co", ""))).containsExactly("password");
        assertThat(invalidFields(signup("a@b.co", "         "))).containsExactly("password");
    }

    @Test
    void thePasswordMayBeAtMost72BytesBecauseBcryptIgnoresTheRest() {
        assertThat(invalidFields(signup("a@b.co", "a".repeat(72)))).isEmpty();
        assertThat(invalidFields(signup("a@b.co", "a".repeat(73)))).containsExactly("password");
    }

    @Test
    void theLimitIsInBytesNotCharacters() {
        assertThat(invalidFields(signup("a@b.co", "é".repeat(36)))).isEmpty();
        assertThat(invalidFields(signup("a@b.co", "é".repeat(37)))).containsExactly("password");
    }

    @Test
    void aValidationMessageNeverContainsTheSubmittedValue() {
        String password = "tiny-pw";

        for (ConstraintViolation<SignupRequest> violation : VALIDATOR.validate(signup("bad-email-value", password))) {
            assertThat(violation.getMessage()).doesNotContain(password).doesNotContain("bad-email-value");
        }
    }

    // --- login ---

    @Test
    void aLoginNeedsAnEmailAndAPasswordButNoLengthRule() {
        assertThat(invalidFields(new LoginRequest("a@b.co", "x"))).isEmpty();
        assertThat(invalidFields(new LoginRequest("not-an-email", "x"))).isEmpty();
        assertThat(invalidFields(new LoginRequest(null, "x"))).containsExactly("email");
        assertThat(invalidFields(new LoginRequest("a@b.co", ""))).containsExactly("password");
        assertThat(invalidFields(new LoginRequest("a@b.co", null))).containsExactly("password");
    }

    // --- text form ---

    @Test
    void theTextFormOfARequestNeverShowsThePasswordOrTheEmail() {
        String signup = signup("secret-person@example.com", "SECRET-PASSWORD-1").toString();
        String login = new LoginRequest("secret-person@example.com", "SECRET-PASSWORD-1").toString();

        assertThat(signup).doesNotContain("SECRET-PASSWORD-1").doesNotContain("secret-person");
        assertThat(login).doesNotContain("SECRET-PASSWORD-1").doesNotContain("secret-person");
    }
}
