package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.reviewalert.auth.MutableClock;
import com.reviewalert.business.InMemoryOwnerBusinesses;
import com.reviewalert.config.TelegramBotProperties;

/**
 * One whole conversation with no network: the real bot client talks to a mock Telegram, the real
 * loop, handler and link service do the work, and at the end the whole log is searched for secrets.
 */
@ExtendWith(OutputCaptureExtension.class)
class TelegramFlowTest {

    private static final String BOT_TOKEN = "123456:SECRET-bot-token-xyz";
    private static final String BASE = "https://telegram.test/bot" + BOT_TOKEN;
    private static final String CHAT = "5001777123";

    @Test
    void ownerTapsTheLinkAndGetsConnectedWithNothingSecretInTheLog(CapturedOutput output) {
        MutableClock clock = MutableClock.startingAt("2026-12-29T10:00:00Z");
        InMemoryOwnerBusinesses businesses = new InMemoryOwnerBusinesses();
        TelegramLinkService service = new TelegramLinkService(new InMemoryTelegramLinks(businesses),
                new TelegramBotProperties("MyDevBot", null, null), clock);
        int id = businesses.seed(1, "Mashi Biryani World", "place-1", null, "active");
        String link = service.createLink(1, id).deepLink();
        String token = link.substring(link.indexOf("?start=") + "?start=".length());

        RestClient.Builder builder = RestClient.builder().baseUrl("https://telegram.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TelegramBotApiClient client = new TelegramBotApiClient(builder.build(), BOT_TOKEN, Duration.ofSeconds(30));
        List<Integer> firstChecks = new ArrayList<>();
        TelegramUpdateHandler handler = new TelegramUpdateHandler(service, client, firstChecks::add, clock);
        TelegramPollingLoop loop = new TelegramPollingLoop(client, handler::handle, clock, () -> 0, d -> { });

        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/deleteWebhook"))
                .andRespond(withSuccess("{\"ok\":true,\"result\":true}", MediaType.APPLICATION_JSON));
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/getUpdates"))
                .andRespond(withSuccess("{\"ok\":true,\"result\":[{\"update_id\":900,\"message\":{\"message_id\":1,"
                        + "\"chat\":{\"id\":" + CHAT + ",\"type\":\"private\"},\"text\":\"/start " + token + "\"}}]}",
                        MediaType.APPLICATION_JSON));
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/sendMessage"))
                .andExpect(request -> assertThat(((MockClientHttpRequest) request).getBodyAsString())
                        .contains("\"chat_id\":\"" + CHAT + "\"")
                        .contains("Connected to Mashi Biryani World. You will get alerts for new negative reviews here."))
                .andRespond(withSuccess("{\"ok\":true,\"result\":{}}", MediaType.APPLICATION_JSON));
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/getUpdates"))
                .andExpect(request -> assertThat(((MockClientHttpRequest) request).getBodyAsString())
                        .contains("\"offset\":901"))
                .andRespond(withSuccess("{\"ok\":true,\"result\":[]}", MediaType.APPLICATION_JSON));

        loop.step();
        loop.step();

        server.verify();
        assertThat(businesses.chatOf(id)).isEqualTo(CHAT);
        assertThat(firstChecks).containsExactly(id);
        assertThat(output.getAll()).contains("LINKED businessId=" + id).doesNotContain(token).doesNotContain(CHAT)
                .doesNotContain(BOT_TOKEN).doesNotContain("telegram.test").doesNotContain("Mashi Biryani");
    }

    @Test
    void theSameLinkTappedAgainOnlyGetsTheInvalidReply(CapturedOutput output) {
        MutableClock clock = MutableClock.startingAt("2026-12-29T10:00:00Z");
        InMemoryOwnerBusinesses businesses = new InMemoryOwnerBusinesses();
        TelegramLinkService service = new TelegramLinkService(new InMemoryTelegramLinks(businesses),
                new TelegramBotProperties("MyDevBot", null, null), clock);
        int id = businesses.seed(1, "Cafe", "place-2", null, "active");
        String link = service.createLink(1, id).deepLink();
        String token = link.substring(link.indexOf("?start=") + "?start=".length());
        service.link(token, "6000000002");

        RestClient.Builder builder = RestClient.builder().baseUrl("https://telegram.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        TelegramBotApiClient client = new TelegramBotApiClient(builder.build(), BOT_TOKEN, Duration.ofSeconds(30));
        TelegramUpdateHandler handler = new TelegramUpdateHandler(service, client, businessId -> { }, clock);
        TelegramPollingLoop loop = new TelegramPollingLoop(client, handler::handle, clock, () -> 0, d -> { });
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/deleteWebhook"))
                .andRespond(withSuccess("{\"ok\":true,\"result\":true}", MediaType.APPLICATION_JSON));
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/getUpdates"))
                .andRespond(withSuccess("{\"ok\":true,\"result\":[{\"update_id\":1,\"message\":{\"message_id\":1,"
                        + "\"chat\":{\"id\":" + CHAT + ",\"type\":\"private\"},\"text\":\"/start " + token + "\"}}]}",
                        MediaType.APPLICATION_JSON));
        server.expect(method(HttpMethod.POST)).andExpect(requestTo(BASE + "/sendMessage"))
                .andExpect(request -> assertThat(((MockClientHttpRequest) request).getBodyAsString()).contains(
                        "This link is invalid or has expired. Open a new one from your dashboard."))
                .andRespond(withSuccess("{\"ok\":true,\"result\":{}}", MediaType.APPLICATION_JSON));

        loop.step();

        server.verify();
        assertThat(businesses.chatOf(id)).isEqualTo("6000000002");
        assertThat(output.getAll()).doesNotContain(token).doesNotContain(CHAT).doesNotContain(BOT_TOKEN);
    }
}
