package com.reviewalert.alert;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Sends one alert with the Telegram Bot API {@code sendMessage}, as plain text.
 *
 * <p>The bot token travels in the request URL, and Spring's exceptions quote that URL. So every
 * failure is turned into an {@link AlertDeliveryException} with a fixed short message and no
 * cause, and the token is removed from any text that comes from Telegram. The log has only the
 * chat id and the reason, never the message text.
 */
public class TelegramAlertSender implements AlertSender {

    private static final Logger log = LoggerFactory.getLogger(TelegramAlertSender.class);
    private static final int MAX_DESCRIPTION_CHARS = 200;

    private final RestClient restClient;
    private final String botToken;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public TelegramAlertSender(RestClient restClient, String botToken) {
        this.restClient = restClient;
        this.botToken = botToken;
    }

    @Override
    public void send(String chatId, AlertMessage message) {
        if (chatId == null || chatId.isBlank()) {
            throw failed(chatId, "Chat id is empty");
        }
        if (botToken == null || botToken.isBlank()) {
            throw failed(chatId, "TELEGRAM_BOT_TOKEN is not set");
        }
        String reason = rejectionReason(post(chatId, message));
        if (reason != null) {
            throw failed(chatId, reason);
        }
    }

    /** Returns the response, or throws a delivery exception when the request itself failed. */
    private ResponseEntity<String> post(String chatId, AlertMessage message) {
        String body = jsonMapper.writeValueAsString(
                Map.of("chat_id", chatId, "text", AlertTextFormatter.format(message)));
        try {
            return restClient.post()
                    // Not a "{token}" variable: Spring would encode the ":" in the token as %3A.
                    .uri(uri -> uri.path("/bot" + botToken + "/sendMessage").build())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toEntity(String.class);
        } catch (RestClientResponseException e) {
            throw failed(chatId, "Telegram returned HTTP " + e.getStatusCode().value()
                    + descriptionSuffix(e.getResponseBodyAsString()));
        } catch (ResourceAccessException e) {
            throw failed(chatId, isTimeout(e) ? "Telegram request timed out" : "Telegram request failed");
        } catch (RuntimeException e) {
            throw failed(chatId, "Telegram request failed");
        }
    }

    /** Success is HTTP 200 with {@code "ok": true}. Returns null on success, else the reason it was not accepted. */
    private String rejectionReason(ResponseEntity<String> response) {
        if (response.getStatusCode().value() != 200) {
            return "Telegram returned HTTP " + response.getStatusCode().value();
        }
        String text = response.getBody();
        if (text == null || text.isBlank()) {
            return "Telegram returned an empty response";
        }
        JsonNode root;
        try {
            root = jsonMapper.readTree(text);
        } catch (JacksonException e) {
            return "Telegram returned invalid JSON";
        }
        if (root == null || !root.isObject()) {
            return "Telegram returned an unexpected response";
        }
        if (root.path("ok").isBoolean() && root.path("ok").booleanValue()) {
            return null;
        }
        return "Telegram did not accept the message" + descriptionSuffix(root);
    }

    private AlertDeliveryException failed(String chatId, String reason) {
        log.warn("Telegram alert not delivered to chat {}: {}", chatId, reason);
        return new AlertDeliveryException(reason);
    }

    /** For an HTTP error: adds Telegram's own {@code description} when the body has one. */
    private String descriptionSuffix(String body) {
        try {
            return descriptionSuffix(jsonMapper.readTree(body));
        } catch (RuntimeException e) {
            return "";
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
