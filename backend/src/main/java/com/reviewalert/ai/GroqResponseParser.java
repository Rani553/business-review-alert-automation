package com.reviewalert.ai;

import com.reviewalert.util.TextCut;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Turns a Groq chat completion into a {@link ReviewAnalysis}. Every problem throws a
 * {@link GroqResponseException} with a fixed reason and no text from the answer.
 */
final class GroqResponseParser {

    static final int MIN_SEVERITY = 1;
    static final int MAX_SEVERITY = 10;
    static final int MAX_REPLY_CHARS = 600;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private GroqResponseParser() {
    }

    /** Reads the whole HTTP body: the answer is in {@code choices[0].message.content}. */
    static ReviewAnalysis parseCompletion(String body) {
        JsonNode root = readObject(body, "empty response", "unexpected response");
        JsonNode content = root.path("choices").path(0).path("message").path("content");
        if (!content.isString()) {
            throw new GroqResponseException("no answer in response");
        }
        return parseAnswer(content.asString());
    }

    /**
     * Reads the model's own answer. The text from the first { to the last } is parsed, which also
     * removes any code fences or sentences around the JSON.
     */
    static ReviewAnalysis parseAnswer(String answer) {
        if (answer == null || answer.isBlank()) {
            throw new GroqResponseException("empty answer");
        }
        int start = answer.indexOf('{');
        int end = answer.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new GroqResponseException("invalid JSON");
        }
        JsonNode json = readObject(answer.substring(start, end + 1), "empty answer", "invalid JSON");
        return new ReviewAnalysis(severityOf(json), replyOf(json), false);
    }

    private static JsonNode readObject(String text, String emptyReason, String notObjectReason) {
        if (text == null || text.isBlank()) {
            throw new GroqResponseException(emptyReason);
        }
        JsonNode node;
        try {
            node = JSON.readTree(text);
        } catch (JacksonException e) {
            throw new GroqResponseException("invalid JSON");
        }
        if (node == null || !node.isObject()) {
            throw new GroqResponseException(notObjectReason);
        }
        return node;
    }

    /** Only a JSON number counts. A decimal is cut to a whole number, then the score is kept within 1 to 10. */
    private static int severityOf(JsonNode json) {
        JsonNode score = json.path("severity_score");
        if (!score.isNumber()) {
            throw new GroqResponseException("missing severity_score");
        }
        double value = score.doubleValue();
        if (value < MIN_SEVERITY) {
            return MIN_SEVERITY;
        }
        if (value > MAX_SEVERITY) {
            return MAX_SEVERITY;
        }
        return (int) value;
    }

    private static String replyOf(JsonNode json) {
        JsonNode reply = json.path("suggested_reply");
        if (!reply.isString() || reply.asString().isBlank()) {
            throw new GroqResponseException("missing suggested_reply");
        }
        return TextCut.cut(reply.asString().strip(), MAX_REPLY_CHARS);
    }
}
