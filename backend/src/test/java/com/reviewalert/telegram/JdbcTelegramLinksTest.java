package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;

/**
 * The store contract on the real SQL and a throwaway PostgreSQL (V1 to V5), plus a token used by
 * two threads at the same moment, which must link exactly once.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JdbcTelegramLinks.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcTelegramLinksTest extends TelegramLinksContract {

    private static final AtomicInteger NEXT = new AtomicInteger();

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    JdbcTelegramLinks links;

    @Autowired
    JdbcTemplate jdbc;

    @Override
    TelegramLinks links() {
        return links;
    }

    @Override
    int newOwner() {
        return jdbc.queryForObject("insert into owners (email, password_hash) values (?, 'x') returning id",
                Integer.class, "links-owner" + NEXT.incrementAndGet() + "@example.com");
    }

    @Override
    int newBusiness(int ownerId, String name, String status) {
        return jdbc.queryForObject("insert into businesses (business_name, maps_url, status, owner_id) "
                + "values (?, ?, ?, ?) returning id", Integer.class, name, "links-place-" + NEXT.incrementAndGet(),
                status, ownerId);
    }

    @Override
    String chatOf(int businessId) {
        return jdbc.queryForObject("select telegram_chat_id from businesses where id = ?", String.class, businessId);
    }

    @Override
    void setStatus(int businessId, String status) {
        jdbc.update("update businesses set status = ? where id = ?", status, businessId);
    }

    @Override
    int openTokens(int businessId) {
        return jdbc.queryForObject("select count(*) from telegram_link_tokens where business_id = ? and used_at is null",
                Integer.class, businessId);
    }

    @Test
    void theTokenTableHoldsOnlyTheHash() {
        int owner = newOwner();
        int business = newBusiness(owner, "Hash only", "active");
        String hash = "9".repeat(32) + "0".repeat(32);

        links().createLink(owner, business, hash, NOW, LATER);

        assertThat(jdbc.queryForList("select token_hash from telegram_link_tokens where business_id = ?",
                String.class, business)).containsExactly(hash);
    }

    @Test
    void oneTokenUsedByManyThreadsAtTheSameMomentLinksExactlyOnce() throws Exception {
        int owner = newOwner();
        int business = newBusiness(owner, "Race", "active");
        String hash = "7".repeat(32) + "0".repeat(32);
        links().createLink(owner, business, hash, NOW, LATER);
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Callable<Optional<LinkedBusiness>>> attempts = new java.util.ArrayList<>();
            for (int i = 0; i < 8; i++) {
                String chat = "race-chat-" + i;
                attempts.add(() -> links().consume(hash, chat, NOW));
            }

            List<Future<Optional<LinkedBusiness>>> results = executor.invokeAll(attempts, 60, TimeUnit.SECONDS);

            long winners = 0;
            for (Future<Optional<LinkedBusiness>> result : results) {
                winners += result.get().isPresent() ? 1 : 0;
            }
            assertThat(winners).isEqualTo(1);
            assertThat(chatOf(business)).startsWith("race-chat-");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void twoLinksCreatedAtTheSameMomentLeaveOneOpenLink() throws Exception {
        int owner = newOwner();
        int business = newBusiness(owner, "Two links", "active");
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Boolean>> attempts = List.of(
                    () -> tryCreate(owner, business, "1".repeat(32) + "0".repeat(32)),
                    () -> tryCreate(owner, business, "2".repeat(32) + "0".repeat(32)));

            executor.invokeAll(attempts, 60, TimeUnit.SECONDS);

            assertThat(openTokens(business)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    private boolean tryCreate(int owner, int business, String hash) {
        try {
            return links().createLink(owner, business, hash, NOW, LATER);
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            return false;
        }
    }
}
