package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.reviewalert.ApiTestClient;

import tools.jackson.databind.JsonNode;

/**
 * The Telegram link API from the outside, through the real security filters. The same tests run on
 * the in-memory stores (no Docker) and on PostgreSQL (CI).
 */
@TestPropertySource(properties = {"app.jwt.secret=" + TelegramLinkApiTests.SECRET,
    "app.telegram.bot-username=MyDevBot"})
abstract class TelegramLinkApiTests {

    static final String SECRET = "telegram-link-api-tests-secret-0123456789-abcdefghij-0123456789";
    static final String NOT_FOUND = "{\"status\":404,\"message\":\"Business not found\"}";
    static final String CHAT_ID = "987654321";

    @Autowired
    MockMvc mvc;

    @Autowired
    TelegramLinkService service;

    ApiTestClient api;

    /** Inserts a business behind the API's back and returns its id. */
    abstract int seedBusiness(Integer ownerId, String name, String placeId, String chatId, String status);

    abstract String chatOf(int businessId);

    /** The token hashes stored for a business that are still unused. */
    abstract List<String> openHashes(int businessId);

    @BeforeEach
    void createClient() {
        api = new ApiTestClient(mvc);
    }

    int ownerIdOf(String token) throws Exception {
        return ApiTestClient.json(api.get("/api/me", token)).get("id").asInt();
    }

    int businessOf(String token) throws Exception {
        return seedBusiness(ownerIdOf(token), "Link Cafe", "place-" + System.nanoTime(), null, "active");
    }

    static String tokenFrom(MvcResult result) throws Exception {
        String link = ApiTestClient.json(result).get("deepLink").asString();
        return link.substring(link.indexOf("?start=") + "?start=".length());
    }

    static String sha256(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
    }

    // --- creating a link ---

    @Test
    void anOwnerGetsALinkOnceWithTheDeepLinkAndTheExpiry() throws Exception {
        String owner = api.newOwnerToken();
        int id = businessOf(owner);

        MvcResult result = api.post("/api/businesses/" + id + "/telegram-link", owner, null);

        assertThat(result.getResponse().getStatus()).isEqualTo(201);
        assertThat(result.getResponse().getHeader("Cache-Control")).contains("no-store");
        JsonNode body = ApiTestClient.json(result);
        assertThat(body.propertyNames()).containsExactlyInAnyOrder("deepLink", "expiresAt");
        assertThat(body.get("deepLink").asString()).startsWith("https://t.me/MyDevBot?start=");
        assertThat(tokenFrom(result)).matches("[A-Za-z0-9_-]{32}");
        Instant expires = Instant.parse(body.get("expiresAt").asString());
        assertThat(expires).isAfter(Instant.parse("2020-01-01T00:00:00Z"));
    }

    @Test
    void onlyTheHashOfTheTokenIsStored() throws Exception {
        String owner = api.newOwnerToken();
        int id = businessOf(owner);

        String token = tokenFrom(api.post("/api/businesses/" + id + "/telegram-link", owner, null));

        assertThat(openHashes(id)).containsExactly(sha256(token));
        assertThat(openHashes(id).get(0)).isNotEqualTo(token);
    }

    @Test
    void aSecondLinkReplacesTheFirst() throws Exception {
        String owner = api.newOwnerToken();
        int id = businessOf(owner);
        String first = tokenFrom(api.post("/api/businesses/" + id + "/telegram-link", owner, null));
        String second = tokenFrom(api.post("/api/businesses/" + id + "/telegram-link", owner, null));

        assertThat(first).isNotEqualTo(second);
        assertThat(openHashes(id)).containsExactly(sha256(second));
        assertThat(service.link(first, CHAT_ID)).isEmpty();
        assertThat(service.link(second, CHAT_ID)).isPresent();
    }

    @Test
    void anotherOwnerGetsTheSame404AsForABusinessThatDoesNotExist() throws Exception {
        String owner = api.newOwnerToken();
        int id = businessOf(owner);
        String stranger = api.newOwnerToken();
        int deleted = seedBusiness(ownerIdOf(owner), "Gone", "place-gone-" + System.nanoTime(), null, "deleted");
        int unowned = seedBusiness(null, "Prototype", "place-proto-" + System.nanoTime(), "555", "active");

        MvcResult foreign = api.post("/api/businesses/" + id + "/telegram-link", stranger, null);
        MvcResult missing = api.post("/api/businesses/999999/telegram-link", stranger, null);

        assertThat(foreign.getResponse().getStatus()).isEqualTo(404);
        assertThat(ApiTestClient.body(foreign)).isEqualTo(NOT_FOUND).isEqualTo(ApiTestClient.body(missing));
        assertThat(ApiTestClient.body(api.post("/api/businesses/" + deleted + "/telegram-link", owner, null)))
                .isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.body(api.post("/api/businesses/" + unowned + "/telegram-link", owner, null)))
                .isEqualTo(NOT_FOUND);
        assertThat(openHashes(id)).isEmpty();
    }

    @Test
    void withoutATokenTheAnswerIs401() throws Exception {
        MvcResult result = api.post("/api/businesses/1/telegram-link", null, null);

        assertThat(result.getResponse().getStatus()).isEqualTo(401);
        assertThat(ApiTestClient.body(result)).isEqualTo("{\"status\":401,\"message\":\"Authentication required\"}");
    }

    // --- nothing secret in any answer ---

    @Test
    void noAnswerEverShowsTheChatIdTheTokenItsHashOrTheLinkAgain() throws Exception {
        String owner = api.newOwnerToken();
        int id = businessOf(owner);
        MvcResult created = api.post("/api/businesses/" + id + "/telegram-link", owner, null);
        String token = tokenFrom(created);
        service.link(token, CHAT_ID);

        List<MvcResult> later = List.of(api.get("/api/businesses", owner), api.get("/api/businesses/" + id, owner),
                api.get("/api/businesses/" + id + "/reviews", owner),
                api.patch("/api/businesses/" + id, owner, "{\"status\":\"paused\"}"),
                api.get("/api/me", owner), api.post("/api/businesses/999999/telegram-link", owner, null));

        assertThat(ApiTestClient.json(api.get("/api/businesses/" + id, owner)).get("telegramConnected").asBoolean())
                .isTrue();
        for (MvcResult result : later) {
            String body = ApiTestClient.body(result).toLowerCase(Locale.ROOT);
            assertThat(body).doesNotContain(CHAT_ID).doesNotContain(token.toLowerCase(Locale.ROOT))
                    .doesNotContain(sha256(token)).doesNotContain("telegram_chat_id").doesNotContain("chat_id")
                    .doesNotContain("t.me").doesNotContain("token_hash");
        }
        assertThat(chatOf(id)).isEqualTo(CHAT_ID);
    }

    // --- unlinking ---

    private int linkedBusiness(String owner) throws Exception {
        int id = businessOf(owner);
        String token = tokenFrom(api.post("/api/businesses/" + id + "/telegram-link", owner, null));
        service.link(token, CHAT_ID);
        return id;
    }

    @Test
    void unlinkingGives204ClearsTheChatAndShowsNotConnected() throws Exception {
        String owner = api.newOwnerToken();
        int id = linkedBusiness(owner);

        MvcResult result = api.delete("/api/businesses/" + id + "/telegram", owner);

        assertThat(result.getResponse().getStatus()).isEqualTo(204);
        assertThat(ApiTestClient.body(result)).isEmpty();
        assertThat(chatOf(id)).isNull();
        assertThat(ApiTestClient.json(api.get("/api/businesses/" + id, owner)).get("telegramConnected").asBoolean())
                .isFalse();
    }

    @Test
    void unlinkingAlsoKillsALinkThatWasNotUsedYet() throws Exception {
        String owner = api.newOwnerToken();
        int id = linkedBusiness(owner);
        String open = tokenFrom(api.post("/api/businesses/" + id + "/telegram-link", owner, null));

        api.delete("/api/businesses/" + id + "/telegram", owner);

        assertThat(openHashes(id)).isEmpty();
        assertThat(service.link(open, "6000000002")).isEmpty();
        assertThat(chatOf(id)).isNull();
    }

    @Test
    void unlinkingTwiceIsFine() throws Exception {
        String owner = api.newOwnerToken();
        int id = linkedBusiness(owner);

        assertThat(api.delete("/api/businesses/" + id + "/telegram", owner).getResponse().getStatus()).isEqualTo(204);
        assertThat(api.delete("/api/businesses/" + id + "/telegram", owner).getResponse().getStatus()).isEqualTo(204);
    }

    @Test
    void anotherOwnerCannotUnlinkAndGetsTheSame404() throws Exception {
        String owner = api.newOwnerToken();
        int id = linkedBusiness(owner);
        String stranger = api.newOwnerToken();

        MvcResult foreign = api.delete("/api/businesses/" + id + "/telegram", stranger);
        MvcResult missing = api.delete("/api/businesses/999999/telegram", stranger);

        assertThat(foreign.getResponse().getStatus()).isEqualTo(404);
        assertThat(ApiTestClient.body(foreign)).isEqualTo(NOT_FOUND).isEqualTo(ApiTestClient.body(missing));
        assertThat(chatOf(id)).isEqualTo(CHAT_ID);
    }

    @Test
    void unlinkingADeletedOrUnownedBusinessGives404() throws Exception {
        String owner = api.newOwnerToken();
        int deleted = seedBusiness(ownerIdOf(owner), "Gone", "place-gone-" + System.nanoTime(), CHAT_ID, "deleted");
        int unowned = seedBusiness(null, "Prototype", "place-proto-" + System.nanoTime(), CHAT_ID, "active");

        assertThat(ApiTestClient.body(api.delete("/api/businesses/" + deleted + "/telegram", owner)))
                .isEqualTo(NOT_FOUND);
        assertThat(ApiTestClient.body(api.delete("/api/businesses/" + unowned + "/telegram", owner)))
                .isEqualTo(NOT_FOUND);
        assertThat(chatOf(unowned)).isEqualTo(CHAT_ID);
    }

    @Test
    void unlinkingWithoutATokenGives401() throws Exception {
        assertThat(api.delete("/api/businesses/1/telegram", null).getResponse().getStatus()).isEqualTo(401);
    }
}
