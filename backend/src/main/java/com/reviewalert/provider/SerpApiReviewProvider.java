package com.reviewalert.provider;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.Locale;

import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.reviewalert.review.ReviewData;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads the first page of the newest reviews from SerpApi `google_maps_reviews`.
 *
 * <p>The API key travels in the request URL, and Spring's exceptions quote that URL. So every
 * failure is turned into a {@link ReviewProviderException} with a fixed short message and no
 * cause, and the key is removed from any text that comes from SerpApi.
 */
public class SerpApiReviewProvider implements ReviewProvider {

    private static final int MAX_ERROR_TEXT = 200;

    private final RestClient restClient;
    private final String apiKey;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public SerpApiReviewProvider(RestClient restClient, String apiKey) {
        this.restClient = restClient;
        this.apiKey = apiKey;
    }

    @Override
    public List<ReviewData> fetchNewestReviews(String placeId) {
        if (placeId == null || placeId.isBlank()) {
            throw new ReviewProviderException("Place id is empty");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new ReviewProviderException("SERPAPI_KEY is not set");
        }
        JsonNode root = parse(requestFirstPage(placeId));
        if (isNoResultsError(root)) {
            return List.of();
        }
        failOnErrorField(root);
        return SerpApiReviewMapper.map(root);
    }

    /**
     * SerpApi can report "no results" (for example a new business without reviews) as an
     * `error` body. That is an empty list, not a failure. Every other `error` still fails.
     * The error text is not logged.
     */
    private static boolean isNoResultsError(JsonNode root) {
        if (!root.path("error").isString()) {
            return false;
        }
        String error = root.path("error").asString().replace('’', '\'').toLowerCase(Locale.ROOT);
        return error.contains("hasn't returned any results") || error.contains("no results");
    }

    private String requestFirstPage(String placeId) {
        try {
            return restClient.get()
                    .uri(uri -> uri.path("/search.json")
                            .queryParam("engine", "google_maps_reviews")
                            .queryParam("place_id", placeId)
                            .queryParam("sort_by", "newestFirst")
                            .queryParam("hl", "en")
                            .queryParam("api_key", apiKey)
                            .build())
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new ReviewProviderException("SerpApi returned HTTP " + e.getStatusCode().value()
                    + errorSuffix(e.getResponseBodyAsString()));
        } catch (RestClientException e) {
            throw new ReviewProviderException(
                    isTimeout(e) ? "SerpApi request timed out" : "SerpApi request failed");
        }
    }

    private JsonNode parse(String body) {
        if (body == null || body.isBlank()) {
            throw new ReviewProviderException("SerpApi returned an empty response");
        }
        JsonNode root;
        try {
            root = jsonMapper.readTree(body);
        } catch (JacksonException e) {
            throw new ReviewProviderException("SerpApi returned invalid JSON");
        }
        if (root == null || !root.isObject()) {
            throw new ReviewProviderException("SerpApi returned an unexpected response");
        }
        return root;
    }

    private void failOnErrorField(JsonNode root) {
        if (root.hasNonNull("error")) {
            throw new ReviewProviderException("SerpApi error: " + safeText(root.path("error").asString("")));
        }
    }

    /** For an HTTP error: adds SerpApi's own `error` text when the body has one. */
    private String errorSuffix(String body) {
        try {
            JsonNode error = jsonMapper.readTree(body).path("error");
            return error.isString() ? ": " + safeText(error.asString()) : "";
        } catch (RuntimeException e) {
            return "";
        }
    }

    private String safeText(String text) {
        String withoutKey = text.replace(apiKey, "***");
        return withoutKey.length() > MAX_ERROR_TEXT ? withoutKey.substring(0, MAX_ERROR_TEXT) : withoutKey;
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
