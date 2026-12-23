package com.reviewalert.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.reviewalert.review.ReviewData;

@ExtendWith(OutputCaptureExtension.class)
class SerpApiReviewProviderTest {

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

    private void respondWith(String json) {
        server.expect(method(HttpMethod.GET)).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    @Test
    void mashiSampleGivesFiveReviewsNewestFirst() {
        respondWith(SampleResponses.load(SampleResponses.MASHI));

        List<ReviewData> reviews = provider.fetchNewestReviews(PLACE_ID);

        assertThat(reviews).hasSize(5);
        ReviewData first = reviews.get(0);
        assertThat(first.reviewerName()).isEqualTo("Shakti Singh Karmacharya");
        assertThat(first.starRating()).isEqualTo(5);
        assertThat(first.isoDate()).isEqualTo(Instant.parse("2026-09-13T14:26:38Z"));
        assertThat(first.reviewId()).isNotBlank();
        ReviewData second = reviews.get(1);
        assertThat(second.reviewerName()).isEqualTo("aniket thakur");
        assertThat(second.starRating()).isEqualTo(1);
        assertThat(second.reviewText()).isNotBlank();
    }

    @Test
    void tundaySampleGivesEightReviewsAndKeepsEmptyText() {
        respondWith(SampleResponses.load(SampleResponses.TUNDAY));

        List<ReviewData> reviews = provider.fetchNewestReviews(PLACE_ID);

        assertThat(reviews).hasSize(8);
        ReviewData first = reviews.get(0);
        assertThat(first.reviewerName()).isEqualTo("rajeev ranjan misra");
        assertThat(first.starRating()).isEqualTo(3);
        assertThat(first.reviewText()).isEmpty();
    }

    @Test
    void requestAsksForNewestFirstOfThePlaceOnTheFirstPage() {
        server.expect(request -> {
            String query = request.getURI().getRawQuery();
            assertThat(request.getURI().getPath()).isEqualTo("/search.json");
            assertThat(query).contains("engine=google_maps_reviews")
                    .contains("place_id=" + PLACE_ID)
                    .contains("sort_by=newestFirst")
                    .contains("hl=en")
                    .contains("api_key=" + API_KEY)
                    .doesNotContain("next_page_token");
        }).andRespond(withSuccess("{\"reviews\":[]}", MediaType.APPLICATION_JSON));

        provider.fetchNewestReviews(PLACE_ID);

        server.verify();
    }

    @Test
    void reviewWithoutUserNameBecomesAnonymous() {
        respondWith("""
                {"reviews":[{"review_id":"r1","rating":4,"iso_date":"2026-01-02T03:04:05Z","snippet":"fine"}]}""");

        List<ReviewData> reviews = provider.fetchNewestReviews(PLACE_ID);

        assertThat(reviews).singleElement().satisfies(review -> {
            assertThat(review.reviewerName()).isEqualTo("Anonymous");
            assertThat(review.reviewText()).isEqualTo("fine");
        });
    }

    @Test
    void reviewWithoutSnippetHasEmptyText() {
        respondWith("""
                {"reviews":[{"review_id":"r1","rating":2,"iso_date":"2026-01-02T03:04:05Z","user":{"name":"Sam"}}]}""");

        assertThat(provider.fetchNewestReviews(PLACE_ID)).singleElement()
                .satisfies(review -> assertThat(review.reviewText()).isEmpty());
    }

    @Test
    void reviewsMissingRequiredFieldsAreSkippedAndOnlyTheFieldNameIsLogged(CapturedOutput output) {
        respondWith("""
                {"reviews":[
                  {"rating":1,"iso_date":"2026-01-02T03:04:05Z","snippet":"SECRET-TEXT-A"},
                  {"review_id":"r2","iso_date":"2026-01-02T03:04:05Z","snippet":"SECRET-TEXT-B"},
                  {"review_id":"r3","rating":1,"snippet":"SECRET-TEXT-C"},
                  {"review_id":"r4","rating":1,"iso_date":"not-a-date","snippet":"SECRET-TEXT-D"},
                  {"review_id":"r5","rating":"five","iso_date":"2026-01-02T03:04:05Z","snippet":"SECRET-TEXT-E"},
                  {"review_id":"ok","rating":1,"iso_date":"2026-01-02T03:04:05Z","snippet":"kept"}
                ]}""");

        List<ReviewData> reviews = provider.fetchNewestReviews(PLACE_ID);

        assertThat(reviews).extracting(ReviewData::reviewId).containsExactly("ok");
        assertThat(output.getOut()).contains("missing or invalid review_id")
                .contains("missing or invalid rating")
                .contains("missing or invalid iso_date")
                .doesNotContain("SECRET-TEXT");
    }

    @Test
    void emptyReviewsListGivesEmptyResult() {
        respondWith("{\"reviews\":[]}");

        assertThat(provider.fetchNewestReviews(PLACE_ID)).isEmpty();
    }

    @Test
    void responseWithoutReviewsFieldGivesEmptyResult() {
        respondWith("{\"search_metadata\":{\"status\":\"Success\"}}");

        assertThat(provider.fetchNewestReviews(PLACE_ID)).isEmpty();
    }
}
