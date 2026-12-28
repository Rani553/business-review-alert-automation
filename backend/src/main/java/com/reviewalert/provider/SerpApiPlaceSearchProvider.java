package com.reviewalert.provider;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Searches Google Maps through SerpApi `google_maps` with `type=search`.
 *
 * <p>The API key travels in the request URL, and Spring's exceptions quote that URL. So every
 * failure is turned into a {@link PlaceSearchException} with a fixed short message and no cause,
 * and the key is removed from any text that comes from SerpApi. The search text is never logged.
 */
public class SerpApiPlaceSearchProvider implements PlaceSearchProvider {

    static final int MAX_RESULTS = 5;
    private static final int MAX_ERROR_TEXT = 200;

    private final RestClient restClient;
    private final String apiKey;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public SerpApiPlaceSearchProvider(RestClient restClient, String apiKey) {
        this.restClient = restClient;
        this.apiKey = apiKey;
    }

    @Override
    public List<PlaceResult> search(String query) {
        if (query == null || query.isBlank()) {
            throw new PlaceSearchException("Search text is empty");
        }
        if (apiKey == null || apiKey.isBlank()) {
            throw new PlaceSearchException("SERPAPI_KEY is not set");
        }
        JsonNode root = parse(request(query));
        if (isNoResultsError(root)) {
            return List.of();
        }
        failOnErrorField(root);
        return map(root);
    }

    private static List<PlaceResult> map(JsonNode root) {
        List<PlaceResult> results = new ArrayList<>();
        JsonNode list = root.path("local_results");
        for (int i = 0; i < list.size() && results.size() < MAX_RESULTS; i++) {
            toPlace(list.get(i), results);
        }
        if (list.isEmpty()) {
            // A search with exactly one match is answered with `place_results` instead.
            toPlace(root.path("place_results"), results);
        }
        return results;
    }

    private static void toPlace(JsonNode node, List<PlaceResult> results) {
        String placeId = text(node.path("place_id"));
        if (placeId == null || placeId.isBlank()) {
            return;
        }
        results.add(new PlaceResult(placeId, text(node.path("title")), text(node.path("address")),
                node.path("rating").isNumber() ? node.path("rating").asDouble() : null,
                node.path("reviews").isNumber() ? node.path("reviews").asInt() : null));
    }

    private static String text(JsonNode node) {
        return node.isString() ? node.asString() : null;
    }

    private String request(String query) {
        try {
            return restClient.get()
                    .uri(uri -> uri.path("/search.json")
                            .queryParam("engine", "google_maps")
                            .queryParam("type", "search")
                            .queryParam("q", "{q}")
                            .queryParam("hl", "en")
                            .queryParam("api_key", "{key}")
                            .build(Map.of("q", query, "key", apiKey)))
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            throw new PlaceSearchException("SerpApi returned HTTP " + e.getStatusCode().value()
                    + errorSuffix(e.getResponseBodyAsString()));
        } catch (RestClientException e) {
            throw new PlaceSearchException(isTimeout(e) ? "SerpApi request timed out" : "SerpApi request failed");
        }
    }

    private JsonNode parse(String body) {
        if (body == null || body.isBlank()) {
            throw new PlaceSearchException("SerpApi returned an empty response");
        }
        JsonNode root;
        try {
            root = jsonMapper.readTree(body);
        } catch (JacksonException e) {
            throw new PlaceSearchException("SerpApi returned invalid JSON");
        }
        if (root == null || !root.isObject()) {
            throw new PlaceSearchException("SerpApi returned an unexpected response");
        }
        return root;
    }

    /** SerpApi reports "no results" as an `error` body. That is an empty list, not a failure. */
    private static boolean isNoResultsError(JsonNode root) {
        if (!root.path("error").isString()) {
            return false;
        }
        String error = root.path("error").asString().replace('’', '\'').toLowerCase(Locale.ROOT);
        return error.contains("hasn't returned any results") || error.contains("no results");
    }

    private void failOnErrorField(JsonNode root) {
        if (root.hasNonNull("error")) {
            throw new PlaceSearchException("SerpApi error: " + safeText(root.path("error").asString("")));
        }
    }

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
