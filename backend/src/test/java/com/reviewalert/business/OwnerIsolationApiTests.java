package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.reviewalert.ApiTestClient;

import tools.jackson.databind.JsonNode;

/**
 * What an owner must never be able to do to another owner's business or reviews, what no response
 * may contain, and that the two prototype businesses (given an owner by SQL) work with the API.
 * Runs on the in-memory store and, in CI, on the real queries on PostgreSQL.
 */
abstract class OwnerIsolationApiTests extends BusinessApiTests {

    static final String CHAT_ID = "987654321";
    static final String PROTOTYPE_CHAT_ID = "7001234567";

    /** Deletes an owner behind the API's back, to test a token whose owner no longer exists. */
    abstract void removeOwner(String email);

    /** Gives a business to an owner with SQL, as the manual step for the prototype businesses does. */
    abstract void assignOwner(int businessId, int ownerId);

    private record Answer(int status, String body, String contentType) {
        static Answer of(MvcResult result) throws Exception {
            return new Answer(result.getResponse().getStatus(), ApiTestClient.body(result),
                    result.getResponse().getContentType());
        }
    }

    // --- another owner cannot read, change or delete ---

    @Test
    void anotherOwnerGetsTheSame404ForEveryCallAsForABusinessThatDoesNotExist() throws Exception {
        String owner = api.newOwnerToken();
        int id = createBusiness(owner, newPlaceId(), "Owner A cafe");
        seedReview(id, SeededReview.at("A's customer", day(1), day(1)));
        String stranger = api.newOwnerToken();
        int missing = 999999;

        List<String[]> calls = List.of(new String[] {"GET", ""}, new String[] {"GET", "/reviews"},
                new String[] {"PATCH", ""}, new String[] {"DELETE", ""});
        for (String[] call : calls) {
            Answer foreign = answer(call[0], "/api/businesses/" + id + call[1], stranger);
            Answer unknown = answer(call[0], "/api/businesses/" + missing + call[1], stranger);

            assertThat(foreign.status()).as(call[0] + call[1]).isEqualTo(404);
            assertThat(foreign).as(call[0] + call[1]).isEqualTo(unknown);
            assertThat(foreign.body()).isEqualTo(NOT_FOUND);
        }
    }

    private Answer answer(String method, String path, String token) throws Exception {
        MvcResult result = switch (method) {
            case "GET" -> api.get(path, token);
            case "PATCH" -> api.patch(path, token, statusBody("paused"));
            case "DELETE" -> api.delete(path, token);
            default -> throw new IllegalArgumentException(method);
        };
        return Answer.of(result);
    }

    @Test
    void whatAnotherOwnerTriedChangesNothing() throws Exception {
        String owner = api.newOwnerToken();
        int id = createBusiness(owner, newPlaceId(), "Stays as it is");
        seedReview(id, SeededReview.at("still here", day(1), day(1)));
        String stranger = api.newOwnerToken();

        api.patch("/api/businesses/" + id, stranger, statusBody("paused"));
        api.patch("/api/businesses/" + id, stranger, "{\"status\":\"deleted\",\"businessName\":\"Hijacked\"}");
        api.delete("/api/businesses/" + id, stranger);
        api.post("/api/businesses", stranger, createBody("place-hijack", "Hijack"));

        assertThat(storedStatus(id)).isEqualTo("active");
        JsonNode mine = ApiTestClient.json(api.get("/api/businesses/" + id, owner));
        assertThat(mine.get("businessName").asString()).isEqualTo("Stays as it is");
        assertThat(mine.get("status").asString()).isEqualTo("active");
        assertThat(reviewers(ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews", owner))))
                .containsExactly("still here");
        assertThat(ApiTestClient.json(api.get("/api/businesses", owner))).hasSize(1);
    }

    @Test
    void theListsNeverMix() throws Exception {
        String first = api.newOwnerToken();
        String second = api.newOwnerToken();
        int firstId = createBusiness(first, newPlaceId(), "First owner");
        int secondId = createBusiness(second, newPlaceId(), "Second owner");

        JsonNode firstList = ApiTestClient.json(api.get("/api/businesses", first));
        JsonNode secondList = ApiTestClient.json(api.get("/api/businesses", second));

        assertThat(firstList).hasSize(1);
        assertThat(firstList.get(0).get("id").asInt()).isEqualTo(firstId);
        assertThat(secondList).hasSize(1);
        assertThat(secondList.get(0).get("id").asInt()).isEqualTo(secondId);
    }

    @Test
    void guessingIdsFindsNothingOfSomeoneElse() throws Exception {
        String owner = api.newOwnerToken();
        int last = 0;
        for (int i = 0; i < 3; i++) {
            last = createBusiness(owner, newPlaceId(), "Hidden " + i);
        }
        String stranger = api.newOwnerToken();

        for (int id = 1; id <= last + 5; id++) {
            assertThat(ApiTestClient.body(api.get("/api/businesses/" + id, stranger))).as("id " + id)
                    .isEqualTo(NOT_FOUND);
            assertThat(ApiTestClient.body(api.get("/api/businesses/" + id + "/reviews", stranger))).as("id " + id)
                    .isEqualTo(NOT_FOUND);
        }
    }

    @Test
    void anOwnerIdInTheRequestIsNeverUsed() throws Exception {
        String owner = api.newOwnerToken();
        int ownerId = ownerIdOf(owner);
        int id = createBusiness(owner, newPlaceId(), "Mine alone");
        String stranger = api.newOwnerToken();

        MvcResult listWithParam = api.get("/api/businesses?ownerId=" + ownerId + "&owner_id=" + ownerId, stranger);
        MvcResult getWithParam = api.get("/api/businesses/" + id + "?ownerId=" + ownerId, stranger);
        MvcResult reviewsWithParam = api.get("/api/businesses/" + id + "/reviews?ownerId=" + ownerId, stranger);

        assertThat(ApiTestClient.body(listWithParam)).isEqualTo("[]");
        assertThat(ApiTestClient.body(getWithParam)).isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.body(reviewsWithParam)).isEqualTo(NOT_FOUND);
    }

    @Test
    void aDeletedBusinessOfMineIsNotAnotherOwnersEither() throws Exception {
        String owner = api.newOwnerToken();
        int id = createBusiness(owner, newPlaceId(), "Deleted one");
        api.delete("/api/businesses/" + id, owner);
        String stranger = api.newOwnerToken();

        assertThat(ApiTestClient.body(api.get("/api/businesses/" + id, stranger))).isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.body(api.get("/api/businesses/" + id + "/reviews", stranger))).isEqualTo(NOT_FOUND);
    }

    @Test
    void aTokenOfAnOwnerWhoNoLongerExistsGets401OnEveryBusinessCall() throws Exception {
        String token = api.newOwnerToken();
        removeOwner(api.lastEmail());
        String unauthorised = "{\"status\":401,\"message\":\"Authentication required\"}";

        for (MvcResult result : new MvcResult[] {api.get("/api/businesses", token),
            api.post("/api/businesses", token, createBody(newPlaceId(), "Ghost")),
            api.get("/api/businesses/1", token), api.patch("/api/businesses/1", token, statusBody("paused")),
            api.delete("/api/businesses/1", token), api.get("/api/businesses/1/reviews", token)}) {
            assertThat(status(result)).isEqualTo(401);
            assertThat(ApiTestClient.body(result)).isEqualTo(unauthorised);
        }
    }

    // --- nothing secret in any response ---

    @Test
    void noResponseContainsTheChatIdAHashATokenOrAKey() throws Exception {
        String token = api.newOwnerToken();
        int ownerId = ownerIdOf(token);
        int id = seedBusiness(ownerId, "Connected Cafe", newPlaceId(), CHAT_ID, "active");
        seedReview(id, SeededReview.at("A customer", day(2), day(2)));
        String stranger = api.newOwnerToken();

        List<MvcResult> results = new ArrayList<>();
        results.add(api.get("/api/businesses", token));
        results.add(api.get("/api/businesses/" + id, token));
        results.add(api.get("/api/businesses/" + id + "/reviews", token));
        results.add(api.patch("/api/businesses/" + id, token, statusBody("paused")));
        results.add(api.patch("/api/businesses/" + id, token, statusBody("active")));
        results.add(api.post("/api/businesses", token, createBody(newPlaceId(), "New one")));
        results.add(api.post("/api/businesses", token, createBody(newPlaceId(), "")));
        results.add(api.get("/api/businesses/" + id, stranger));
        results.add(api.get("/api/businesses/" + id + "/reviews", stranger));
        results.add(api.patch("/api/businesses/" + id, stranger, statusBody("paused")));
        results.add(api.delete("/api/businesses/" + id, stranger));
        results.add(api.get("/api/businesses/" + id, null));
        results.add(api.get("/api/businesses/" + id + "/reviews?size=99", token));
        results.add(api.delete("/api/businesses/" + id, token));

        List<String> forbidden = List.of(CHAT_ID, "telegram_chat_id", "telegramchatid", "chat_id", "password", "hash",
                "$2a$", "$2b$", "api_key", "apikey", "secret", SECRET.toLowerCase(Locale.ROOT), "bearer",
                token.toLowerCase(Locale.ROOT), stranger.toLowerCase(Locale.ROOT), "owner_id", "ownerid", "maps_url");
        for (MvcResult result : results) {
            String body = ApiTestClient.body(result).toLowerCase(Locale.ROOT);
            String headers = result.getResponse().getHeaderNames().toString().toLowerCase(Locale.ROOT);
            for (String word : forbidden) {
                assertThat(body).as("body of %s %s", result.getRequest().getMethod(), result.getRequest().getRequestURI())
                        .doesNotContain(word);
            }
            assertThat(headers).doesNotContain("authorization");
        }
    }

    @Test
    void aConnectedBusinessOnlyShowsThatItIsConnected() throws Exception {
        String token = api.newOwnerToken();
        int id = seedBusiness(ownerIdOf(token), "Connected", newPlaceId(), CHAT_ID, "active");
        int blank = seedBusiness(ownerIdOf(token), "Blank chat", newPlaceId(), "  ", "active");
        int none = seedBusiness(ownerIdOf(token), "No chat", newPlaceId(), null, "active");

        assertThat(ApiTestClient.json(api.get("/api/businesses/" + id, token)).get("telegramConnected").asBoolean())
                .isTrue();
        assertThat(ApiTestClient.json(api.get("/api/businesses/" + blank, token)).get("telegramConnected")
                .asBoolean()).isFalse();
        assertThat(ApiTestClient.json(api.get("/api/businesses/" + none, token)).get("telegramConnected")
                .asBoolean()).isFalse();
    }

    // --- the two prototype businesses, given an owner by SQL ---

    @Test
    void aPrototypeBusinessIsInvisibleUntilSqlGivesItAnOwnerThenItWorksWithTheApi() throws Exception {
        String rani = api.newOwnerToken();
        String stranger = api.newOwnerToken();
        String placeId = newPlaceId();
        int id = seedBusiness(null, "Mashi Biryani World", placeId, PROTOTYPE_CHAT_ID, "active");
        seedReview(id, SeededReview.at("aniket thakur", day(3), day(3)));
        seedReview(id, new SeededReview("Old baseline", 5, "Lovely", "Positive", null, null, false, null, day(1)));

        assertThat(ApiTestClient.body(api.get("/api/businesses/" + id, rani))).isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.json(api.get("/api/businesses", rani))).isEmpty();

        assignOwner(id, ownerIdOf(rani));

        JsonNode list = ApiTestClient.json(api.get("/api/businesses", rani));
        assertThat(list).hasSize(1);
        assertThat(list.get(0).get("businessName").asString()).isEqualTo("Mashi Biryani World");
        assertThat(list.get(0).get("placeId").asString()).isEqualTo(placeId);
        assertThat(list.get(0).get("status").asString()).isEqualTo("active");
        assertThat(list.get(0).get("telegramConnected").asBoolean()).isTrue();
        assertThat(list.get(0).get("createdAt").asString()).isNotBlank();
        assertThat(reviewers(ApiTestClient.json(api.get("/api/businesses/" + id + "/reviews", rani))))
                .containsExactly("aniket thakur", "Old baseline");
        assertThat(ApiTestClient.body(api.get("/api/businesses/" + id, stranger))).isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.body(api.get("/api/businesses/" + id + "/reviews", stranger))).isEqualTo(NOT_FOUND);
    }

    @Test
    void pausingAPrototypeBusinessThroughTheApiAndThroughSqlIsTheSame() throws Exception {
        String rani = api.newOwnerToken();
        int id = seedBusiness(ownerIdOf(rani), "Tunday Kababi", newPlaceId(), PROTOTYPE_CHAT_ID, "active");

        api.patch("/api/businesses/" + id, rani, statusBody("paused"));
        assertThat(storedStatus(id)).isEqualTo("paused");

        setStoredStatus(id, "active");
        assertThat(ApiTestClient.json(api.get("/api/businesses/" + id, rani)).get("status").asString())
                .isEqualTo("active");

        setStoredStatus(id, "paused");
        assertThat(ApiTestClient.json(api.get("/api/businesses/" + id, rani)).get("status").asString())
                .isEqualTo("paused");

        api.patch("/api/businesses/" + id, rani, statusBody("active"));
        assertThat(storedStatus(id)).isEqualTo("active");
    }

    @Test
    void addingAPrototypePlaceAgainIsADuplicateForItsOwnerButNotForAnotherOwner() throws Exception {
        String rani = api.newOwnerToken();
        String placeId = newPlaceId();
        seedBusiness(ownerIdOf(rani), "Mashi Biryani World", placeId, PROTOTYPE_CHAT_ID, "active");

        assertThat(status(api.post("/api/businesses", rani, createBody(placeId, "Mashi again")))).isEqualTo(409);
        assertThat(status(api.post("/api/businesses", api.newOwnerToken(), createBody(placeId, "Mashi too"))))
                .isEqualTo(201);
    }

    @Test
    void aPrototypeBusinessStaysActiveForTheSchedulerWhileTheApiOnlyReadsIt() throws Exception {
        String rani = api.newOwnerToken();
        int id = seedBusiness(ownerIdOf(rani), "Mashi Biryani World", newPlaceId(), PROTOTYPE_CHAT_ID, "active");

        api.get("/api/businesses", rani);
        api.get("/api/businesses/" + id, rani);
        api.get("/api/businesses/" + id + "/reviews", rani);

        assertThat(storedStatus(id)).isEqualTo("active");
    }
}
