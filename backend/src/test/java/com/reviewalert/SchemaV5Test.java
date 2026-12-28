package com.reviewalert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** What the V5 migration creates: the table of Telegram link tokens (only hashes). V1 to V5 run on an empty database. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
// Without the usual test transaction: after one broken constraint PostgreSQL aborts a transaction,
// and some tests break more than one.
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SchemaV5Test {

    private static final String HASH_A = "a".repeat(64);
    private static final String HASH_B = "b".repeat(64);
    private static final String HASH_C = "c".repeat(64);

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    JdbcTemplate jdbc;

    private int newBusiness(String placeId) {
        return jdbc.queryForObject("insert into businesses (business_name, maps_url) values ('V5 Cafe', ?) returning id",
                Integer.class, placeId);
    }

    private void addToken(int businessId, String hash, boolean used) {
        jdbc.update("insert into telegram_link_tokens (business_id, token_hash, expires_at, used_at) "
                + "values (?, ?, now() + interval '24 hours', " + (used ? "now()" : "null") + ")", businessId, hash);
    }

    @Test
    void aTokenIsStoredWithItsHashAndDefaults() {
        int business = newBusiness("v5-place-1");

        addToken(business, HASH_A, false);

        assertThat(jdbc.queryForObject("select created_at is not null from telegram_link_tokens where token_hash = ?",
                Boolean.class, HASH_A)).isTrue();
        assertThat(jdbc.queryForObject("select used_at from telegram_link_tokens where token_hash = ?",
                java.sql.Timestamp.class, HASH_A)).isNull();
    }

    @Test
    void theSameHashTwiceIsRejected() {
        int first = newBusiness("v5-place-2");
        int second = newBusiness("v5-place-3");
        addToken(first, HASH_B, true);

        assertThatThrownBy(() -> addToken(second, HASH_B, true)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void onlyA64CharacterLowercaseHexHashIsAccepted() {
        int business = newBusiness("v5-place-4");

        for (String bad : new String[] {"short", "A".repeat(64), "g".repeat(64), "a".repeat(63), "a".repeat(65)}) {
            assertThatThrownBy(() -> addToken(business, bad, true)).as(bad)
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Test
    void aBusinessHasAtMostOneOpenLinkButManyUsedOnes() {
        int business = newBusiness("v5-place-5");
        addToken(business, HASH_A.replace('a', '1'), true);
        addToken(business, HASH_A.replace('a', '2'), true);
        addToken(business, HASH_A.replace('a', '3'), false);

        assertThatThrownBy(() -> addToken(business, HASH_A.replace('a', '4'), false))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbc.update("update telegram_link_tokens set used_at = now() where business_id = ?", business);
        addToken(business, HASH_A.replace('a', '5'), false);
        assertThat(jdbc.queryForObject("select count(*) from telegram_link_tokens where business_id = ?",
                Integer.class, business)).isEqualTo(4);
    }

    @Test
    void deletingABusinessDeletesItsTokens() {
        int business = newBusiness("v5-place-6");
        addToken(business, HASH_C, false);

        jdbc.update("delete from businesses where id = ?", business);

        assertThat(jdbc.queryForObject("select count(*) from telegram_link_tokens where token_hash = ?",
                Integer.class, HASH_C)).isZero();
    }

    @Test
    void aTokenNeedsABusinessAndAnExpiry() {
        assertThatThrownBy(() -> jdbc.update("insert into telegram_link_tokens (business_id, token_hash, expires_at) "
                + "values (999999, ?, now())", "d".repeat(64))).isInstanceOf(DataIntegrityViolationException.class);
        int business = newBusiness("v5-place-7");
        assertThatThrownBy(() -> jdbc.update("insert into telegram_link_tokens (business_id, token_hash) values (?, ?)",
                business, "e".repeat(64))).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rowLevelSecurityIsOnWithNoPolicies() {
        assertThat(jdbc.queryForObject("select relrowsecurity from pg_class where relname = 'telegram_link_tokens'",
                Boolean.class)).isTrue();
        assertThat(jdbc.queryForObject("select count(*) from pg_policies where tablename = 'telegram_link_tokens'",
                Integer.class)).isZero();
    }
}
