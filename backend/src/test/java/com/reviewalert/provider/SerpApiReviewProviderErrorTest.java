package com.reviewalert.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.ConnectException;
import java.net.SocketTimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

@ExtendWith(OutputCaptureExtension.class)
class SerpApiReviewProviderErrorTest {

    private static final String PLACE_ID = "ChIJ-test-place";
    private static final String API_KEY = "test-key-123";

    private MockRestServiceServer server;
    private SerpApiReviewProvider provider;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://serpapi.test");
        server = MockRestServiceServer.bindTo(builder).build();
        provider = new SerpApiReviewProvider(builder.build(), API_KEY);
    }

    private void respond(ResponseCreator response) {
        server.expect(method(HttpMethod.GET)).andRespond(response);
    }

    private ReviewProviderException failure() {
        Throwable thrown = catchThrowable(() -> provider.fetchNewestReviews(PLACE_ID));
        assertThat(thrown).isInstanceOf(ReviewProviderException.class);
        return (ReviewProviderException) thrown;
    }

    @Test
    void errorFieldInA200ResponseThrows() {
        respond(withSuccess("{\"error\":\"Invalid API key.\"}", MediaType.APPLICATION_JSON));

        assertThat(failure()).hasMessage("SerpApi error: Invalid API key.");
    }

    @Test
    void noResultsErrorBodyGivesAnEmptyListAndLogsNothing(CapturedOutput output) {
        respond(withSuccess("{\"error\":\"Google hasn't returned any results for this query.\"}",
                MediaType.APPLICATION_JSON));

        assertThat(provider.fetchNewestReviews(PLACE_ID)).isEmpty();
        assertThat(output.getAll()).doesNotContain("returned any results");
    }

    @Test
    void noResultsErrorIsMatchedIgnoringCaseAndCurlyApostrophe() {
        for (String text : new String[] {"NO RESULTS FOUND", "No results for this place",
            "Google hasn’t returned any results for this query."}) {
            RestClient.Builder freshBuilder = RestClient.builder().baseUrl("https://serpapi.test");
            MockRestServiceServer freshServer = MockRestServiceServer.bindTo(freshBuilder).build();
            freshServer.expect(method(HttpMethod.GET))
                    .andRespond(withSuccess("{\"error\":\"" + text + "\"}", MediaType.APPLICATION_JSON));
            SerpApiReviewProvider fresh = new SerpApiReviewProvider(freshBuilder.build(), API_KEY);

            assertThat(fresh.fetchNewestReviews(PLACE_ID)).as(text).isEmpty();
        }
    }

    @Test
    void invalidApiKeyErrorStillThrows() {
        respond(withSuccess(
                "{\"error\":\"Invalid API key. Your API key should be here: https://serpapi.com/manage-api-key\"}",
                MediaType.APPLICATION_JSON));

        assertThat(failure()).hasMessageStartingWith("SerpApi error: Invalid API key.");
    }

    @Test
    void errorWithADifferentMessageStillThrows() {
        respond(withSuccess("{\"error\":\"Your account has run out of searches.\"}", MediaType.APPLICATION_JSON));

        assertThat(failure()).hasMessage("SerpApi error: Your account has run out of searches.");
    }

    @Test
    void noResultsTextInAnHttpErrorStillThrows() {
        respond(withStatus(HttpStatus.NOT_FOUND).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"Google hasn't returned any results for this query.\"}"));

        assertThat(failure()).hasMessageStartingWith("SerpApi returned HTTP 404");
    }

    @Test
    void httpErrorWithAnErrorBodyShowsStatusAndSerpApiText() {
        respond(withStatus(HttpStatus.UNAUTHORIZED).contentType(MediaType.APPLICATION_JSON)
                .body("{\"error\":\"Invalid API key.\"}"));

        assertThat(failure()).hasMessage("SerpApi returned HTTP 401: Invalid API key.");
    }

    @Test
    void http500Throws() {
        respond(withServerError());

        assertThat(failure()).hasMessage("SerpApi returned HTTP 500");
    }

    @Test
    void timeoutThrows() {
        respond(withException(new SocketTimeoutException("Read timed out")));

        assertThat(failure()).hasMessage("SerpApi request timed out");
    }

    @Test
    void otherNetworkFailureThrows() {
        respond(withException(new ConnectException("Connection refused")));

        assertThat(failure()).hasMessage("SerpApi request failed");
    }

    @Test
    void invalidJsonThrows() {
        respond(withSuccess("this is not json {", MediaType.APPLICATION_JSON));

        assertThat(failure()).hasMessage("SerpApi returned invalid JSON");
    }

    @Test
    void emptyBodyThrows() {
        respond(withSuccess("", MediaType.APPLICATION_JSON));

        assertThat(failure()).hasMessage("SerpApi returned an empty response");
    }

    @Test
    void jsonThatIsNotAnObjectThrows() {
        respond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(failure()).hasMessage("SerpApi returned an unexpected response");
    }

    @Test
    void missingKeyThrowsBeforeAnyRequestIsMade() {
        for (String missing : new String[] {null, "", "   "}) {
            RestClient.Builder freshBuilder = RestClient.builder().baseUrl("https://serpapi.test");
            MockRestServiceServer noRequestsExpected = MockRestServiceServer.bindTo(freshBuilder).build();
            SerpApiReviewProvider withoutKey = new SerpApiReviewProvider(freshBuilder.build(), missing);

            assertThatThrownBy(() -> withoutKey.fetchNewestReviews(PLACE_ID))
                    .isInstanceOf(ReviewProviderException.class)
                    .hasMessage("SERPAPI_KEY is not set");
            noRequestsExpected.verify();
        }
    }

    @Test
    void blankPlaceIdThrowsBeforeAnyRequestIsMade() {
        for (String blank : new String[] {null, "", "  "}) {
            assertThatThrownBy(() -> provider.fetchNewestReviews(blank))
                    .isInstanceOf(ReviewProviderException.class)
                    .hasMessage("Place id is empty");
        }
        server.verify();
    }

    @Test
    void theKeyNeverAppearsInMessagesCausesStackTracesOrLogs(CapturedOutput output) {
        ResponseCreator[] failures = {
            // SerpApi text that echoes the key
            withSuccess("{\"error\":\"Bad key " + API_KEY + "\"}", MediaType.APPLICATION_JSON),
            withStatus(HttpStatus.FORBIDDEN).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"Bad key " + API_KEY + "\"}"),
            withServerError().body("api_key=" + API_KEY),
            // I/O errors whose message quotes the request URL, like the real ones do
            withException(new SocketTimeoutException("GET https://serpapi.test/search.json?api_key=" + API_KEY)),
            withException(new IOException("GET https://serpapi.test/search.json?api_key=" + API_KEY)),
            withSuccess("not json api_key=" + API_KEY, MediaType.APPLICATION_JSON),
        };

        for (ResponseCreator failure : failures) {
            RestClient.Builder freshBuilder = RestClient.builder().baseUrl("https://serpapi.test");
            MockRestServiceServer freshServer = MockRestServiceServer.bindTo(freshBuilder).build();
            freshServer.expect(method(HttpMethod.GET)).andRespond(failure);
            SerpApiReviewProvider fresh = new SerpApiReviewProvider(freshBuilder.build(), API_KEY);

            Throwable thrown = catchThrowable(() -> fresh.fetchNewestReviews(PLACE_ID));

            assertThat(thrown).isInstanceOf(ReviewProviderException.class);
            assertThat(thrown.getMessage()).doesNotContain(API_KEY);
            assertThat(thrown.getCause()).isNull();
            StringWriter trace = new StringWriter();
            thrown.printStackTrace(new PrintWriter(trace));
            assertThat(trace.toString()).doesNotContain(API_KEY);
        }
        assertThat(output.getAll()).doesNotContain(API_KEY);
    }
}
