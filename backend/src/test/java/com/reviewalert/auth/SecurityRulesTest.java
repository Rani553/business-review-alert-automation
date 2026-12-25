package com.reviewalert.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.nimbusds.jose.JWSAlgorithm;
import com.reviewalert.config.ApiErrors;
import com.reviewalert.config.ApiExceptionHandler;
import com.reviewalert.config.JwtConfig;
import com.reviewalert.config.SecurityConfig;

import jakarta.validation.Valid;

/**
 * The security rules on the real filter chain, with a probe controller instead of the real endpoints
 * and no database: what is open, what needs a token, what is denied, and the shape of every error.
 */
@WebMvcTest(controllers = SecurityRulesTest.ProbeController.class)
@Import({SecurityConfig.class, JwtConfig.class, JwtService.class, ApiErrors.class, ApiExceptionHandler.class,
    SecurityRulesTest.ProbeController.class, SecurityRulesTest.TestClock.class})
@TestPropertySource(properties = "app.jwt.secret=" + SecurityRulesTest.SECRET)
@ExtendWith(OutputCaptureExtension.class)
class SecurityRulesTest {

    static final String SECRET = "security-rules-secret-0123456789-abcdefgh-0123456789-abcdefghij-xyz";
    static final Instant START = Instant.parse("2026-12-26T10:00:00Z");
    static final String UNAUTHORIZED = "{\"status\":401,\"message\":\"Authentication required\"}";

    @TestConfiguration
    static class TestClock {
        @Bean
        MutableClock clock() {
            return new MutableClock(START);
        }
    }

    @RestController
    static class ProbeController {

        @GetMapping("/api/probe")
        String probe() {
            return "ok";
        }

        @PostMapping("/api/probe")
        String postProbe(@RequestBody String body) {
            return "posted";
        }

        @GetMapping("/api/auth/probe")
        String open() {
            return "open";
        }

        @PostMapping("/api/auth/post-only")
        String postOnly() {
            return "post";
        }

        @GetMapping("/outside")
        String outside() {
            return "outside";
        }

        @GetMapping("/api/boom")
        String boom() {
            throw new IllegalStateException("SECRET-INTERNAL-DETAIL could not insert row");
        }

        @PostMapping("/api/validated")
        String validated(@Valid @RequestBody SignupRequest request) {
            return "valid";
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    MutableClock clock;

    @Autowired
    JwtService jwtService;

    @BeforeEach
    void resetTheClock() {
        clock.set(START);
    }

    private String validToken() {
        return jwtService.issue(7).value();
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder withToken(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }

    // --- a valid token opens /api ---

    @Test
    void aValidTokenOpensAnApiEndpoint() throws Exception {
        mvc.perform(withToken(get("/api/probe"), validToken())).andExpect(status().isOk())
                .andExpect(content().string("ok"));
    }

    @Test
    void noSessionAndNoCookieIsEverCreated() throws Exception {
        MvcResult result = mvc.perform(withToken(get("/api/probe"), validToken())).andReturn();

        assertThat(result.getResponse().getCookies()).isEmpty();
        assertThat(result.getRequest().getSession(false)).isNull();
    }

    @Test
    void aPostWithATokenNeedsNoCsrfToken() throws Exception {
        mvc.perform(withToken(post("/api/probe"), validToken()).contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isOk());
    }

    // --- every kind of bad token gives the same 401 ---

    @Test
    void withoutATokenTheAnswerIs401WithAJsonBody() throws Exception {
        mvc.perform(get("/api/probe")).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string(UNAUTHORIZED));
    }

    @Test
    void everyKindOfBadTokenGivesExactlyTheSame401() throws Exception {
        String valid = validToken();
        Instant later = START.plus(Duration.ofHours(1));
        List<String> badHeaders = List.of(
                "Bearer not-a-token",
                "Bearer " + valid.substring(0, valid.indexOf('.')),
                "Bearer " + TestTokens.tampered(valid),
                "Bearer " + TestTokens.signed(JWSAlgorithm.HS256, "another-secret-0123456789-abcdefghijklmnopq", "7",
                        START, later),
                "Bearer " + TestTokens.signed(JWSAlgorithm.HS512, SECRET, "7", START, later),
                "Bearer " + TestTokens.unsigned("7", START, later),
                "Bearer ",
                "Basic dXNlcjpwYXNz",
                "bearer",
                valid);

        for (String header : badHeaders) {
            mvc.perform(get("/api/probe").header("Authorization", header)).andExpect(status().isUnauthorized())
                    .andExpect(content().string(UNAUTHORIZED));
        }
    }

    @Test
    void anExpiredTokenIsRefused() throws Exception {
        String token = validToken();
        clock.advance(Duration.ofHours(25));

        mvc.perform(withToken(get("/api/probe"), token)).andExpect(status().isUnauthorized())
                .andExpect(content().string(UNAUTHORIZED));
    }

    @Test
    void aTokenStillWorksJustBeforeItExpires() throws Exception {
        String token = validToken();
        clock.advance(Duration.ofHours(23).plusMinutes(59));

        mvc.perform(withToken(get("/api/probe"), token)).andExpect(status().isOk());
    }

    // --- /api/auth is open, and a stale token there does not matter ---

    @Test
    void theAuthPathsAreOpenWithoutAToken() throws Exception {
        mvc.perform(get("/api/auth/probe")).andExpect(status().isOk()).andExpect(content().string("open"));
    }

    @Test
    void aGarbageTokenSentToAnAuthPathIsIgnored() throws Exception {
        mvc.perform(get("/api/auth/probe").header("Authorization", "Bearer garbage")).andExpect(status().isOk());
        mvc.perform(get("/api/auth/probe").header("Authorization", "Bearer " + TestTokens.tampered(validToken())))
                .andExpect(status().isOk());
    }

    // --- everything else is closed ---

    @Test
    void thingsOutsideApiAreDeniedEvenThoughTheyExist() throws Exception {
        mvc.perform(get("/outside")).andExpect(status().isUnauthorized()).andExpect(content().string(UNAUTHORIZED));
    }

    @Test
    void thingsOutsideApiAreForbiddenEvenWithAValidToken() throws Exception {
        mvc.perform(withToken(get("/outside"), validToken())).andExpect(status().isForbidden())
                .andExpect(content().string("{\"status\":403,\"message\":\"Forbidden\"}"));
    }

    @Test
    void theRootActuatorAndErrorPathsAreClosed() throws Exception {
        for (String path : new String[] {"/", "/actuator/health", "/actuator", "/error", "/index.html", "/h2-console",
            "/api", "/API/probe"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
    }

    // --- the shape of the other errors ---

    @Test
    void anUnknownApiPathIs404Json() throws Exception {
        mvc.perform(withToken(get("/api/nothing-here"), validToken())).andExpect(status().isNotFound())
                .andExpect(content().string("{\"status\":404,\"message\":\"Not found\"}"));
    }

    @Test
    void anUnknownApiPathNeedsATokenFirst() throws Exception {
        mvc.perform(get("/api/nothing-here")).andExpect(status().isUnauthorized());
    }

    @Test
    void aWrongMethodIs405Json() throws Exception {
        mvc.perform(get("/api/auth/post-only")).andExpect(status().isMethodNotAllowed())
                .andExpect(content().string("{\"status\":405,\"message\":\"Method not allowed\"}"));
    }

    @Test
    void aValidationFailureIs400WithFieldNamesAndOurMessagesOnly(CapturedOutput output) throws Exception {
        String body = "{\"email\":\"BAD-EMAIL-MARKER\",\"password\":\"PW-MK\"}";

        MvcResult result = mvc.perform(withToken(post("/api/validated"), validToken())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest())
                .andReturn();

        String response = result.getResponse().getContentAsString();
        assertThat(response).contains("\"status\":400").contains("\"message\":\"Invalid request\"")
                .contains("\"email\":\"must be a valid email\"")
                .contains("\"password\":\"must be at least 8 characters\"");
        assertThat(response).doesNotContain("BAD-EMAIL-MARKER").doesNotContain("PW-MK\"");
        assertThat(output.getAll()).doesNotContain("BAD-EMAIL-MARKER").doesNotContain("PW-MK");
    }

    @Test
    void aBrokenJsonBodyIs400AndItsContentIsNotEchoedOrLogged(CapturedOutput output) throws Exception {
        MvcResult result = mvc.perform(withToken(post("/api/validated"), validToken())
                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"BROKEN-MARKER\", \"password\": ")).andReturn();

        assertThat(result.getResponse().getStatus()).isEqualTo(400);
        assertThat(result.getResponse().getContentAsString())
                .isEqualTo("{\"status\":400,\"message\":\"Malformed request body\"}");
        assertThat(output.getAll()).doesNotContain("BROKEN-MARKER");
    }

    @Test
    void anUnexpectedExceptionIs500WithNoDetailInTheBodyOrTheLog(CapturedOutput output) throws Exception {
        mvc.perform(withToken(get("/api/boom"), validToken())).andExpect(status().isInternalServerError())
                .andExpect(content().string("{\"status\":500,\"message\":\"Internal error\"}"));

        assertThat(output.getAll()).contains("IllegalStateException").doesNotContain("SECRET-INTERNAL-DETAIL");
    }

    // --- no token in any log ---

    @Test
    void noTokenEverAppearsInTheLog(CapturedOutput output) throws Exception {
        String valid = validToken();
        String tampered = TestTokens.tampered(valid);
        mvc.perform(withToken(get("/api/probe"), valid));
        mvc.perform(withToken(get("/api/probe"), tampered));
        mvc.perform(withToken(get("/api/auth/probe"), tampered));
        clock.advance(Duration.ofHours(30));
        mvc.perform(withToken(get("/api/probe"), valid));

        assertThat(output.getAll()).doesNotContain(valid).doesNotContain(tampered)
                .doesNotContain(valid.substring(valid.indexOf('.') + 1, valid.lastIndexOf('.')));
    }
}
