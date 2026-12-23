package com.reviewalert.ai;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import com.reviewalert.review.ReviewData;

import tools.jackson.databind.json.JsonMapper;

/**
 * Asks Groq (an OpenAI-compatible chat completions API) for a severity score and a suggested reply.
 *
 * <p>It never throws for provider problems: any failure gives {@link ReviewAnalysis#fallbackFor}.
 * The warning in the log has only the review id and a fixed reason. It never has the key, the
 * prompt, the review text or the text of an exception, because those can quote them.
 */
public class GroqReplySuggester implements ReplySuggester {

    private static final Logger log = LoggerFactory.getLogger(GroqReplySuggester.class);
    private static final double TEMPERATURE = 0.3;

    private final RestClient restClient;
    private final String model;
    private final String apiKey;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public GroqReplySuggester(RestClient restClient, String model, String apiKey) {
        this.restClient = restClient;
        this.model = model;
        this.apiKey = apiKey;
    }

    @Override
    public ReviewAnalysis analyze(String businessName, ReviewData review) {
        if (apiKey == null || apiKey.isBlank()) {
            return fallback(review, "GROQ_API_KEY is not set");
        }
        try {
            return GroqResponseParser.parseCompletion(requestCompletion(businessName, review));
        } catch (RuntimeException e) {
            return fallback(review, reasonOf(e));
        }
    }

    private String requestCompletion(String businessName, ReviewData review) {
        return restClient.post()
                .uri("/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody(businessName, review))
                .retrieve()
                .body(String.class);
    }

    private String requestBody(String businessName, ReviewData review) {
        return jsonMapper.writeValueAsString(Map.of(
                "model", model,
                "temperature", TEMPERATURE,
                "messages", List.of(
                        Map.of("role", "system", "content", GroqPrompt.SYSTEM_PROMPT),
                        Map.of("role", "user", "content", GroqPrompt.userMessage(businessName, review)))));
    }

    private ReviewAnalysis fallback(ReviewData review, String reason) {
        log.warn("Groq reply not available for review {}: {}. Using the star-based fallback.",
                review.reviewId(), reason);
        return ReviewAnalysis.fallbackFor(review.starRating());
    }

    /** A fixed short reason for the log. Never the exception message, which can quote the request. */
    private static String reasonOf(RuntimeException e) {
        if (e instanceof GroqResponseException) {
            return e.getMessage();
        }
        if (e instanceof RestClientResponseException http) {
            return "HTTP " + http.getStatusCode().value();
        }
        if (e instanceof ResourceAccessException) {
            return isTimeout(e) ? "timed out" : "request failed";
        }
        return "unexpected error";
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
