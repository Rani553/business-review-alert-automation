package com.reviewalert.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class TelegramAlertSenderTest {

    private static final String TOKEN = "123456:test-token_ABC";
    private static final String CHAT_ID = "987654321";
    private static final String ENDPOINT = "https://telegram.test/bot" + TOKEN + "/sendMessage";
    private static final String REVIEW_TEXT = "SECRET-REVIEW-TEXT the biryani was cold";
    private static final AlertMessage MESSAGE = new AlertMessage("Cafe", "Asha", 1, REVIEW_TEXT, "SECRET-REPLY");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final AtomicReference<String> sentBody = new AtomicReference<>();

    /** A sender on a fresh mock server. With a null answer no request is expected. */
    private TelegramAlertSender senderAnswering(ResponseCreator answer, String token) {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://telegram.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        if (answer != null) {
            server.expect(requestTo(ENDPOINT))
                    .andExpect(method(HttpMethod.POST))
                    .andExpect(request -> sentBody.set(((MockClientHttpRequest) request).getBodyAsString()))
                    .andRespond(answer);
        }
        servers.add(server);
        return new TelegramAlertSender(builder.build(), token);
    }

    private final List<MockRestServiceServer> servers = new java.util.ArrayList<>();

    private AlertDeliveryException failure(ResponseCreator answer) {
        TelegramAlertSender sender = senderAnswering(answer, TOKEN);
        Throwable thrown = catchThrowable(() -> sender.send(CHAT_ID, MESSAGE));
        assertThat(thrown).isInstanceOf(AlertDeliveryException.class);
        servers.get(servers.size() - 1).verify();
        return (AlertDeliveryException) thrown;
    }

    private static ResponseCreator okTrue() {
        return withSuccess("{\"ok\":true,\"result\":{\"message_id\":7,\"text\":\"x\"}}", MediaType.APPLICATION_JSON);
    }

    private static ResponseCreator telegramError(HttpStatus status, String description) {
        return withStatus(status).contentType(MediaType.APPLICATION_JSON).body(
                "{\"ok\":false,\"error_code\":" + status.value() + ",\"description\":\"" + description + "\"}");
    }

    // --- success ---

    @Test
    void okTrueSendsWithoutAnException(CapturedOutput output) {
        TelegramAlertSender sender = senderAnswering(okTrue(), TOKEN);

        sender.send(CHAT_ID, MESSAGE);

        servers.get(0).verify();
        assertThat(output.getAll()).doesNotContain("WARN");
    }

    @Test
    void theRequestHasTheChatIdAndTheFormattedTextAndNoParseMode() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://telegram.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Content-Type", MediaType.APPLICATION_JSON_VALUE))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(request -> sentBody.set(((MockClientHttpRequest) request).getBodyAsString()))
                .andRespond(okTrue());

        new TelegramAlertSender(builder.build(), TOKEN).send(CHAT_ID, MESSAGE);

        server.verify();
        JsonNode sent = JSON.readTree(sentBody.get());
        assertThat(sent.path("chat_id").asString()).isEqualTo(CHAT_ID);
        assertThat(sent.path("text").asString()).isEqualTo(AlertTextFormatter.format(MESSAGE));
        assertThat(sent.has("parse_mode")).isFalse();
        assertThat(sent.size()).isEqualTo(2);
    }

    @Test
    void theTokenIsInThePathAndNotInTheBody() {
        senderAnswering(okTrue(), TOKEN).send(CHAT_ID, MESSAGE);

        assertThat(sentBody.get()).doesNotContain(TOKEN);
    }

    @Test
    void specialCharactersInTheTextSurviveTheJson() {
        AlertMessage special = new AlertMessage("Cafe \"Q\"", "<b>A&B</b> आशा 😀", 2, "line1\nline2 \\ \"quoted\"", null);

        senderAnswering(okTrue(), TOKEN).send(CHAT_ID, special);

        assertThat(JSON.readTree(sentBody.get()).path("text").asString()).isEqualTo(AlertTextFormatter.format(special));
    }

    // --- Telegram does not accept it ---

    @Test
    void okFalseChatNotFoundThrows() {
        AlertDeliveryException e = failure(withSuccess(
                "{\"ok\":false,\"error_code\":400,\"description\":\"Bad Request: chat not found\"}",
                MediaType.APPLICATION_JSON));

        assertThat(e).hasMessage("Telegram did not accept the message: Bad Request: chat not found");
    }

    @Test
    void http400WithChatNotFoundThrows() {
        assertThat(failure(telegramError(HttpStatus.BAD_REQUEST, "Bad Request: chat not found")))
                .hasMessage("Telegram returned HTTP 400: Bad Request: chat not found");
    }

    @Test
    void http403BotBlockedByUserThrows() {
        assertThat(failure(telegramError(HttpStatus.FORBIDDEN, "Forbidden: bot was blocked by the user")))
                .hasMessage("Telegram returned HTTP 403: Forbidden: bot was blocked by the user");
    }

    @Test
    void http429Throws() {
        assertThat(failure(telegramError(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests: retry after 5")))
                .hasMessageStartingWith("Telegram returned HTTP 429");
    }

    @Test
    void http500Throws() {
        assertThat(failure(withServerError())).hasMessage("Telegram returned HTTP 500");
    }

    @Test
    void http502WithAnHtmlBodyThrowsWithoutTheBody() {
        assertThat(failure(withStatus(HttpStatus.BAD_GATEWAY).body("<html>Bad gateway</html>")))
                .hasMessage("Telegram returned HTTP 502");
    }

    @Test
    void timeoutThrows() {
        assertThat(failure(withException(new SocketTimeoutException("Read timed out"))))
                .hasMessage("Telegram request timed out");
    }

    @Test
    void connectionFailureThrows() {
        assertThat(failure(withException(new ConnectException("Connection refused"))))
                .hasMessage("Telegram request failed");
    }

    @Test
    void successOnlyCountsForExactlyHttp200() {
        assertThat(failure(withStatus(HttpStatus.FOUND).contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":true}"))).hasMessage("Telegram returned HTTP 302");
        assertThat(failure(withStatus(HttpStatus.ACCEPTED).contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":true}"))).hasMessage("Telegram returned HTTP 202");
        assertThat(failure(withStatus(HttpStatus.NO_CONTENT))).hasMessage("Telegram returned HTTP 204");
    }

    @Test
    void anUnusableBodyOnHttp200Throws() {
        assertThat(failure(withSuccess("", MediaType.APPLICATION_JSON))).hasMessage("Telegram returned an empty response");
        assertThat(failure(withSuccess("not json {", MediaType.APPLICATION_JSON)))
                .hasMessage("Telegram returned invalid JSON");
        assertThat(failure(withSuccess("[]", MediaType.APPLICATION_JSON)))
                .hasMessage("Telegram returned an unexpected response");
        assertThat(failure(withSuccess("\"ok\"", MediaType.APPLICATION_JSON)))
                .hasMessage("Telegram returned an unexpected response");
    }

    @Test
    void okThatIsNotTheBooleanTrueThrows() {
        for (String body : new String[] {"{}", "{\"ok\":null}", "{\"ok\":\"true\"}", "{\"ok\":1}", "{\"ok\":false}"}) {
            assertThat(failure(withSuccess(body, MediaType.APPLICATION_JSON))).as(body)
                    .hasMessageStartingWith("Telegram did not accept the message");
        }
    }

    @Test
    void anUnexpectedRuntimeExceptionStillThrowsTheDeliveryException() {
        RestClient exploding = RestClient.builder().baseUrl("https://telegram.test")
                .requestFactory((uri, httpMethod) -> {
                    throw new IllegalStateException("boom " + uri + " " + TOKEN);
                })
                .build();

        Throwable thrown = catchThrowable(() -> new TelegramAlertSender(exploding, TOKEN).send(CHAT_ID, MESSAGE));

        assertThat(thrown).isInstanceOf(AlertDeliveryException.class).hasMessage("Telegram request failed")
                .hasNoCause();
    }

    // --- nothing is sent ---

    @Test
    void aBlankChatIdThrowsBeforeAnyRequestIsMade() {
        for (String blank : new String[] {null, "", "   "}) {
            TelegramAlertSender sender = senderAnswering(null, TOKEN);

            Throwable thrown = catchThrowable(() -> sender.send(blank, MESSAGE));

            assertThat(thrown).isInstanceOf(AlertDeliveryException.class).hasMessage("Chat id is empty");
            servers.get(servers.size() - 1).verify();
        }
    }

    @Test
    void aBlankTokenThrowsBeforeAnyRequestIsMade() {
        for (String blank : new String[] {null, "", "   "}) {
            TelegramAlertSender sender = senderAnswering(null, blank);

            Throwable thrown = catchThrowable(() -> sender.send(CHAT_ID, MESSAGE));

            assertThat(thrown).isInstanceOf(AlertDeliveryException.class)
                    .hasMessage("TELEGRAM_BOT_TOKEN is not set");
            servers.get(servers.size() - 1).verify();
        }
    }

    // --- the token and the text never leak ---

    @Test
    void theTokenAndTheTextNeverAppearInMessagesCausesStackTracesOrLogs(CapturedOutput output) {
        String url = "POST https://telegram.test/bot" + TOKEN + "/sendMessage";
        ResponseCreator[] failures = {
            withSuccess("{\"ok\":false,\"description\":\"Bad token " + TOKEN + "\"}",
                    MediaType.APPLICATION_JSON),
            telegramError(HttpStatus.UNAUTHORIZED, "Unauthorized " + TOKEN),
            telegramError(HttpStatus.BAD_REQUEST, "Bad Request: message is too long"),
            withServerError().body(url + " " + TOKEN),
            withException(new SocketTimeoutException(url)),
            withException(new IOException(url)),
            withException(new ConnectException(url + " " + REVIEW_TEXT)),
            withSuccess("not json " + TOKEN, MediaType.APPLICATION_JSON),
            withSuccess("[\"" + TOKEN + "\"]", MediaType.APPLICATION_JSON),
        };

        for (ResponseCreator answer : failures) {
            AlertDeliveryException thrown = failure(answer);

            assertThat(thrown.getMessage()).doesNotContain(TOKEN).doesNotContain("SECRET-REVIEW-TEXT");
            assertThat(thrown.getCause()).isNull();
            StringWriter trace = new StringWriter();
            thrown.printStackTrace(new PrintWriter(trace));
            assertThat(trace.toString()).doesNotContain(TOKEN).doesNotContain("SECRET-REVIEW-TEXT");
        }
        String logs = output.getAll();
        assertThat(logs).doesNotContain(TOKEN).doesNotContain("SECRET-REVIEW-TEXT").doesNotContain("SECRET-REPLY");
        assertThat(logs).doesNotContain("bot" + TOKEN).doesNotContain("api.telegram.org/bot");
    }

    @Test
    void theTokenIsReplacedInTelegramsDescription() {
        AlertDeliveryException e = failure(telegramError(HttpStatus.UNAUTHORIZED, "Unauthorized " + TOKEN));

        assertThat(e).hasMessage("Telegram returned HTTP 401: Unauthorized ***");
    }

    @Test
    void aLongDescriptionIsCutTo200Characters() {
        AlertDeliveryException e = failure(telegramError(HttpStatus.BAD_REQUEST, "d".repeat(500)));

        assertThat(e.getMessage()).isEqualTo("Telegram returned HTTP 400: " + "d".repeat(200));
    }

    // --- logging ---

    @Test
    void everyFailureLogsExactlyOneWarningWithTheChatIdAndTheReason(CapturedOutput output) {
        failure(telegramError(HttpStatus.FORBIDDEN, "Forbidden: bot was blocked by the user"));
        failure(withException(new SocketTimeoutException("x")));
        failure(withSuccess("{\"ok\":false,\"description\":\"Bad Request: chat not found\"}", MediaType.APPLICATION_JSON));
        senderAnswering(null, TOKEN);
        Throwable blankChat = catchThrowable(() -> senderAnswering(null, TOKEN).send("", MESSAGE));
        assertThat(blankChat).isInstanceOf(AlertDeliveryException.class);

        List<String> warnings = output.getAll().lines().filter(line -> line.contains("WARN")).toList();
        assertThat(warnings).hasSize(4);
        assertThat(warnings.subList(0, 3)).allSatisfy(line -> assertThat(line).contains(CHAT_ID));
        assertThat(warnings.get(0)).contains("HTTP 403").contains("bot was blocked by the user");
        assertThat(warnings.get(1)).contains("timed out");
        assertThat(warnings.get(2)).contains("chat not found");
    }
}
