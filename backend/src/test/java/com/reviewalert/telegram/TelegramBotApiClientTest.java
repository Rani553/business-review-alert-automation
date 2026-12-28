package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@ExtendWith(OutputCaptureExtension.class)
class TelegramBotApiClientTest {

    private static final String TOKEN = "123456:SECRET-bot-token-xyz";
    private static final String BASE = "https://telegram.test/bot" + TOKEN;

    private MockRestServiceServer server;
    private TelegramBotApiClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://telegram.test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new TelegramBotApiClient(builder.build(), TOKEN, Duration.ofSeconds(30));
    }

    private static String bodyOf(org.springframework.http.client.ClientHttpRequest request) {
        return ((MockClientHttpRequest) request).getBodyAsString();
    }

    private void respond(String path, String json) {
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + path))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private static String update(long id, String chatType, long chatId, String textField) {
        return "{\"update_id\":" + id + ",\"message\":{\"message_id\":1,\"from\":{\"id\":" + chatId
                + ",\"first_name\":\"Rani\"},\"chat\":{\"id\":" + chatId + ",\"type\":\"" + chatType + "\"}"
                + textField + "}}";
    }

    // --- getUpdates ---

    @Test
    void firstPollHasNoOffsetAndAsksOnlyForMessages() {
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/getUpdates"))
                .andExpect(request -> {
                    String body = bodyOf(request);
                    assertThat(body).contains("\"timeout\":30").contains("\"limit\":100")
                            .contains("\"allowed_updates\":[\"message\"]").doesNotContain("offset");
                })
                .andRespond(withSuccess("{\"ok\":true,\"result\":[]}", MediaType.APPLICATION_JSON));

        assertThat(client.fetch(null)).isEmpty();

        server.verify();
    }

    @Test
    void theOffsetIsSentWhenThereIsOne() {
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/getUpdates"))
                .andExpect(request -> assertThat(bodyOf(request)).contains("\"offset\":4242"))
                .andRespond(withSuccess("{\"ok\":true,\"result\":[]}", MediaType.APPLICATION_JSON));

        client.fetch(4242L);

        server.verify();
    }

    @Test
    void aPrivateTextMessageIsParsed() {
        respond("/getUpdates", "{\"ok\":true,\"result\":[" + update(10, "private", 5000000001L,
                ",\"text\":\"/start abc_DEF-123\"") + "]}");

        List<TelegramUpdate> updates = client.fetch(null);

        assertThat(updates).containsExactly(new TelegramUpdate(10, "5000000001", "private", "/start abc_DEF-123"));
    }

    @Test
    void groupsAndMessagesWithoutTextAreStillReturnedSoTheOffsetCanMoveOn() {
        respond("/getUpdates", "{\"ok\":true,\"result\":[" + update(11, "supergroup", -100123L, ",\"text\":\"hi\"")
                + "," + update(12, "private", 77L, ",\"sticker\":{\"file_id\":\"x\"}")
                + ",{\"update_id\":13,\"edited_message\":{\"message_id\":1}}]}");

        List<TelegramUpdate> updates = client.fetch(null);

        assertThat(updates).containsExactly(
                new TelegramUpdate(11, "-100123", "supergroup", "hi"),
                new TelegramUpdate(12, "77", "private", null),
                new TelegramUpdate(13, null, null, null));
    }

    @Test
    void unicodeTextSurvives() {
        respond("/getUpdates", "{\"ok\":true,\"result\":[" + update(14, "private", 1L, ",\"text\":\"नमस्ते 😀\"")
                + "]}");

        assertThat(client.fetch(null).get(0).text()).isEqualTo("नमस्ते 😀");
    }

    // --- the other two calls ---

    @Test
    void deleteWebhookKeepsThePendingUpdates() {
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/deleteWebhook"))
                .andExpect(request -> assertThat(bodyOf(request)).contains("\"drop_pending_updates\":false"))
                .andRespond(withSuccess("{\"ok\":true,\"result\":true}", MediaType.APPLICATION_JSON));

        client.prepare();

        server.verify();
    }

    @Test
    void replySendsPlainTextToTheChat() {
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/sendMessage"))
                .andExpect(request -> assertThat(bodyOf(request)).contains("\"chat_id\":\"555\"")
                        .contains("\"text\":\"Hello <b>there</b>\"").doesNotContain("parse_mode"))
                .andRespond(withSuccess("{\"ok\":true,\"result\":{}}", MediaType.APPLICATION_JSON));

        client.reply("555", "Hello <b>there</b>");

        server.verify();
    }

    // --- every failure has a fixed message, a kind, no cause and no token ---

    private TelegramApiException failure(Runnable call) {
        TelegramApiException[] caught = new TelegramApiException[1];
        assertThatThrownBy(call::run).isInstanceOfSatisfying(TelegramApiException.class, e -> caught[0] = e);
        return caught[0];
    }

    @Test
    void http409IsAConflictWithTelegramsOwnDescription() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.CONFLICT)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":false,\"error_code\":409,\"description\":\"Conflict: terminated by other getUpdates request\"}"));

        TelegramApiException e = failure(() -> client.fetch(null));

        assertThat(e.kind()).isEqualTo(TelegramApiException.Kind.CONFLICT);
        assertThat(e).hasMessage("Telegram returned HTTP 409: Conflict: terminated by other getUpdates request")
                .hasNoCause();
    }

    @Test
    void http401And404MeanTheTokenIsWrong() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThat(failure(() -> client.fetch(null)).kind()).isEqualTo(TelegramApiException.Kind.UNAUTHORIZED);
        assertThat(failure(() -> client.fetch(null)).kind()).isEqualTo(TelegramApiException.Kind.UNAUTHORIZED);
    }

    @Test
    void http429CarriesTheRetryAfterOfTelegram() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":false,\"error_code\":429,\"description\":\"Too Many Requests: retry after 7\","
                        + "\"parameters\":{\"retry_after\":7}}"));

        TelegramApiException e = failure(() -> client.fetch(null));

        assertThat(e.kind()).isEqualTo(TelegramApiException.Kind.RATE_LIMITED);
        assertThat(e.retryAfter()).isEqualTo(Duration.ofSeconds(7));
    }

    @Test
    void http429WithoutRetryAfterStillGivesADelay() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThat(failure(() -> client.fetch(null)).retryAfter()).isGreaterThanOrEqualTo(Duration.ofSeconds(1));
    }

    @Test
    void otherHttpErrorsAreAPlainFailure() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":false,\"description\":\"Forbidden: bot was blocked by the user\"}"));

        assertThat(failure(() -> client.fetch(null))).hasMessage("Telegram returned HTTP 502");
        TelegramApiException blocked = failure(() -> client.reply("1", "hi"));
        assertThat(blocked.kind()).isEqualTo(TelegramApiException.Kind.FAILED);
        assertThat(blocked).hasMessage("Telegram returned HTTP 403: Forbidden: bot was blocked by the user");
    }

    @Test
    void aTimeoutAndAConnectionErrorHaveFixedMessagesAndNoCause() {
        server.expect(method(HttpMethod.POST)).andRespond(withException(new SocketTimeoutException(BASE)));
        server.expect(method(HttpMethod.POST)).andRespond(withException(new IOException(BASE)));

        assertThat(failure(() -> client.fetch(null))).hasMessage("Telegram request timed out").hasNoCause();
        assertThat(failure(() -> client.fetch(null))).hasMessage("Telegram request failed").hasNoCause();
    }

    @Test
    void anAnswerThatIsNotOkIsAFailure() {
        respond("/getUpdates", "{\"ok\":false,\"description\":\"nope\"}");
        respond("/getUpdates", "");
        respond("/getUpdates", "<html>");
        respond("/getUpdates", "[1,2]");
        respond("/getUpdates", "{\"ok\":true}");

        for (int i = 0; i < 5; i++) {
            assertThat(failure(() -> client.fetch(null)).kind()).isEqualTo(TelegramApiException.Kind.FAILED);
        }
    }

    @Test
    void theTokenIsRemovedFromTelegramsDescriptionAndTheDescriptionIsCut() {
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":false,\"description\":\"bad " + TOKEN + " " + "x".repeat(400) + "\"}"));

        TelegramApiException e = failure(() -> client.reply("1", "hi"));

        assertThat(e.getMessage()).doesNotContain(TOKEN).contains("***").hasSizeLessThan(260);
    }

    @Test
    void aMissingTokenFailsBeforeAnyRequest() {
        TelegramBotApiClient noToken = new TelegramBotApiClient(RestClient.create(), "  ", Duration.ofSeconds(30));

        TelegramApiException e = failure(() -> noToken.fetch(null));

        assertThat(e.kind()).isEqualTo(TelegramApiException.Kind.NOT_CONFIGURED);
        assertThat(e).hasMessage("TELEGRAM_BOT_TOKEN is not set");
    }

    @Test
    void neitherTheTokenNorTheUrlNorAChatIdNorTextIsEverLogged(CapturedOutput output) {
        respond("/getUpdates", "{\"ok\":true,\"result\":[" + update(20, "private", 999888777L,
                ",\"text\":\"/start SECRET-LINK-TOKEN\"") + "]}");
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.CONFLICT));
        server.expect(method(HttpMethod.POST)).andRespond(withException(new IOException(BASE)));

        client.fetch(null);
        failure(() -> client.fetch(5L));
        failure(() -> client.reply("999888777", "private reply text"));

        assertThat(output.getAll()).doesNotContain(TOKEN).doesNotContain("telegram.test").doesNotContain("999888777")
                .doesNotContain("SECRET-LINK-TOKEN").doesNotContain("private reply text");
    }
}
