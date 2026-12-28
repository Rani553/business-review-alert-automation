package com.reviewalert.telegram;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The Telegram Bot API calls of the linking: {@code getUpdates}, {@code deleteWebhook} and
 * {@code sendMessage}.
 *
 * <p>The bot token travels in the request URL, and Spring's exceptions quote that URL. So, like the
 * alert sender, every failure is turned into a {@link TelegramApiException} with a fixed short
 * message and no cause, and the token is removed from any text that comes from Telegram. This class
 * logs nothing at all: not the URL, not a chat id, not a message text.
 */
public class TelegramBotApiClient implements TelegramUpdateSource, BotReplies {

    private static final int MAX_DESCRIPTION_CHARS = 200;
    private static final int UPDATE_LIMIT = 100;
    private static final Duration DEFAULT_RETRY_AFTER = Duration.ofSeconds(5);

    private final RestClient restClient;
    private final String botToken;
    private final Duration longPoll;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public TelegramBotApiClient(RestClient restClient, String botToken, Duration longPoll) {
        this.restClient = restClient;
        this.botToken = botToken;
        this.longPoll = longPoll;
    }

    @Override
    public void prepare() {
        call("deleteWebhook", Map.of("drop_pending_updates", false));
    }

    @Override
    public List<TelegramUpdate> fetch(Long offset) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        if (offset != null) {
            body.put("offset", offset);
        }
        body.put("timeout", longPoll.toSeconds());
        body.put("limit", UPDATE_LIMIT);
        body.put("allowed_updates", List.of("message"));
        JsonNode result = call("getUpdates", body).path("result");
        if (!result.isArray()) {
            throw new TelegramApiException(TelegramApiException.Kind.FAILED, "Telegram returned an unexpected response");
        }
        List<TelegramUpdate> updates = new ArrayList<>();
        for (JsonNode update : result) {
            updates.add(toUpdate(update));
        }
        return updates;
    }

    @Override
    public void reply(String chatId, String text) {
        call("sendMessage", Map.of("chat_id", chatId, "text", text));
    }

    private static TelegramUpdate toUpdate(JsonNode update) {
        long updateId = update.path("update_id").asLong();
        JsonNode message = update.path("message");
        JsonNode chat = message.path("chat");
        if (!message.isObject() || !chat.path("id").isNumber()) {
            return new TelegramUpdate(updateId, null, null, null);
        }
        String text = message.path("text").isString() ? message.path("text").asString() : null;
        return new TelegramUpdate(updateId, String.valueOf(chat.path("id").asLong()),
                chat.path("type").isString() ? chat.path("type").asString() : null, text);
    }

    /** Returns the parsed answer when Telegram says ok, otherwise throws. */
    private JsonNode call(String method, Map<String, Object> body) {
        if (botToken == null || botToken.isBlank()) {
            throw new TelegramApiException(TelegramApiException.Kind.NOT_CONFIGURED, "TELEGRAM_BOT_TOKEN is not set");
        }
        String answer = post(method, jsonMapper.writeValueAsString(body));
        return checked(answer);
    }

    private String post(String method, String json) {
        try {
            return restClient.post()
                    // Not a "{token}" variable: Spring would encode the ":" in the token as %3A.
                    .uri(uri -> uri.path("/bot" + botToken + "/" + method).build())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(json)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw httpFailure(e);
        } catch (RestClientException e) {
            throw new TelegramApiException(TelegramApiException.Kind.FAILED,
                    isTimeout(e) ? "Telegram request timed out" : "Telegram request failed");
        } catch (RuntimeException e) {
            throw new TelegramApiException(TelegramApiException.Kind.FAILED, "Telegram request failed");
        }
    }

    private JsonNode checked(String text) {
        if (text == null || text.isBlank()) {
            throw new TelegramApiException(TelegramApiException.Kind.FAILED, "Telegram returned an empty response");
        }
        JsonNode root;
        try {
            root = jsonMapper.readTree(text);
        } catch (JacksonException e) {
            throw new TelegramApiException(TelegramApiException.Kind.FAILED, "Telegram returned invalid JSON");
        }
        if (root == null || !root.isObject()) {
            throw new TelegramApiException(TelegramApiException.Kind.FAILED, "Telegram returned an unexpected response");
        }
        if (!(root.path("ok").isBoolean() && root.path("ok").booleanValue())) {
            throw new TelegramApiException(TelegramApiException.Kind.FAILED,
                    "Telegram did not accept the request" + descriptionSuffix(root));
        }
        return root;
    }

    private TelegramApiException httpFailure(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        JsonNode body = parseQuietly(e.getResponseBodyAsString());
        String message = "Telegram returned HTTP " + status + descriptionSuffix(body);
        return switch (status) {
            case 409 -> new TelegramApiException(TelegramApiException.Kind.CONFLICT, message);
            case 401, 404 -> new TelegramApiException(TelegramApiException.Kind.UNAUTHORIZED, message);
            case 429 -> new TelegramApiException(TelegramApiException.Kind.RATE_LIMITED, message, retryAfter(body));
            default -> new TelegramApiException(TelegramApiException.Kind.FAILED, message);
        };
    }

    private static Duration retryAfter(JsonNode body) {
        JsonNode seconds = body.path("parameters").path("retry_after");
        return seconds.isNumber() && seconds.asLong() >= 1 ? Duration.ofSeconds(seconds.asLong()) : DEFAULT_RETRY_AFTER;
    }

    private JsonNode parseQuietly(String body) {
        try {
            JsonNode root = jsonMapper.readTree(body);
            return root == null ? jsonMapper.createObjectNode() : root;
        } catch (RuntimeException e) {
            return jsonMapper.createObjectNode();
        }
    }

    private String descriptionSuffix(JsonNode root) {
        JsonNode description = root.path("description");
        return description.isString() ? ": " + safeText(description.asString()) : "";
    }

    private String safeText(String text) {
        String withoutToken = text.replace(botToken, "***");
        return withoutToken.length() > MAX_DESCRIPTION_CHARS
                ? withoutToken.substring(0, MAX_DESCRIPTION_CHARS) : withoutToken;
    }

    private static boolean isTimeout(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof SocketTimeoutException || t instanceof HttpTimeoutException) {
                return true;
            }
        }
        return false;
    }
}
