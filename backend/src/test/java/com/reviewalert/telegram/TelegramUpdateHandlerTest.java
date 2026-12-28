package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.reviewalert.auth.MutableClock;
import com.reviewalert.business.InMemoryOwnerBusinesses;
import com.reviewalert.config.TelegramBotProperties;

@ExtendWith(OutputCaptureExtension.class)
class TelegramUpdateHandlerTest {

    static final String INVALID = "This link is invalid or has expired. Open a new one from your dashboard.";
    static final String HELP = "Hi! I send you alerts about new negative Google reviews of your business. "
            + "To connect a business, open its connect link from your dashboard and tap Start here.";

    static final class FakeReplies implements BotReplies {
        final List<String> sent = new ArrayList<>();
        RuntimeException failure;

        @Override
        public void reply(String chatId, String text) {
            if (failure != null) {
                throw failure;
            }
            sent.add(chatId + " | " + text);
        }
    }

    static final class FakeFirstCheck implements FirstCheckTrigger {
        final List<Integer> triggered = new ArrayList<>();

        @Override
        public void trigger(int businessId) {
            triggered.add(businessId);
        }
    }

    private final MutableClock clock = MutableClock.startingAt("2026-12-29T10:00:00Z");
    private final FakeReplies replies = new FakeReplies();
    private final FakeFirstCheck firstCheck = new FakeFirstCheck();
    private InMemoryOwnerBusinesses businesses;
    private TelegramLinkService service;
    private TelegramUpdateHandler handler;
    private long nextUpdate = 1;

    @BeforeEach
    void setUp() {
        businesses = new InMemoryOwnerBusinesses();
        service = new TelegramLinkService(new InMemoryTelegramLinks(businesses),
                new TelegramBotProperties("MyDevBot", null, null), clock);
        handler = new TelegramUpdateHandler(service, replies, firstCheck, clock);
    }

    private int business(String name, String status) {
        return businesses.seed(1, name, "place-" + name.hashCode(), null, status);
    }

    private static String tokenOf(CreatedLink link) {
        return link.deepLink().substring(link.deepLink().indexOf("?start=") + "?start=".length());
    }

    private TelegramUpdate message(String chatId, String type, String text) {
        return new TelegramUpdate(nextUpdate++, chatId, type, text);
    }

    private TelegramUpdate privateText(String chatId, String text) {
        return message(chatId, "private", text);
    }

    // --- a good link ---

    @Test
    void aValidTokenConnectsTheChatAndSaysSoInTheExactWords() {
        int id = business("Mashi Biryani World", "active");
        String token = tokenOf(service.createLink(1, id));

        HandlerOutcome outcome = handler.handle(privateText("5001", "/start " + token));

        assertThat(outcome).isEqualTo(HandlerOutcome.LINKED);
        assertThat(replies.sent).containsExactly(
                "5001 | Connected to Mashi Biryani World. You will get alerts for new negative reviews here.");
        assertThat(businesses.chatOf(id)).isEqualTo("5001");
        assertThat(firstCheck.triggered).containsExactly(id);
    }

    @Test
    void theCommandMayCarryTheBotNameAndExtraSpaces() {
        int id = business("Cafe", "active");
        String token = tokenOf(service.createLink(1, id));

        assertThat(handler.handle(privateText("5001", "/start@MyDevBot   " + token + "  "))).isEqualTo(HandlerOutcome.LINKED);
    }

    @Test
    void aPausedBusinessIsLinkedButNotCheckedAtOnce() {
        int id = business("Paused Cafe", "paused");
        String token = tokenOf(service.createLink(1, id));

        handler.handle(privateText("5001", "/start " + token));

        assertThat(businesses.chatOf(id)).isEqualTo("5001");
        assertThat(replies.sent).hasSize(1);
        assertThat(firstCheck.triggered).isEmpty();
    }

    @Test
    void oneChatCanBeLinkedToTwoBusinesses() {
        int first = business("First", "active");
        int second = business("Second", "active");

        handler.handle(privateText("5001", "/start " + tokenOf(service.createLink(1, first))));
        handler.handle(privateText("5001", "/start " + tokenOf(service.createLink(1, second))));

        assertThat(businesses.chatOf(first)).isEqualTo("5001");
        assertThat(businesses.chatOf(second)).isEqualTo("5001");
        assertThat(firstCheck.triggered).containsExactly(first, second);
    }

    @Test
    void aLongBusinessNameIsCutInTheReply() {
        int id = business("N".repeat(150), "active");
        String token = tokenOf(service.createLink(1, id));

        handler.handle(privateText("5001", "/start " + token));

        assertThat(replies.sent.get(0)).isEqualTo("5001 | Connected to " + "N".repeat(100)
                + "…. You will get alerts for new negative reviews here.");
    }

    // --- a link that does not work: always the same words ---

    @Test
    void anUnknownTokenGetsTheInvalidReply() {
        assertThat(handler.handle(privateText("5001", "/start nosuchtoken"))).isEqualTo(HandlerOutcome.INVALID);

        assertThat(replies.sent).containsExactly("5001 | " + INVALID);
        assertThat(firstCheck.triggered).isEmpty();
    }

    @Test
    void aTokenUsedTwiceWorksOnlyTheFirstTime() {
        int id = business("Once", "active");
        String token = tokenOf(service.createLink(1, id));
        handler.handle(privateText("5001", "/start " + token));
        replies.sent.clear();

        HandlerOutcome second = handler.handle(privateText("6002", "/start " + token));

        assertThat(second).isEqualTo(HandlerOutcome.INVALID);
        assertThat(replies.sent).containsExactly("6002 | " + INVALID);
        assertThat(businesses.chatOf(id)).isEqualTo("5001");
        assertThat(firstCheck.triggered).containsExactly(id);
    }

    @Test
    void anExpiredTokenGetsTheInvalidReply() {
        int id = business("Late", "active");
        String token = tokenOf(service.createLink(1, id));
        clock.advance(Duration.ofHours(24));

        assertThat(handler.handle(privateText("5001", "/start " + token))).isEqualTo(HandlerOutcome.INVALID);
        assertThat(replies.sent).containsExactly("5001 | " + INVALID);
        assertThat(businesses.chatOf(id)).isNull();
    }

    @Test
    void aTokenOfADeletedBusinessGetsTheInvalidReply() {
        int id = business("Doomed", "active");
        String token = tokenOf(service.createLink(1, id));
        businesses.setStatus(id, "deleted");

        assertThat(handler.handle(privateText("5001", "/start " + token))).isEqualTo(HandlerOutcome.INVALID);
        assertThat(businesses.chatOf(id)).isNull();
    }

    @Test
    void anOlderLinkStopsWorkingWhenANewOneWasMade() {
        int id = business("Replaced", "active");
        String old = tokenOf(service.createLink(1, id));
        String fresh = tokenOf(service.createLink(1, id));

        assertThat(handler.handle(privateText("5001", "/start " + old))).isEqualTo(HandlerOutcome.INVALID);
        assertThat(handler.handle(privateText("5001", "/start " + fresh))).isEqualTo(HandlerOutcome.LINKED);
    }

    @Test
    void aTokenWithMoreWordsAfterItIsInvalid() {
        int id = business("Words", "active");
        String token = tokenOf(service.createLink(1, id));

        assertThat(handler.handle(privateText("5001", "/start " + token + " please"))).isEqualTo(HandlerOutcome.INVALID);
        assertThat(businesses.chatOf(id)).isNull();
    }

    // --- everything else in a private chat gets the help text ---

    @Test
    void startWithoutATokenAndAnyOtherTextGetTheHelp() {
        for (String text : new String[] {"/start", "/start   ", "hello", "/help", "/startgroup abc", "/starttoken", "  "}) {
            replies.sent.clear();
            assertThat(handler.handle(privateText("5001", text))).as(text).isEqualTo(HandlerOutcome.HELP);
            assertThat(replies.sent).as(text).containsExactly("5001 | " + HELP);
        }
        assertThat(firstCheck.triggered).isEmpty();
    }

    // --- what is ignored without any reply ---

    @Test
    void groupsSupergroupsAndChannelsAreIgnoredEvenWithAValidToken() {
        int id = business("Group target", "active");
        String token = tokenOf(service.createLink(1, id));

        for (String type : new String[] {"group", "supergroup", "channel"}) {
            assertThat(handler.handle(message("-100500", type, "/start " + token))).as(type)
                    .isEqualTo(HandlerOutcome.IGNORED);
        }

        assertThat(replies.sent).isEmpty();
        assertThat(businesses.chatOf(id)).isNull();
        assertThat(handler.handle(privateText("5001", "/start " + token))).isEqualTo(HandlerOutcome.LINKED);
    }

    @Test
    void updatesWithoutATextOrAChatAreIgnored() {
        assertThat(handler.handle(privateText("5001", null))).isEqualTo(HandlerOutcome.IGNORED);
        assertThat(handler.handle(new TelegramUpdate(99, null, null, null))).isEqualTo(HandlerOutcome.IGNORED);
        assertThat(handler.handle(new TelegramUpdate(100, "5001", null, "/start x"))).isEqualTo(HandlerOutcome.IGNORED);

        assertThat(replies.sent).isEmpty();
    }

    // --- a reply that cannot be sent ---

    @Test
    void ifTheReplyFailsTheLinkStaysAndTheFirstCheckStillRuns() {
        int id = business("Reply fails", "active");
        String token = tokenOf(service.createLink(1, id));
        replies.failure = new TelegramApiException(TelegramApiException.Kind.FAILED, "Telegram request failed");

        HandlerOutcome outcome = handler.handle(privateText("5001", "/start " + token));

        assertThat(outcome).isEqualTo(HandlerOutcome.LINKED);
        assertThat(businesses.chatOf(id)).isEqualTo("5001");
        assertThat(firstCheck.triggered).containsExactly(id);
    }

    @Test
    void ifTheHelpReplyFailsNothingIsThrown() {
        replies.failure = new TelegramApiException(TelegramApiException.Kind.FAILED, "Telegram request failed");

        assertThat(handler.handle(privateText("5001", "hello"))).isEqualTo(HandlerOutcome.HELP);
    }

    // --- one chat cannot flood the bot ---

    @Test
    void aChatGetsAtMostTenMessagesHandledPerMinute() {
        for (int i = 0; i < 10; i++) {
            assertThat(handler.handle(privateText("5001", "/start guess" + i))).isEqualTo(HandlerOutcome.INVALID);
        }

        assertThat(handler.handle(privateText("5001", "/start guess11"))).isEqualTo(HandlerOutcome.THROTTLED);
        assertThat(replies.sent).hasSize(10);

        assertThat(handler.handle(privateText("7007", "hello"))).isEqualTo(HandlerOutcome.HELP);

        clock.advance(Duration.ofSeconds(61));
        assertThat(handler.handle(privateText("5001", "hello"))).isEqualTo(HandlerOutcome.HELP);
    }

    // --- logging ---

    @Test
    void theLogShowsOnlyTheOutcomeAndTheBusinessId(CapturedOutput output) {
        int id = business("Secret Name Cafe", "active");
        String token = tokenOf(service.createLink(1, id));

        handler.handle(privateText("5001777", "/start " + token));
        handler.handle(privateText("5001777", "/start " + token));
        handler.handle(privateText("5001777", "hello private words"));
        handler.handle(message("-100500", "group", "group words"));

        assertThat(output.getAll()).contains("LINKED businessId=" + id).contains("INVALID").contains("HELP")
                .doesNotContain(token).doesNotContain("5001777").doesNotContain("-100500")
                .doesNotContain("Secret Name Cafe").doesNotContain("hello private words")
                .doesNotContain("group words");
    }
}
