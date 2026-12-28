package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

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

    // --- without a token ---

    @Test
    void withoutATokenEveryBusinessEndpointGives401() throws Exception {
        String unauthorised = "{\"status\":401,\"message\":\"Authentication required\"}";

        for (MvcResult result : new MvcResult[] {api.post("/api/businesses", null, createBody("p", "n")),
            api.get("/api/businesses", null), api.get("/api/businesses/1", null),
            api.patch("/api/businesses/1", null, statusBody("paused")), api.delete("/api/businesses/1", null)}) {
            assertThat(status(result)).isEqualTo(401);
            assertThat(ApiTestClient.body(result)).isEqualTo(unauthorised);
        }
    }
}
