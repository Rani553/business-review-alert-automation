package com.reviewalert.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.reviewalert.ApiTestClient;
import com.reviewalert.auth.AuthController;
import com.reviewalert.auth.AuthService;
import com.reviewalert.auth.CurrentOwner;
import com.reviewalert.auth.InMemoryOwnerAccounts;
import com.reviewalert.auth.JwtService;
import com.reviewalert.auth.LoginAttemptLimiter;
import com.reviewalert.auth.MutableClock;
import com.reviewalert.config.ApiErrors;
import com.reviewalert.config.ApiExceptionHandler;
import com.reviewalert.config.JwtConfig;
import com.reviewalert.config.PlaceSearchProperties;
import com.reviewalert.config.SecurityConfig;
import com.reviewalert.provider.FakePlaceSearchProvider;
import com.reviewalert.provider.PlaceResult;
import com.reviewalert.provider.PlaceSearchException;

import tools.jackson.databind.JsonNode;

/** GET /api/places/search through the real security filters, with a fake provider: no network, no key. */
@WebMvcTest(controllers = {PlaceSearchController.class, AuthController.class})
@Import({SecurityConfig.class, JwtConfig.class, JwtService.class, ApiErrors.class, ApiExceptionHandler.class,
    AuthService.class, LoginAttemptLimiter.class, CurrentOwner.class, PlaceSearchService.class,
    PlaceSearchLimiter.class, PlaceSearchApiTest.Beans.class})
@TestPropertySource(properties = "app.jwt.secret=place-search-api-test-secret-0123456789-abcdefghij-0123456789")
@ExtendWith(OutputCaptureExtension.class)
class PlaceSearchApiTest {

    @TestConfiguration
    static class Beans {
        @Bean
        @Primary
        MutableClock testClock() {
            return MutableClock.startingAt("2026-12-28T10:00:00Z");
        }

        @Bean
        InMemoryOwnerAccounts ownerAccounts() {
            return new InMemoryOwnerAccounts();
        }

        @Bean
        FakePlaceSearchProvider placeSearchProvider() {
            return new FakePlaceSearchProvider();
        }

        @Bean
        PlaceSearchProperties placeSearchProperties() {
            return new PlaceSearchProperties(10);
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    FakePlaceSearchProvider provider;

    @Autowired
    MutableClock clock;

    ApiTestClient api;

    @BeforeEach
    void setUp() {
        api = new ApiTestClient(mvc);
        provider.reset();
        provider.results = List.of(new PlaceResult("place-1", "Mashi Biryani World", "Delhi", 4.2, 120));
    }

    @Test
    void returnsTheFiveFieldsOfEachPlace() throws Exception {
        MvcResult result = api.get("/api/places/search?q=Mashi", api.newOwnerToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(200);
        JsonNode first = ApiTestClient.json(result).get(0);
        assertThat(first.propertyNames()).containsExactlyInAnyOrder("placeId", "title", "address", "rating",
                "reviewsCount");
        assertThat(first.get("placeId").asString()).isEqualTo("place-1");
        assertThat(first.get("reviewsCount").asInt()).isEqualTo(120);
    }

    @Test
    void neverReturnsMoreThanFivePlaces() throws Exception {
        provider.results = IntStream.rangeClosed(1, 8)
                .mapToObj(i -> new PlaceResult("p" + i, "T" + i, null, null, null)).toList();

        MvcResult result = api.get("/api/places/search?q=cafe", api.newOwnerToken());

        assertThat(ApiTestClient.json(result)).hasSize(5);
    }

    @Test
    void theSearchTextIsTrimmedBeforeItIsUsed() throws Exception {
        api.get("/api/places/search?q=%20%20Mashi%20Biryani%20", api.newOwnerToken());

        assertThat(provider.lastQuery).isEqualTo("Mashi Biryani");
    }

    @Test
    void theEleventhSearchOfAnOwnerGives429AndNeverReachesTheProvider() throws Exception {
        String token = api.newOwnerToken();
        for (int i = 0; i < 10; i++) {
            assertThat(api.get("/api/places/search?q=cafe", token).getResponse().getStatus()).isEqualTo(200);
        }

        MvcResult blocked = api.get("/api/places/search?q=cafe", token);

        assertThat(blocked.getResponse().getStatus()).isEqualTo(429);
        assertThat(blocked.getResponse().getHeader("Retry-After")).isEqualTo("3600");
        assertThat(ApiTestClient.body(blocked)).isEqualTo(
                "{\"status\":429,\"message\":\"Too many place searches. Try again later.\"}");
        assertThat(provider.calls).isEqualTo(10);
    }

    @Test
    void anotherOwnerHasTheirOwnLimit() throws Exception {
        String first = api.newOwnerToken();
        for (int i = 0; i < 10; i++) {
            api.get("/api/places/search?q=cafe", first);
        }

        assertThat(api.get("/api/places/search?q=cafe", api.newOwnerToken()).getResponse().getStatus())
                .isEqualTo(200);
    }

    @Test
    void theLimitIsOpenAgainAfterAnHour() throws Exception {
        String token = api.newOwnerToken();
        for (int i = 0; i < 10; i++) {
            api.get("/api/places/search?q=cafe", token);
        }
        clock.advance(Duration.ofHours(1));

        assertThat(api.get("/api/places/search?q=cafe", token).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void aRejectedSearchTextIsNotCountedAndNeverReachesTheProvider() throws Exception {
        String token = api.newOwnerToken();
        for (int i = 0; i < 15; i++) {
            assertThat(api.get("/api/places/search?q=ab", token).getResponse().getStatus()).isEqualTo(400);
        }

        assertThat(provider.calls).isZero();
        assertThat(api.get("/api/places/search?q=cafe", token).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    void theSearchTextMustHaveThreeToHundredCharacters() throws Exception {
        String token = api.newOwnerToken();

        assertThat(api.get("/api/places/search?q=abc", token).getResponse().getStatus()).isEqualTo(200);
        assertThat(api.get("/api/places/search?q=" + "a".repeat(100), token).getResponse().getStatus())
                .isEqualTo(200);
        MvcResult tooShort = api.get("/api/places/search?q=%20ab%20", token);
        MvcResult tooLong = api.get("/api/places/search?q=" + "a".repeat(101), token);
        MvcResult missing = api.get("/api/places/search", token);
        MvcResult blank = api.get("/api/places/search?q=%20%20%20%20", token);

        assertThat(tooShort.getResponse().getStatus()).isEqualTo(400);
        assertThat(ApiTestClient.body(tooShort)).isEqualTo(
                "{\"status\":400,\"message\":\"Invalid request\",\"fields\":{\"q\":\"must be 3 to 100 characters\"}}");
        assertThat(tooLong.getResponse().getStatus()).isEqualTo(400);
        assertThat(missing.getResponse().getStatus()).isEqualTo(400);
        assertThat(blank.getResponse().getStatus()).isEqualTo(400);
        assertThat(ApiTestClient.body(tooLong)).doesNotContain("aaaaaaaa");
    }

    @Test
    void aProviderFailureGives502WithAFixedMessageAndNoKey(CapturedOutput output) throws Exception {
        provider.failure = new PlaceSearchException("SerpApi error: bad key super-secret-key");

        MvcResult result = api.get("/api/places/search?q=cafe", api.newOwnerToken());

        assertThat(result.getResponse().getStatus()).isEqualTo(502);
        assertThat(ApiTestClient.body(result))
                .isEqualTo("{\"status\":502,\"message\":\"Place search is unavailable\"}");
        assertThat(output.getAll()).doesNotContain("super-secret-key").doesNotContain("q=cafe");
    }

    @Test
    void aFailedSearchStillCountsBecauseSerpApiMayHaveBilledIt() throws Exception {
        String token = api.newOwnerToken();
        provider.failure = new PlaceSearchException("SerpApi request failed");
        for (int i = 0; i < 10; i++) {
            assertThat(api.get("/api/places/search?q=cafe", token).getResponse().getStatus()).isEqualTo(502);
        }

        assertThat(api.get("/api/places/search?q=cafe", token).getResponse().getStatus()).isEqualTo(429);
    }

    @Test
    void withoutATokenTheAnswerIs401AndNothingIsSearched() throws Exception {
        MvcResult result = api.get("/api/places/search?q=cafe", null);

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(provider.calls).isZero();
    }

    @Test
    void aBadTokenIs401() throws Exception {
        assertThat(api.get("/api/places/search?q=cafe", "not-a-token").getResponse().getStatus()).isEqualTo(401);
    }
}
