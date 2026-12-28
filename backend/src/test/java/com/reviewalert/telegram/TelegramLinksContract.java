package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

/**
 * What every {@link TelegramLinks} must do, whatever it is built on. Runs on the in-memory fake
 * (no Docker) and on PostgreSQL (CI), so the fake cannot drift from the real SQL.
 */
abstract class TelegramLinksContract {

    static final Instant NOW = Instant.parse("2026-12-29T10:00:00Z");
    static final Instant LATER = NOW.plus(Duration.ofHours(24));

    abstract TelegramLinks links();

    abstract int newOwner();

    /** A business of this owner with the given status and no chat. */
    abstract int newBusiness(int ownerId, String name, String status);

    abstract String chatOf(int businessId);

    abstract void setStatus(int businessId, String status);

    abstract int openTokens(int businessId);

    private static final AtomicInteger NEXT_RUN = new AtomicInteger();

    /** Different for every test (JUnit makes a new instance per test), so rows kept in a real database never collide. */
    private final String run = String.format("%032x", NEXT_RUN.incrementAndGet());

    /** A valid hash (64 lowercase hex characters) that stands for the letter, in this test only. */
    private String hash(char c) {
        return String.valueOf(c).repeat(32) + run;
    }

    // --- createLink ---

    @Test
    void anOwnerCanCreateALinkForTheirOwnBusiness() {
        int owner = newOwner();
        int business = newBusiness(owner, "Mine", "active");

        assertThat(links().createLink(owner, business, hash('a'), NOW, LATER)).isTrue();
        assertThat(openTokens(business)).isEqualTo(1);
    }

    @Test
    void nobodyCanCreateALinkForSomeoneElsesMissingOrDeletedBusiness() {
        int owner = newOwner();
        int other = newOwner();
        int business = newBusiness(owner, "Theirs", "active");
        int deleted = newBusiness(owner, "Gone", "deleted");

        assertThat(links().createLink(other, business, hash('b'), NOW, LATER)).isFalse();
        assertThat(links().createLink(owner, 999999, hash('c'), NOW, LATER)).isFalse();
        assertThat(links().createLink(owner, deleted, hash('d'), NOW, LATER)).isFalse();
        assertThat(openTokens(business)).isZero();
        assertThat(openTokens(deleted)).isZero();
    }

    @Test
    void aPausedBusinessCanHaveALink() {
        int owner = newOwner();
        int business = newBusiness(owner, "Paused", "paused");

        assertThat(links().createLink(owner, business, hash('e'), NOW, LATER)).isTrue();
    }

    @Test
    void aNewLinkReplacesTheOlderOpenOne() {
        int owner = newOwner();
        int business = newBusiness(owner, "Replace", "active");
        links().createLink(owner, business, hash('1'), NOW, LATER);

        links().createLink(owner, business, hash('2'), NOW, LATER);

        assertThat(openTokens(business)).isEqualTo(1);
        assertThat(links().consume(hash('1'), "chat-1", NOW)).isEmpty();
        assertThat(links().consume(hash('2'), "chat-1", NOW)).isPresent();
    }

    @Test
    void aFailedCreateForAForeignBusinessKeepsTheOwnersOpenLink() {
        int owner = newOwner();
        int business = newBusiness(owner, "Keep", "active");
        links().createLink(owner, business, hash('3'), NOW, LATER);

        assertThat(links().createLink(newOwner(), business, hash('4'), NOW, LATER)).isFalse();

        assertThat(links().consume(hash('3'), "chat-2", NOW)).isPresent();
    }

    // --- consume ---

    @Test
    void aValidTokenLinksTheChatAndIsUsedUp() {
        int owner = newOwner();
        int business = newBusiness(owner, "Mashi Biryani World", "active");
        links().createLink(owner, business, hash('5'), NOW, LATER);

        Optional<LinkedBusiness> linked = links().consume(hash('5'), "5000000001", NOW.plusSeconds(60));

        assertThat(linked).contains(new LinkedBusiness(business, "Mashi Biryani World", "active"));
        assertThat(chatOf(business)).isEqualTo("5000000001");
        assertThat(openTokens(business)).isZero();
        assertThat(links().consume(hash('5'), "6000000002", NOW.plusSeconds(61))).isEmpty();
        assertThat(chatOf(business)).isEqualTo("5000000001");
    }

    @Test
    void anUnknownTokenGivesNothing() {
        assertThat(links().consume(hash('f'), "chat", NOW)).isEmpty();
    }

    @Test
    void anExpiredTokenGivesNothingAndLinksNothing() {
        int owner = newOwner();
        int business = newBusiness(owner, "Expired", "active");
        links().createLink(owner, business, hash('6'), NOW, LATER);

        assertThat(links().consume(hash('6'), "chat", LATER)).isEmpty();
        assertThat(links().consume(hash('6'), "chat", LATER.plusSeconds(1))).isEmpty();
        assertThat(chatOf(business)).isNull();
    }

    @Test
    void theLastSecondBeforeTheExpiryStillWorks() {
        int owner = newOwner();
        int business = newBusiness(owner, "Just in time", "active");
        links().createLink(owner, business, hash('7'), NOW, LATER);

        assertThat(links().consume(hash('7'), "chat", LATER.minusSeconds(1))).isPresent();
    }

    @Test
    void aBusinessDeletedAfterTheLinkWasMadeCannotBeLinkedAndTheTokenIsNotBurned() {
        int owner = newOwner();
        int business = newBusiness(owner, "Doomed", "active");
        links().createLink(owner, business, hash('8'), NOW, LATER);
        setStatus(business, "deleted");

        assertThat(links().consume(hash('8'), "chat", NOW)).isEmpty();

        assertThat(chatOf(business)).isNull();
        assertThat(openTokens(business)).isEqualTo(1);
    }

    @Test
    void aPausedBusinessCanBeLinkedAndKeepsItsStatus() {
        int owner = newOwner();
        int business = newBusiness(owner, "Paused", "paused");
        links().createLink(owner, business, hash('9'), NOW, LATER);

        assertThat(links().consume(hash('9'), "chat", NOW)).contains(new LinkedBusiness(business, "Paused", "paused"));
    }

    @Test
    void oneChatMayBeLinkedToSeveralBusinesses() {
        int owner = newOwner();
        int first = newBusiness(owner, "First", "active");
        int second = newBusiness(owner, "Second", "active");
        links().createLink(owner, first, hash('a'), NOW, LATER);
        links().createLink(owner, second, hash('b'), NOW, LATER);

        links().consume(hash('a'), "same-chat", NOW);
        links().consume(hash('b'), "same-chat", NOW);

        assertThat(chatOf(first)).isEqualTo("same-chat");
        assertThat(chatOf(second)).isEqualTo("same-chat");
    }

    @Test
    void linkingABusinessAgainReplacesItsChat() {
        int owner = newOwner();
        int business = newBusiness(owner, "Moves", "active");
        links().createLink(owner, business, hash('c'), NOW, LATER);
        links().consume(hash('c'), "old-chat", NOW);
        links().createLink(owner, business, hash('d'), NOW, LATER);

        links().consume(hash('d'), "new-chat", NOW);

        assertThat(chatOf(business)).isEqualTo("new-chat");
    }

    // --- unlink ---

    @Test
    void unlinkingClearsTheChatAndTheOpenLink() {
        int owner = newOwner();
        int business = newBusiness(owner, "Unlink", "active");
        links().createLink(owner, business, hash('e'), NOW, LATER);
        links().consume(hash('e'), "chat", NOW);
        links().createLink(owner, business, hash('f'), NOW, LATER);

        assertThat(links().unlink(owner, business)).isTrue();

        assertThat(chatOf(business)).isNull();
        assertThat(openTokens(business)).isZero();
        assertThat(links().consume(hash('f'), "chat", NOW)).isEmpty();
    }

    @Test
    void unlinkingABusinessThatIsNotLinkedIsFine() {
        int owner = newOwner();
        int business = newBusiness(owner, "Never linked", "active");

        assertThat(links().unlink(owner, business)).isTrue();
    }

    @Test
    void nobodyCanUnlinkSomeoneElsesMissingOrDeletedBusiness() {
        int owner = newOwner();
        int business = newBusiness(owner, "Linked", "active");
        int deleted = newBusiness(owner, "Gone", "deleted");
        links().createLink(owner, business, hash('0'), NOW, LATER);
        links().consume(hash('0'), "chat", NOW);

        assertThat(links().unlink(newOwner(), business)).isFalse();
        assertThat(links().unlink(owner, 999999)).isFalse();
        assertThat(links().unlink(owner, deleted)).isFalse();

        assertThat(chatOf(business)).isEqualTo("chat");
    }
}
