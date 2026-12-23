package com.reviewalert.provider;

import java.util.List;

import org.springframework.web.client.RestClient;

import com.reviewalert.review.ReviewData;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Reads the first page of the newest reviews from SerpApi `google_maps_reviews`. */
public class SerpApiReviewProvider implements ReviewProvider {

    private final RestClient restClient;
    private final String apiKey;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public SerpApiReviewProvider(RestClient restClient, String apiKey) {
        this.restClient = restClient;
        this.apiKey = apiKey;
    }

    @Override
    public List<ReviewData> fetchNewestReviews(String placeId) {
        String body = requestFirstPage(placeId);
        JsonNode root = jsonMapper.readTree(body);
        return SerpApiReviewMapper.map(root);
    }

    private String requestFirstPage(String placeId) {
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
    }
}
