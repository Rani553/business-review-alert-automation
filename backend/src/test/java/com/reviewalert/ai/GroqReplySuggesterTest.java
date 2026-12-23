package com.reviewalert.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import com.reviewalert.review.ReviewData;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class GroqReplySuggesterTest {

    private static final String API_KEY = "gsk_test-key-123";
    private static final String MODEL = "test/model-1";
    private static final String REVIEW_TEXT = "SECRET-REVIEW-TEXT the biryani was cold";
    private static final String REVIEWER = "Secret Reviewer";
    private static final String ENDPOINT = "https://groq.test/openai/v1/chat/completions";
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private MockRestServiceServer server;
    private GroqReplySuggester suggester;
    private final AtomicReference<String> sentBody = new AtomicReference<>();

    @BeforeEach
    void setUp() {
        suggester = suggesterAnswering(null);
    }

    /** Builds a suggester on a fresh mock server. With a null answer no request is expected. */
    private GroqReplySuggester suggesterAnswering(ResponseCreator answer) {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://groq.test/openai/v1");
        server = MockRestServiceServer.bindTo(builder).build();
        if (answer != null) {
            server.expect(requestTo(ENDPOINT))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(request -> sentBody.set(
                            ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString()))
                    .andRespond(answer);
        }
        return new GroqReplySuggester(builder.build(), MODEL, API_KEY);
    }

    private static ReviewData review(String text, int stars) {
        return new ReviewData("r-42", REVIEWER, text, stars, Instant.parse("2026-09-08T13:32:25Z"));
    }

    private static ResponseCreator answerWithContent(String content) {
        return withSuccess(completion(content), MediaType.APPLICATION_JSON);
    }

    private static String completion(String content) {
        return JSON.writeValueAsString(Map.of("choices",
                List.of(Map.of("message", Map.of("role", "assistant", "content", content)))));
    }

    private static String answerJson(String score, String reply) {
        return "{\"severity_score\": " + score + ", \"suggested_reply\": \"" + reply + "\"}";
    }

    private ReviewAnalysis analyze(ResponseCreator answer, int stars) {
        GroqReplySuggester withAnswer = suggesterAnswering(answer);
        ReviewAnalysis analysis = withAnswer.analyze("Cafe", review(REVIEW_TEXT, stars));
        server.verify();
        return analysis;
    }

    private JsonNode sentJson() {
        return JSON.readTree(sentBody.get());
    }

    // --- good answers ---

    @Test
    void goodAnswerGivesScoreAndReplyWithoutFallback() {
        ReviewAnalysis analysis = analyze(answerWithContent(answerJson("8", "We are sorry.")), 1);

        assertThat(analysis).isEqualTo(new ReviewAnalysis(8, "We are sorry.", false));
    }

    @Test
    void answerInsideCodeFencesParses() {
        ReviewAnalysis analysis = analyze(answerWithContent("```json\n" + answerJson("7", "Sorry.") + "\n```"), 2);

        assertThat(analysis).isEqualTo(new ReviewAnalysis(7, "Sorry.", false));
    }

    @Test
    void answerWithTextAroundTheJsonParses() {
        ReviewAnalysis analysis = analyze(
                answerWithContent("Here you go:\n" + answerJson("3", "Thanks.") + "\nBye."), 3);

        assertThat(analysis).isEqualTo(new ReviewAnalysis(3, "Thanks.", false));
    }

    @Test
    void scoreIsClamped() {
        assertThat(analyze(answerWithContent(answerJson("15", "ok")), 1).severityScore()).isEqualTo(10);
        assertThat(analyze(answerWithContent(answerJson("0", "ok")), 1).severityScore()).isEqualTo(1);
    }

    // --- failures give a fallback from the stars ---

    private void assertFallback(ReviewAnalysis analysis, int expectedSeverity) {
        assertThat(analysis.fallback()).isTrue();
        assertThat(analysis.suggestedReply()).isNull();
        assertThat(analysis.severityScore()).isEqualTo(expectedSeverity);
    }

    @Test
    void invalidJsonGivesAFallback() {
        assertFallback(analyze(answerWithContent("this is not json {"), 1), 9);
    }

    @Test
    void missingReplyGivesAFallback() {
        assertFallback(analyze(answerWithContent("{\"severity_score\": 8}"), 2), 7);
    }

    @Test
    void http404GivesAFallback() {
        assertFallback(analyze(withStatus(HttpStatus.NOT_FOUND), 3), 5);
    }

    @Test
    void http500GivesAFallback() {
        assertFallback(analyze(withServerError(), 1), 9);
    }

    @Test
    void timeoutGivesAFallback() {
        assertFallback(analyze(withException(new SocketTimeoutException("Read timed out")), 2), 7);
    }

    @Test
    void connectionFailureGivesAFallback() {
        assertFallback(analyze(withException(new ConnectException("Connection refused")), 4), 1);
    }

    @Test
    void emptyChoicesGiveAFallback() {
        assertFallback(analyze(withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON), 1), 9);
    }

    @Test
    void nullContentGivesAFallback() {
        String body = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":null}}]}";

        assertFallback(analyze(withSuccess(body, MediaType.APPLICATION_JSON), 1), 9);
    }

    @Test
    void jsonArrayBodyGivesAFallback() {
        assertFallback(analyze(withSuccess("[]", MediaType.APPLICATION_JSON), 2), 7);
    }

    @Test
    void emptyBodyGivesAFallback() {
        assertFallback(analyze(withSuccess("", MediaType.APPLICATION_JSON), 5), 1);
    }

    @ParameterizedTest
    @CsvSource({"1,9", "2,7", "3,5", "4,1", "5,1", "0,9", "6,1"})
    void fallbackSeverityFollowsTheStars(int stars, int expectedSeverity) {
        assertFallback(analyze(withServerError(), stars), expectedSeverity);
    }

    @Test
    void anUnexpectedRuntimeExceptionStillGivesAFallback() {
        RestClient exploding = RestClient.builder()
                .baseUrl("https://groq.test/openai/v1")
                .requestFactory((uri, httpMethod) -> {
                    throw new IllegalStateException("boom " + API_KEY);
                })
                .build();

        ReviewAnalysis analysis = new GroqReplySuggester(exploding, MODEL, API_KEY)
                .analyze("Cafe", review(REVIEW_TEXT, 1));

        assertFallback(analysis, 9);
    }

    // --- missing key ---

    @Test
    void missingKeyGivesAFallbackAndSendsNoRequest() {
        for (String missing : new String[] {null, "", "   "}) {
            RestClient.Builder builder = RestClient.builder().baseUrl("https://groq.test/openai/v1");
            MockRestServiceServer noRequestsExpected = MockRestServiceServer.bindTo(builder).build();
            GroqReplySuggester withoutKey = new GroqReplySuggester(builder.build(), MODEL, missing);

            assertFallback(withoutKey.analyze("Cafe", review(REVIEW_TEXT, 1)), 9);
            noRequestsExpected.verify();
        }
    }

    // --- what is sent ---

    @Test
    void requestHasTheAuthorizationHeaderTheModelAndTheTemperature() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://groq.test/openai/v1");
        server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer " + API_KEY))
                .andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
                .andExpect(request -> sentBody.set(
                        ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString()))
                .andRespond(answerWithContent(answerJson("5", "ok")));

        new GroqReplySuggester(builder.build(), MODEL, API_KEY).analyze("Cafe", review("Cold.", 2));

        server.verify();
        assertThat(sentJson().path("model").asString()).isEqualTo(MODEL);
        assertThat(sentJson().path("temperature").doubleValue()).isEqualTo(0.3);
        assertThat(sentJson().path("messages")).hasSize(2);
        assertThat(sentJson().path("messages").path(0).path("role").asString()).isEqualTo("system");
        assertThat(sentJson().path("messages").path(0).path("content").asString()).isEqualTo(GroqPrompt.SYSTEM_PROMPT);
        assertThat(sentJson().path("messages").path(1).path("role").asString()).isEqualTo("user");
        assertThat(sentJson().path("messages").path(1).path("content").asString())
                .isEqualTo("Business: Cafe\nStar rating: 2 out of 5\nReview: Cold.");
    }

    @Test
    void theKeyIsNotInTheRequestBody() {
        analyze(answerWithContent(answerJson("5", "ok")), 2);

        assertThat(sentBody.get()).doesNotContain(API_KEY);
    }

    @Test
    void theReviewerNameIsNotSent() {
        analyze(answerWithContent(answerJson("5", "ok")), 2);

        assertThat(sentBody.get()).doesNotContain(REVIEWER);
    }

    @Test
    void emptyReviewTextSendsNoTextRatingOnly() {
        GroqReplySuggester withAnswer = suggesterAnswering(answerWithContent(answerJson("5", "ok")));

        withAnswer.analyze("Cafe", review("  ", 3));

        assertThat(sentBody.get()).contains("(no text");
    }

    @Test
    void aReviewOf3000CharactersIsSentAs1500() {
        GroqReplySuggester withAnswer = suggesterAnswering(answerWithContent(answerJson("5", "ok")));

        withAnswer.analyze("Cafe", review("x".repeat(3000), 1));

        String userMessage = sentJson().path("messages").path(1).path("content").asString();
        assertThat(userMessage).endsWith("Review: " + "x".repeat(1500));
        assertThat(userMessage.chars().filter(c -> c == 'x').count()).isEqualTo(1500);
    }

    // --- logging ---

    @Test
    void failuresLogOneWarningWithTheReviewIdAndAReasonButNoSecrets(CapturedOutput output) {
        ResponseCreator[] failures = {
            withServerError().body(REVIEW_TEXT + " " + API_KEY + " customer content to be analysed"),
            withStatus(HttpStatus.UNAUTHORIZED).body("Invalid key " + API_KEY),
            withStatus(HttpStatus.NOT_FOUND),
            withException(new SocketTimeoutException("POST /chat/completions Bearer " + API_KEY + " " + REVIEW_TEXT)),
            withException(new IOException("Bearer " + API_KEY + " " + REVIEW_TEXT)),
            withSuccess("{not json " + REVIEW_TEXT + API_KEY, MediaType.APPLICATION_JSON),
            answerWithContent("sorry " + REVIEW_TEXT + " " + API_KEY),
            answerWithContent("{\"severity_score\": \"" + REVIEW_TEXT + "\", \"suggested_reply\": \"" + API_KEY + "\"}"),
            answerWithContent("{\"severity_score\": 5}"),
            withSuccess("{\"choices\":[]}", MediaType.APPLICATION_JSON),
            withSuccess("[]", MediaType.APPLICATION_JSON),
        };

        for (ResponseCreator failure : failures) {
            GroqReplySuggester fresh = suggesterAnswering(failure);
            assertThat(fresh.analyze("Cafe", review(REVIEW_TEXT, 1)).fallback()).isTrue();
        }
        GroqReplySuggester withoutKey = new GroqReplySuggester(RestClient.builder().build(), MODEL, "");
        withoutKey.analyze("Cafe", review(REVIEW_TEXT, 1));
        RestClient exploding = RestClient.builder()
                .requestFactory((uri, httpMethod) -> {
                    throw new IllegalStateException("boom " + API_KEY + " " + REVIEW_TEXT);
                })
                .build();
        new GroqReplySuggester(exploding, MODEL, API_KEY).analyze("Cafe", review(REVIEW_TEXT, 1));

        String logs = output.getAll();
        assertThat(logs).doesNotContain(API_KEY);
        assertThat(logs).doesNotContain("SECRET-REVIEW-TEXT");
        assertThat(logs).doesNotContain(REVIEWER);
        assertThat(logs).doesNotContain("customer content to be analysed");
        assertThat(logs).doesNotContain(GroqPrompt.SYSTEM_PROMPT.substring(0, 40));
        assertThat(warningLines(logs)).hasSize(failures.length + 2).allSatisfy(line -> assertThat(line).contains("r-42"));
    }

    @Test
    void theWarningNamesTheReason(CapturedOutput output) {
        analyze(withServerError(), 1);
        analyze(withException(new SocketTimeoutException("Read timed out")), 1);
        analyze(answerWithContent("nope"), 1);

        assertThat(output.getAll()).contains("HTTP 500").contains("timed out").contains("invalid JSON");
    }

    @Test
    void aGoodAnswerLogsNoWarning(CapturedOutput output) {
        analyze(answerWithContent(answerJson("5", "ok")), 1);

        assertThat(warningLines(output.getAll())).isEmpty();
    }

    private static List<String> warningLines(String logs) {
        return logs.lines().filter(line -> line.contains("WARN")).toList();
    }
}
