package com.reviewalert.telegram;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;

import com.reviewalert.business.InMemoryOwnerBusinesses;

/**
 * A fake {@link TelegramLinks} for the tests, on the fake business store. It follows the rules of
 * the SQL: a link is made only for the owner's own active or paused business, a new link replaces
 * the open one, a token works once and only before it expires, and a business that has been deleted
 * cannot be linked (and then the token stays unused).
 */
public final class InMemoryTelegramLinks implements TelegramLinks {

    private static final Set<String> VISIBLE = Set.of("active", "paused");

    private static final class Token {
        int businessId;
        String hash;
        Instant createdAt;
        Instant expiresAt;
        Instant usedAt;
    }

    private final InMemoryOwnerBusinesses businesses;
    private final List<Token> tokens = new ArrayList<>();
    private int failNextCreates;

    public InMemoryTelegramLinks(InMemoryOwnerBusinesses businesses) {
        this.businesses = businesses;
    }

    /** Makes the next create calls fail like a unique violation from two links made at the same moment. */
    public synchronized void failNextCreates(int times) {
        this.failNextCreates = times;
    }

    @Override
    public synchronized boolean createLink(int ownerId, int businessId, String tokenHash, Instant now,
            Instant expiresAt) {
        if (failNextCreates > 0) {
            failNextCreates--;
            throw new DataIntegrityViolationException("unique");
        }
        if (!isOwnedAndVisible(ownerId, businessId)) {
            return false;
        }
        tokens.removeIf(t -> t.businessId == businessId && t.usedAt == null);
        Token token = new Token();
        token.businessId = businessId;
        token.hash = tokenHash;
        token.createdAt = now;
        token.expiresAt = expiresAt;
        tokens.add(token);
        return true;
    }

    @Override
    public synchronized Optional<LinkedBusiness> consume(String tokenHash, String chatId, Instant now) {
        Optional<Token> open = tokens.stream()
                .filter(t -> t.hash.equals(tokenHash) && t.usedAt == null && t.expiresAt.isAfter(now)).findFirst();
        if (open.isEmpty()) {
            return Optional.empty();
        }
        Optional<InMemoryOwnerBusinesses.Info> info = businesses.info(open.get().businessId);
        if (info.isEmpty() || !VISIBLE.contains(info.get().status())) {
            return Optional.empty();
        }
        open.get().usedAt = now;
        businesses.setChat(open.get().businessId, chatId);
        return Optional.of(new LinkedBusiness(open.get().businessId, info.get().name(), info.get().status()));
    }

    @Override
    public synchronized boolean unlink(int ownerId, int businessId) {
        if (!isOwnedAndVisible(ownerId, businessId)) {
            return false;
        }
        businesses.setChat(businessId, null);
        tokens.removeIf(t -> t.businessId == businessId && t.usedAt == null);
        return true;
    }

    /** The stored hashes of the open links of a business, for the tests. */
    public synchronized List<String> openHashes(int businessId) {
        return tokens.stream().filter(t -> t.businessId == businessId && t.usedAt == null).map(t -> t.hash).toList();
    }

    public synchronized int openCount(int businessId) {
        return openHashes(businessId).size();
    }

    private boolean isOwnedAndVisible(int ownerId, int businessId) {
        return businesses.info(businessId).filter(i -> i.ownerId() != null && i.ownerId() == ownerId)
                .filter(i -> VISIBLE.contains(i.status())).isPresent();
    }
}
