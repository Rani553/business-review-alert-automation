package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.reviewalert.ApiTestClient;

import tools.jackson.databind.JsonNode;

/**
 * The business and review API from the outside, through the real security filter chain. The same
 * tests run on an in-memory store (no Docker) and on real PostgreSQL (CI), where the owner scoping
 * of the real queries is proven.
 */
@TestPropertySource(properties = "app.jwt.secret=" + BusinessApiTests.SECRET)
abstract class BusinessApiTests {

    static final String SECRET = "business-api-tests-secret-0123456789-abcdefghij-0123456789";
    static final String NOT_FOUND = "{\"status\":404,\"message\":\"Business not found\"}";
    private static final AtomicInteger NEXT_PLACE = new AtomicInteger();

    @Autowired
    MockMvc mvc;

    ApiTestClient api;

    /** Inserts a business behind the API's back, the way SQL or the prototype did. Returns its id. */
    abstract int seedBusiness(Integer ownerId, String name, String placeId, String chatId, String status);

    /** The status column of a business, whatever the API says. */
    abstract String storedStatus(int id);

    /** Changes the status column behind the API's back, as SQL would. */
    abstract void setStoredStatus(int id, String status);

    /** Puts a review row into the store behind the API back. */
    abstract void seedReview(int businessId, SeededReview review);

    @BeforeEach
    void createClient() {
        api = new ApiTestClient(mvc);
    }

    // --- helpers ---

    static String newPlaceId() {
        return "place-" + NEXT_PLACE.incrementAndGet();
    }

    static String createBody(String placeId, String name) {
        return "{\"placeId\":\"" + placeId + "\",\"businessName\":\"" + name + "\"}";
    }

    int ownerIdOf(String token) throws Exception {
        return ApiTestClient.json(api.get("/api/me", token)).get("id").asInt();
    }

    /** Creates a business through the API and returns its id. */
    int createBusiness(String token, String placeId, String name) throws Exception {
        MvcResult result = api.post("/api/businesses", token, createBody(placeId, name));
        assertThat(result.getResponse().getStatus()).as(ApiTestClient.body(result)).isEqualTo(201);
        return ApiTestClient.json(result).get("id").asInt();
    }

    int status(MvcResult result) {
        return result.getResponse().getStatus();
    }

    // --- create ---

    @Test
    void creatingABusinessGives201AndTheBusiness() throws Exception {
        String token = api.newOwnerToken();

        MvcResult result = api.post("/api/businesses", token, createBody("place-create", "Mashi Biryani World"));

        assertThat(status(result)).isEqualTo(201);
        JsonNode business = ApiTestClient.json(result);
        assertThat(business.propertyNames()).containsExactlyInAnyOrder("id", "businessName", "placeId", "status",
                "telegramConnected", "createdAt");
        assertThat(business.get("businessName").asString()).isEqualTo("Mashi Biryani World");
        assertThat(business.get("placeId").asString()).isEqualTo("place-create");
        assertThat(business.get("status").asString()).isEqualTo("active");
        assertThat(business.get("telegramConnected").asBoolean()).isFalse();
        assertThat(business.get("createdAt").asString()).isNotBlank();
    }

    @Test
    void theNameAndPlaceIdAreTrimmed() throws Exception {
        String token = api.newOwnerToken();

        MvcResult result = api.post("/api/businesses", token, createBody("  place-trim  ", "   My Cafe   "));

        JsonNode business = ApiTestClient.json(result);
        assertThat(business.get("businessName").asString()).isEqualTo("My Cafe");
        assertThat(business.get("placeId").asString()).isEqualTo("place-trim");
    }

    @Test
    void theOwnerStatusAndChatCannotBeChosenInTheBody() throws Exception {
        String token = api.newOwnerToken();
        String body = "{\"placeId\":\"place-sneaky\",\"businessName\":\"Sneaky\",\"ownerId\":999999,"
                + "\"status\":\"paused\",\"telegramChatId\":\"123456\",\"telegram_chat_id\":\"123456\"}";

        MvcResult created = api.post("/api/businesses", token, body);

        JsonNode business = ApiTestClient.json(created);
        assertThat(status(created)).isEqualTo(201);
        assertThat(business.get("status").asString()).isEqualTo("active");
        assertThat(business.get("telegramConnected").asBoolean()).isFalse();
        assertThat(ApiTestClient.json(api.get("/api/businesses/" + business.get("id").asInt(), token))
                .get("status").asString()).isEqualTo("active");
    }

    @Test
    void theSamePlaceTwiceForOneOwnerGives409() throws Exception {
        String token = api.newOwnerToken();
        String placeId = newPlaceId();
        createBusiness(token, placeId, "First");

        MvcResult second = api.post("/api/businesses", token, createBody(" " + placeId + " ", "Second"));

        assertThat(status(second)).isEqualTo(409);
        assertThat(ApiTestClient.body(second))
                .isEqualTo("{\"status\":409,\"message\":\"You already added this place\"}");
        assertThat(ApiTestClient.json(api.get("/api/businesses", token))).hasSize(1);
    }

    @Test
    void aPausedBusinessStillBlocksTheSamePlace() throws Exception {
        String token = api.newOwnerToken();
        String placeId = newPlaceId();
        int id = createBusiness(token, placeId, "First");
        setStoredStatus(id, "paused");

        assertThat(status(api.post("/api/businesses", token, createBody(placeId, "Again")))).isEqualTo(409);
    }

    @Test
    void anotherOwnerCanAddTheSamePlace() throws Exception {
        String placeId = newPlaceId();
        createBusiness(api.newOwnerToken(), placeId, "Owner one");

        MvcResult result = api.post("/api/businesses", api.newOwnerToken(), createBody(placeId, "Owner two"));

        assertThat(status(result)).isEqualTo(201);
    }

    @Test
    void invalidBodiesGive400WithTheFieldAndNeverTheValue() throws Exception {
        String token = api.newOwnerToken();
        String longName = "n".repeat(151);
        String longPlace = "p".repeat(256);

        MvcResult noName = api.post("/api/businesses", token, "{\"placeId\":\"place-x\"}");
        MvcResult blankName = api.post("/api/businesses", token, createBody("place-x", "   "));
        MvcResult tooLongName = api.post("/api/businesses", token, createBody("place-x", longName));
        MvcResult noPlace = api.post("/api/businesses", token, "{\"businessName\":\"Cafe\"}");
        MvcResult blankPlace = api.post("/api/businesses", token, createBody("  ", "Cafe"));
        MvcResult tooLongPlace = api.post("/api/businesses", token, createBody(longPlace, "Cafe"));
        MvcResult notJson = api.post("/api/businesses", token, "this is not json");

        assertThat(ApiTestClient.body(noName)).isEqualTo(
                "{\"status\":400,\"message\":\"Invalid request\",\"fields\":{\"businessName\":\"is required\"}}");
        assertThat(ApiTestClient.body(blankName)).contains("\"businessName\":\"is required\"");
        assertThat(ApiTestClient.body(tooLongName))
                .contains("\"businessName\":\"must be at most 150 characters\"").doesNotContain(longName);
        assertThat(ApiTestClient.body(noPlace)).contains("\"placeId\":\"is required\"");
        assertThat(ApiTestClient.body(blankPlace)).contains("\"placeId\":\"is required\"");
        assertThat(ApiTestClient.body(tooLongPlace))
                .contains("\"placeId\":\"must be at most 255 characters\"").doesNotContain(longPlace);
        for (MvcResult result : new MvcResult[] {noName, blankName, tooLongName, noPlace, blankPlace, tooLongPlace,
            notJson}) {
            assertThat(status(result)).isEqualTo(400);
        }
        assertThat(ApiTestClient.json(api.get("/api/businesses", token))).isEmpty();
    }

    @Test
    void aNameOf150CharactersIsAccepted() throws Exception {
        String token = api.newOwnerToken();

        assertThat(status(api.post("/api/businesses", token, createBody(newPlaceId(), "n".repeat(150)))))
                .isEqualTo(201);
    }

    // --- list and get ---

    @Test
    void theListHasOnlyMyBusinessesNewestFirst() throws Exception {
        String token = api.newOwnerToken();
        int first = createBusiness(token, newPlaceId(), "First");
        int second = createBusiness(token, newPlaceId(), "Second");
        createBusiness(api.newOwnerToken(), newPlaceId(), "Someone else");

        JsonNode list = ApiTestClient.json(api.get("/api/businesses", token));

        assertThat(list).hasSize(2);
        assertThat(list.get(0).get("id").asInt()).isEqualTo(second);
        assertThat(list.get(1).get("id").asInt()).isEqualTo(first);
    }

    @Test
    void aNewOwnerHasAnEmptyList() throws Exception {
        MvcResult result = api.get("/api/businesses", api.newOwnerToken());

        assertThat(status(result)).isEqualTo(200);
        assertThat(ApiTestClient.body(result)).isEqualTo("[]");
    }

    @Test
    void gettingMyBusinessGivesItsFields() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, "place-get", "Get Me");

        MvcResult result = api.get("/api/businesses/" + id, token);

        assertThat(status(result)).isEqualTo(200);
        JsonNode business = ApiTestClient.json(result);
        assertThat(business.get("id").asInt()).isEqualTo(id);
        assertThat(business.get("businessName").asString()).isEqualTo("Get Me");
        assertThat(business.get("placeId").asString()).isEqualTo("place-get");
    }

    @Test
    void aBusinessThatDoesNotExistGives404() throws Exception {
        MvcResult result = api.get("/api/businesses/999999", api.newOwnerToken());

        assertThat(status(result)).isEqualTo(404);
        assertThat(ApiTestClient.body(result)).isEqualTo(NOT_FOUND);
    }

    @Test
    void anotherOwnersBusinessGivesTheSame404AsOneThatDoesNotExist() throws Exception {
        int id = createBusiness(api.newOwnerToken(), newPlaceId(), "Not yours");
        String stranger = api.newOwnerToken();

        MvcResult foreign = api.get("/api/businesses/" + id, stranger);
        MvcResult missing = api.get("/api/businesses/999999", stranger);

        assertThat(status(foreign)).isEqualTo(404);
        assertThat(ApiTestClient.body(foreign)).isEqualTo(ApiTestClient.body(missing));
        assertThat(foreign.getResponse().getContentType()).isEqualTo(missing.getResponse().getContentType());
    }

    @Test
    void aBusinessWithoutAnOwnerIsInvisibleToEveryone() throws Exception {
        int id = seedBusiness(null, "Prototype", newPlaceId(), "555", "active");

        assertThat(ApiTestClient.body(api.get("/api/businesses/" + id, api.newOwnerToken()))).isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.json(api.get("/api/businesses", api.newOwnerToken()))).isEmpty();
    }

    @Test
    void anIdThatIsNotANumberGives400() throws Exception {
        assertThat(status(api.get("/api/businesses/abc", api.newOwnerToken()))).isEqualTo(400);
    }

    // --- pause, resume, delete ---

    static String statusBody(String status) {
        return "{\"status\":\"" + status + "\"}";
    }

    @Test
    void aBusinessCanBePausedAndResumed() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Pause Me");

        MvcResult paused = api.patch("/api/businesses/" + id, token, statusBody("paused"));

        assertThat(status(paused)).isEqualTo(200);
        assertThat(ApiTestClient.json(paused).get("status").asString()).isEqualTo("paused");
        assertThat(storedStatus(id)).isEqualTo("paused");
        assertThat(ApiTestClient.json(api.get("/api/businesses/" + id, token)).get("status").asString())
                .isEqualTo("paused");

        MvcResult resumed = api.patch("/api/businesses/" + id, token, statusBody("active"));

        assertThat(status(resumed)).isEqualTo(200);
        assertThat(ApiTestClient.json(resumed).get("status").asString()).isEqualTo("active");
        assertThat(storedStatus(id)).isEqualTo("active");
    }

    @Test
    void pausingGivesTheSameFieldsAsGetting() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Same Fields");

        JsonNode patched = ApiTestClient.json(api.patch("/api/businesses/" + id, token, statusBody("paused")));

        assertThat(patched.propertyNames()).containsExactlyInAnyOrder("id", "businessName", "placeId", "status",
                "telegramConnected", "createdAt");
    }

    @Test
    void aPausedBusinessStillShowsInTheList() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Paused but listed");
        api.patch("/api/businesses/" + id, token, statusBody("paused"));

        JsonNode list = ApiTestClient.json(api.get("/api/businesses", token));

        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("status").asString()).isEqualTo("paused");
    }

    @Test
    void onlyActiveAndPausedAreAcceptedAsAStatus() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Strict");
        String message = "{\"status\":400,\"message\":\"Invalid request\","
                + "\"fields\":{\"status\":\"must be active or paused\"}}";

        for (String body : new String[] {statusBody("deleted"), statusBody("PAUSED"), statusBody("whatever"),
            statusBody(""), "{\"status\":null}", "{}", "{\"status\":5}"}) {
            MvcResult result = api.patch("/api/businesses/" + id, token, body);
            assertThat(status(result)).as(body).isEqualTo(400);
            assertThat(ApiTestClient.body(result)).as(body).contains("\"status\":\"");
        }
        assertThat(ApiTestClient.body(api.patch("/api/businesses/" + id, token, statusBody("deleted"))))
                .isEqualTo(message);
        assertThat(status(api.patch("/api/businesses/" + id, token, "not json"))).isEqualTo(400);
        assertThat(storedStatus(id)).isEqualTo("active");
    }

    @Test
    void patchChangesNothingButTheStatus() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, "place-patch-only", "Original Name");
        String body = "{\"status\":\"paused\",\"businessName\":\"Renamed\",\"placeId\":\"other\","
                + "\"ownerId\":999999,\"telegramChatId\":\"123\"}";

        JsonNode patched = ApiTestClient.json(api.patch("/api/businesses/" + id, token, body));

        assertThat(patched.get("businessName").asString()).isEqualTo("Original Name");
        assertThat(patched.get("placeId").asString()).isEqualTo("place-patch-only");
        assertThat(patched.get("telegramConnected").asBoolean()).isFalse();
    }

    @Test
    void deletingGives204AndTheBusinessIsGone() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Delete Me");

        MvcResult deleted = api.delete("/api/businesses/" + id, token);

        assertThat(status(deleted)).isEqualTo(204);
        assertThat(ApiTestClient.body(deleted)).isEmpty();
        assertThat(storedStatus(id)).isEqualTo("deleted");
        assertThat(ApiTestClient.body(api.get("/api/businesses/" + id, token))).isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.json(api.get("/api/businesses", token))).isEmpty();
    }

    @Test
    void aDeletedBusinessCannotBeReachedAnyMoreByItsOwner() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Gone");
        api.delete("/api/businesses/" + id, token);

        assertThat(ApiTestClient.body(api.delete("/api/businesses/" + id, token))).isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.body(api.patch("/api/businesses/" + id, token, statusBody("active"))))
                .isEqualTo(NOT_FOUND);
        assertThat(storedStatus(id)).isEqualTo("deleted");
    }

    @Test
    void afterADeleteTheSamePlaceCanBeAddedAgainAsANewBusiness() throws Exception {
        String token = api.newOwnerToken();
        String placeId = newPlaceId();
        int old = createBusiness(token, placeId, "Old");
        api.delete("/api/businesses/" + old, token);

        int fresh = createBusiness(token, placeId, "Fresh");

        assertThat(fresh).isNotEqualTo(old);
        assertThat(storedStatus(old)).isEqualTo("deleted");
        assertThat(ApiTestClient.json(api.get("/api/businesses", token))).hasSize(1);
    }

    @Test
    void patchAndDeleteOfAnUnknownBusinessGive404() throws Exception {
        String token = api.newOwnerToken();

        assertThat(ApiTestClient.body(api.patch("/api/businesses/999999", token, statusBody("paused"))))
                .isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.body(api.delete("/api/businesses/999999", token))).isEqualTo(NOT_FOUND);
    }

    // --- reviews ---

    static final Instant DAY1 = Instant.parse("2026-12-01T09:00:00Z");

    static Instant day(int n) {
        return DAY1.plusSeconds(86400L * (n - 1));
    }

    List<String> reviewers(JsonNode page) {
        List<String> names = new ArrayList<>();
        page.get("items").forEach(item -> names.add(item.get("reviewerName").asString()));
        return names;
    }

    @Test
    void aBusinessWithoutReviewsHasAnEmptyFirstPage() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "No reviews yet");

        MvcResult result = api.get("/api/businesses/" + id + "/reviews", token);

        assertThat(status(result)).isEqualTo(200);
        assertThat(ApiTestClient.body(result))
                .isEqualTo("{\"items\":[],\"page\":0,\"size\":20,\"totalElements\":0,\"totalPages\":0}");
    }

    @Test
    void aReviewShowsExactlyTheSpecFields() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Fields");
        seedReview(id, new SeededReview("Asha", 1, "Cold food", "Negative", 9, "Sorry about that", true,
                Instant.parse("2026-12-05T10:15:30Z"), day(6)));

        JsonNode item = ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews", token)).get("items").get(0);

        assertThat(item.propertyNames()).containsExactlyInAnyOrder("reviewerName", "rating", "text", "sentiment",
                "severity", "suggestedReply", "alerted", "reviewedAt");
        assertThat(item.get("reviewerName").asString()).isEqualTo("Asha");
        assertThat(item.get("rating").asInt()).isEqualTo(1);
        assertThat(item.get("text").asString()).isEqualTo("Cold food");
        assertThat(item.get("sentiment").asString()).isEqualTo("Negative");
        assertThat(item.get("severity").asInt()).isEqualTo(9);
        assertThat(item.get("suggestedReply").asString()).isEqualTo("Sorry about that");
        assertThat(item.get("alerted").asBoolean()).isTrue();
        assertThat(Instant.parse(item.get("reviewedAt").asString())).isEqualTo(Instant.parse("2026-12-05T10:15:30Z"));
    }

    @Test
    void aBaselineReviewShowsNullsForWhatWasNeverAnalysed() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Baseline");
        seedReview(id, new SeededReview("Old Timer", 5, "Great", "Positive", null, null, false, null, day(2)));

        JsonNode item = ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews", token)).get("items").get(0);

        assertThat(item.get("severity").isNull()).isTrue();
        assertThat(item.get("suggestedReply").isNull()).isTrue();
        assertThat(item.get("reviewedAt").isNull()).isTrue();
        assertThat(item.get("alerted").asBoolean()).isFalse();
    }

    @Test
    void reviewsAreNewestFirstByReviewDateThenSaveTimeWithUndatedOnesLast() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Order");
        seedReview(id, SeededReview.at("R1 reviewed day3", day(3), day(20)));
        seedReview(id, SeededReview.at("R2 reviewed day5 saved day11", day(5), day(11)));
        seedReview(id, SeededReview.at("R3 undated saved day10", null, day(10)));
        seedReview(id, SeededReview.at("R4 undated saved day9", null, day(9)));
        seedReview(id, SeededReview.at("R5 reviewed day5 saved day12", day(5), day(12)));

        JsonNode page = ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews", token));

        assertThat(reviewers(page)).containsExactly("R5 reviewed day5 saved day12", "R2 reviewed day5 saved day11",
                "R1 reviewed day3", "R3 undated saved day10", "R4 undated saved day9");
    }

    @Test
    void pagesDoNotOverlapAndTheTotalsAreRight() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Paging");
        for (int n = 1; n <= 7; n++) {
            seedReview(id, SeededReview.at("review " + n, day(n), day(n)));
        }

        JsonNode first = ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews?page=0&size=3", token));
        JsonNode second = ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews?page=1&size=3", token));
        JsonNode third = ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews?page=2&size=3", token));
        JsonNode beyond = ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews?page=3&size=3", token));

        assertThat(reviewers(first)).containsExactly("review 7", "review 6", "review 5");
        assertThat(reviewers(second)).containsExactly("review 4", "review 3", "review 2");
        assertThat(reviewers(third)).containsExactly("review 1");
        assertThat(beyond.get("items")).isEmpty();
        assertThat(first.get("page").asInt()).isZero();
        assertThat(first.get("size").asInt()).isEqualTo(3);
        assertThat(first.get("totalElements").asInt()).isEqualTo(7);
        assertThat(first.get("totalPages").asInt()).isEqualTo(3);
        assertThat(beyond.get("totalElements").asInt()).isEqualTo(7);
    }

    @Test
    void theSizeDefaultsTo20AndMayBe50() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Sizes");
        for (int n = 1; n <= 55; n++) {
            seedReview(id, SeededReview.at("review " + n, day(1).plusSeconds(n), day(1)));
        }

        JsonNode byDefault = ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews", token));
        JsonNode biggest = ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews?size=50", token));

        assertThat(byDefault.get("items")).hasSize(20);
        assertThat(byDefault.get("size").asInt()).isEqualTo(20);
        assertThat(biggest.get("items")).hasSize(50);
        assertThat(biggest.get("totalPages").asInt()).isEqualTo(2);
    }

    @Test
    void aBadPageOrSizeGives400WithOurOwnMessage() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Bad paging");
        String path = "/api/businesses/" + id + "/reviews";

        assertThat(ApiTestClient.body(api.get(path + "?size=51", token))).isEqualTo(
                "{\"status\":400,\"message\":\"Invalid request\",\"fields\":{\"size\":\"must be 1 to 50\"}}");
        assertThat(status(api.get(path + "?size=0", token))).isEqualTo(400);
        assertThat(status(api.get(path + "?size=-5", token))).isEqualTo(400);
        assertThat(ApiTestClient.body(api.get(path + "?page=-1", token))).isEqualTo(
                "{\"status\":400,\"message\":\"Invalid request\",\"fields\":{\"page\":\"must be 0 or more\"}}");
        assertThat(status(api.get(path + "?page=abc", token))).isEqualTo(400);
        assertThat(status(api.get(path + "?size=abc", token))).isEqualTo(400);
    }

    @Test
    void reviewsOfOtherBusinessesAreNotMixedIn() throws Exception {
        String token = api.newOwnerToken();
        int mine = createBusiness(token, newPlaceId(), "Mine");
        int other = createBusiness(token, newPlaceId(), "Also mine");
        seedReview(mine, SeededReview.at("for mine", day(1), day(1)));
        seedReview(other, SeededReview.at("for other", day(2), day(2)));

        assertThat(reviewers(ApiTestClient.json(api.get("/api/businesses/" + mine + "/reviews", token))))
                .containsExactly("for mine");
    }

    @Test
    void thereIsNoReviewListForABusinessOfSomeoneElseOrOneThatIsMissingOrDeleted() throws Exception {
        String owner = api.newOwnerToken();
        int id = createBusiness(owner, newPlaceId(), "Private");
        seedReview(id, SeededReview.at("secret review", day(1), day(1)));
        int deleted = createBusiness(owner, newPlaceId(), "Deleted");
        seedReview(deleted, SeededReview.at("old review", day(1), day(1)));
        api.delete("/api/businesses/" + deleted, owner);
        String stranger = api.newOwnerToken();

        MvcResult foreign = api.get("/api/businesses/" + id + "/reviews", stranger);

        assertThat(status(foreign)).isEqualTo(404);
        assertThat(ApiTestClient.body(foreign)).isEqualTo(NOT_FOUND).doesNotContain("secret review");
        assertThat(ApiTestClient.body(api.get("/api/businesses/999999/reviews", stranger))).isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.body(api.get("/api/businesses/" + deleted + "/reviews", owner)))
                .isEqualTo(NOT_FOUND);
    }

    // --- without a token ---

    @Test
    void withoutATokenEveryBusinessEndpointGives401() throws Exception {
        String unauthorised = "{\"status\":401,\"message\":\"Authentication required\"}";

        for (MvcResult result : new MvcResult[] {api.post("/api/businesses", null, createBody("p", "n")),
            api.get("/api/businesses", null), api.get("/api/businesses/1", null),
            api.patch("/api/businesses/1", null, statusBody("paused")), api.delete("/api/businesses/1", null),
            api.get("/api/businesses/1/reviews", null)}) {
            assertThat(status(result)).isEqualTo(401);
            assertThat(ApiTestClient.body(result)).isEqualTo(unauthorised);
        }
    }
}
