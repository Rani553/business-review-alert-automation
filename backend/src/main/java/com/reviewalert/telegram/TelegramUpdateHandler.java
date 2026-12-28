package com.reviewalert.telegram;

import java.time.Clock;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.reviewalert.util.TextCut;

/**
 * Handles one update from Telegram: only plain text messages in private chats count. A valid
 * {@code /start <token>} connects the chat to the business of the token; everything else gets a
 * fixed answer or none. It is created only when polling is switched on (see the polling configuration).
 *
 * <p>The log has the outcome and, for a link, the business id. Never the token, the chat id, the
 * message text or the business name.
 */
public class TelegramUpdateHandler {

    static final String INVALID_TOKEN_REPLY =
            "This link is invalid or has expired. Open a new one from your dashboard.";
    static final String HELP_REPLY = "Hi! I send you alerts about new negative Google reviews of your business. "
            + "To connect a business, open its connect link from your dashboard and tap Start here.";
    private static final int MAX_NAME_CHARS = 100;
    private static final int MESSAGES_PER_MINUTE = 10;

    private static final Logger log = LoggerFactory.getLogger(TelegramUpdateHandler.class);

    private final TelegramLinkService links;
    private final BotReplies replies;
    private final FirstCheckTrigger firstCheck;
    private final ChatThrottle throttle;

    public TelegramUpdateHandler(TelegramLinkService links, BotReplies replies, FirstCheckTrigger firstCheck,
            Clock clock) {
        this.links = links;
        this.replies = replies;
        this.firstCheck = firstCheck;
        this.throttle = new ChatThrottle(clock, MESSAGES_PER_MINUTE);
    }

    public HandlerOutcome handle(TelegramUpdate update) {
        if (update.chatId() == null || update.text() == null || !"private".equals(update.chatType())) {
            return HandlerOutcome.IGNORED;
        }
        if (!throttle.tryAcquire(update.chatId())) {
            log.debug("Telegram update: {}", HandlerOutcome.THROTTLED);
            return HandlerOutcome.THROTTLED;
        }
        String[] words = update.text().strip().split("\\s+");
        if (!isStartCommand(words[0]) || words.length == 1) {
            return answer(update.chatId(), HELP_REPLY, HandlerOutcome.HELP);
        }
        if (words.length > 2) {
            return answer(update.chatId(), INVALID_TOKEN_REPLY, HandlerOutcome.INVALID);
        }
        Optional<LinkedBusiness> linked = links.link(words[1], update.chatId());
        if (linked.isEmpty()) {
            return answer(update.chatId(), INVALID_TOKEN_REPLY, HandlerOutcome.INVALID);
        }
        return connected(update.chatId(), linked.get());
    }

    private HandlerOutcome connected(String chatId, LinkedBusiness business) {
        log.info("Telegram link: LINKED businessId={}", business.businessId());
        send(chatId, "Connected to " + displayName(business.businessName())
                + ". You will get alerts for new negative reviews here.");
        if (business.isActive()) {
            firstCheck.trigger(business.businessId());
        }
        return HandlerOutcome.LINKED;
    }

    private HandlerOutcome answer(String chatId, String text, HandlerOutcome outcome) {
        log.info("Telegram link: {}", outcome);
        send(chatId, text);
        return outcome;
    }

    /** A reply that cannot be sent never undoes a link and never stops the loop. */
    private void send(String chatId, String text) {
        try {
            replies.reply(chatId, text);
        } catch (TelegramApiException e) {
            log.warn("Telegram reply not sent: {}", e.kind());
        }
    }

    private static boolean isStartCommand(String word) {
        return word.equals("/start") || word.startsWith("/start@");
    }

    private static String displayName(String name) {
        String safe = name == null ? "" : name;
        return safe.length() > MAX_NAME_CHARS ? TextCut.cut(safe, MAX_NAME_CHARS) + "…" : safe;
    }
}
