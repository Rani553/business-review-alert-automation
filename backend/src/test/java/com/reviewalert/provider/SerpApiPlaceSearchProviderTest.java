package com.reviewalert.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@ExtendWith(OutputCaptureExtension.class)
class SerpApiPlaceSearchProviderTest {

    private static final String API_KEY = "test-key-123";

    private MockRestServiceServer server;
    private SerpApiPlaceSearchProvider provider;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://serpapi.test");
        server = MockRestServiceServer.bindTo(builder).build();
        provider = new SerpApiPlaceSearchProvider(builder.build(), API_KEY);
    }

    private void respondWith(String json) {
        server.expect(method(HttpMethod.GET)).andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }

    private static String localResults(int count) {
        String items = IntStream.rangeClosed(1, count)
                .mapToObj(i -> "{\"place_id\":\"place-" + i + "\",\"title\":\"Cafe " + i
                        + "\",\"address\":\"" + i + " Main Street\",\"rating\":4.5,\"reviews\":" + (i * 10)
                        + ",\"gps_coordinates\":{\"latitude\":1.0},\"phone\":\"+91 99999\"}")
                .collect(Collectors.joining(","));
        return "{\"local_results\":[" + items + "]}";
    }

    @Test
    void sendsTheSearchParametersTheSpecAsksFor() {
        server.expect(method(HttpMethod.GET))
                .andExpect(queryParam("engine", "google_maps"))
                .andExpect(queryParam("type", "search"))
                .andExpect(queryParam("q", "biryani"))
                .andExpect(queryParam("api_key", API_KEY))
                .andRespond(withSuccess(localResults(1), MediaType.APPLICATION_JSON));

        provider.search("biryani");

        server.verify();
    }

    @Test
    void theSearchTextStaysOneValueWhateverItContains() {
        server.expect(method(HttpMethod.GET))
                .andExpect(request -> assertThat(request.getURI().getRawQuery())
                        .contains("q=a%26b%3Dc%2Bd%20%7Bx%7D%20caf%C3%A9&"))
                .andRespond(withSuccess(localResults(1), MediaType.APPLICATION_JSON));

        provider.search("a&b=c+d {x} café");

        server.verify();
    }

    @Test
    void mapsPlaceIdTitleAddressRatingAndReviewCount() {
        respondWith(localResults(1));

        List<PlaceResult> results = provider.search("cafe");

        assertThat(results).containsExactly(new PlaceResult("place-1", "Cafe 1", "1 Main Street", 4.5, 10));
    }

    @Test
    void returnsAtMostFiveResults() {
        respondWith(localResults(8));

        List<PlaceResult> results = provider.search("cafe");

        assertThat(results).extracting(PlaceResult::placeId)
                .containsExactly("place-1", "place-2", "place-3", "place-4", "place-5");
    }

    @Test
    void aResultWithoutAPlaceIdIsSkipped() {
        respondWith("{\"local_results\":[{\"title\":\"No id\"},{\"place_id\":\" \",\"title\":\"Blank id\"},"
                + "{\"place_id\":\"place-ok\",\"title\":\"Fine\"}]}");

        assertThat(provider.search("cafe")).extracting(PlaceResult::placeId).containsExactly("place-ok");
    }

    @Test
    void missingOptionalFieldsBecomeNull() {
        respondWith("{\"local_results\":[{\"place_id\":\"place-1\",\"title\":\"Bare\"}]}");

        assertThat(provider.search("cafe")).containsExactly(new PlaceResult("place-1", "Bare", null, null, null));
    }

    @Test
    void aSingleMatchAnswersWithPlaceResults() {
        respondWith("{\"place_results\":{\"place_id\":\"place-solo\",\"title\":\"Solo\",\"address\":\"1 Road\","
                + "\"rating\":4.0,\"reviews\":7}}");

        assertThat(provider.search("solo")).containsExactly(new PlaceResult("place-solo", "Solo", "1 Road", 4.0, 7));
    }

    @Test
    void noResultsIsAnEmptyList() {
        respondWith("{\"error\":\"Google Maps hasn't returned any results for this query.\"}");

        assertThat(provider.search("zzzzqqq")).isEmpty();
    }

    @Test
    void anEmptyResponseObjectIsAnEmptyList() {
        respondWith("{\"search_metadata\":{\"status\":\"Success\"}}");

        assertThat(provider.search("cafe")).isEmpty();
    }

    @Test
    void anotherErrorBodyThrows() {
        respondWith("{\"error\":\"Invalid API key. Your API key should be here: " + API_KEY + "\"}");

        assertThatThrownBy(() -> provider.search("cafe")).isInstanceOf(PlaceSearchException.class)
                .hasMessageNotContaining(API_KEY);
    }

    @Test
    void anHttpErrorThrowsWithoutTheKeyAndWithoutACause(CapturedOutput output) {
        server.expect(method(HttpMethod.GET)).andRespond(withServerError().body("{\"error\":\"boom " + API_KEY + "\"}")
                .contentType(MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> provider.search("cafe")).isInstanceOf(PlaceSearchException.class)
                .hasMessageContaining("HTTP 500").hasMessageNotContaining(API_KEY).hasNoCause();
        assertThat(output.getAll()).doesNotContain(API_KEY);
    }

    @Test
    void invalidJsonThrows() {
        respondWith("<html>not json</html>");

        assertThatThrownBy(() -> provider.search("cafe")).isInstanceOf(PlaceSearchException.class);
    }

    @Test
    void anEmptyBodyThrows() {
        respondWith("");

        assertThatThrownBy(() -> provider.search("cafe")).isInstanceOf(PlaceSearchException.class);
    }

    @Test
    void aMissingKeyThrowsBeforeAnyRequest() {
        SerpApiPlaceSearchProvider withoutKey = new SerpApiPlaceSearchProvider(RestClient.create(), " ");

        assertThatThrownBy(() -> withoutKey.search("cafe")).isInstanceOf(PlaceSearchException.class)
                .hasMessageContaining("SERPAPI_KEY");
    }

    @Test
    void aBlankQueryThrowsBeforeAnyRequest() {
        assertThatThrownBy(() -> provider.search("  ")).isInstanceOf(PlaceSearchException.class);
        server.verify();
    }

    @Test
    void theSearchTextIsNeverLogged(CapturedOutput output) {
        respondWith(localResults(1));

        provider.search("my secret search text");

        assertThat(output.getAll()).doesNotContain("my secret search text");
    }
}
