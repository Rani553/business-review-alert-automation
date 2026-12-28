package com.reviewalert.telegram;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.reviewalert.business.BusinessNotFoundException;
import com.reviewalert.config.TelegramBotProperties;

/**
 * Makes and uses the one-time links that connect a Telegram chat to a business.
 *
 * <p>A token is 24 random bytes, URL-safe base64. Only its SHA-256 hash is stored. The raw token
 * exists in the deep link returned once to the owner and in the {@code /start} message that comes
 * back: it is never logged, never put in an exception message and never returned again.
 */
@Service
public class TelegramLinkService {

    static final Duration LIFETIME = Duration.ofHours(24);
    private static final int TOKEN_BYTES = 24;
    private static final Pattern TOKEN_SHAPE = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final TelegramLinks links;
    private final TelegramBotProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public TelegramLinkService(TelegramLinks links, TelegramBotProperties properties, Clock clock) {
        this.links = links;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Makes a link for the owner's business and replaces any older open one.
     *
     * @throws TelegramLinkingUnavailableException when the bot name is not set (nothing is stored then)
     * @throws BusinessNotFoundException when the owner has no such business
     */
    public CreatedLink createLink(int ownerId, int businessId) {
        String botName = properties.username().orElseThrow(TelegramLinkingUnavailableException::new);
        String token = newToken();
        Instant now = clock.instant();
        Instant expiresAt = now.plus(LIFETIME);
        if (!store(ownerId, businessId, TokenHasher.sha256Hex(token), now, expiresAt)) {
            throw new BusinessNotFoundException();
        }
        return new CreatedLink("https://t.me/" + botName + "?start=" + token, expiresAt);
    }

    /**
     * Uses a token that came in a {@code /start} message.
     *
     * @return the business now linked to the chat, or empty when the token is unknown, used, expired
     *         or cannot be a token at all (the caller must not say which)
     */
    public Optional<LinkedBusiness> link(String rawToken, String chatId) {
        if (rawToken == null || !TOKEN_SHAPE.matcher(rawToken).matches()) {
            return Optional.empty();
        }
        return links.consume(TokenHasher.sha256Hex(rawToken), chatId, clock.instant());
    }

    /** @throws BusinessNotFoundException when the owner has no such business */
    public void unlink(int ownerId, int businessId) {
        if (!links.unlink(ownerId, businessId)) {
            throw new BusinessNotFoundException();
        }
    }

    /** Two links made for one business at the same moment can meet at the unique index: the second try wins. */
    private boolean store(int ownerId, int businessId, String hash, Instant now, Instant expiresAt) {
        try {
            return links.createLink(ownerId, businessId, hash, now, expiresAt);
        } catch (DataIntegrityViolationException e) {
            return links.createLink(ownerId, businessId, hash, now, expiresAt);
        }
    }

    private String newToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
