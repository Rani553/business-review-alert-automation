package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;
import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessRepository;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JdbcReviewStore.class)
// No test transaction: a failed statement would abort it in PostgreSQL, and in production each save is its own transaction.
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class JdbcReviewStoreTest extends ReviewStoreContract {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    JdbcReviewStore store;

    @Autowired
    BusinessRepository businesses;

    @Autowired
    JdbcTemplate jdbc;

    private int first;
    private int second;

    @BeforeEach
    void createBusinesses() {
        first = businesses.saveAndFlush(new Business("Store One", "place-s1", "1")).getId();
        second = businesses.saveAndFlush(new Business("Store Two", "place-s2", "2")).getId();
    }

    @AfterEach
    void deleteTheRows() {
        jdbc.update("delete from reviews where business_id in (?, ?)", first, second);
        jdbc.update("delete from businesses where id in (?, ?)", first, second);
    }

    @Override
    ReviewStore store() {
        return store;
    }

    @Override
    int firstBusinessId() {
        return first;
    }

    @Override
    int secondBusinessId() {
        return second;
    }

    @Override
    boolean alertedFlagOf(int businessId, String reviewId) {
        return Boolean.TRUE.equals(row(businessId, reviewId).get("alerted"));
    }

    private Map<String, Object> row(int businessId, String reviewId) {
        return jdbc.queryForMap("select * from reviews where business_id = ? and review_id = ?", businessId, reviewId);
    }

    @Test
    void everyFieldIsSavedAsGiven() {
        store.saveIfAbsent(new NewReview(first, "g-1", "Asha Rao", "Cold food", 2, "Negative", 7, "Sorry.", true,
                Instant.parse("2026-09-08T13:32:25Z")));

        Map<String, Object> row = row(first, "g-1");

        assertThat(row.get("reviewer_name")).isEqualTo("Asha Rao");
        assertThat(row.get("review_text")).isEqualTo("Cold food");
        assertThat(row.get("star_rating")).isEqualTo(2);
        assertThat(row.get("sentiment")).isEqualTo("Negative");
        assertThat(row.get("severity_score")).isEqualTo(7);
        assertThat(row.get("suggested_reply")).isEqualTo("Sorry.");
        assertThat(row.get("alerted")).isEqualTo(true);
        assertThat(jdbc.queryForObject("select reviewed_at from reviews where review_id = 'g-1'", Timestamp.class)
                .toInstant()).isEqualTo(Instant.parse("2026-09-08T13:32:25Z"));
        assertThat(row.get("created_at")).isNotNull();
    }

    @Test
    void nullOptionalFieldsAreSavedAsNull() {
        store.saveIfAbsent(new NewReview(first, "g-2", null, "", 4, "Positive", null, null, false, null));

        Map<String, Object> row = row(first, "g-2");

        assertThat(row.get("reviewer_name")).isNull();
        assertThat(row.get("severity_score")).isNull();
        assertThat(row.get("suggested_reply")).isNull();
        assertThat(row.get("reviewed_at")).isNull();
        assertThat(row.get("alerted")).isEqualTo(false);
        assertThat(row.get("review_text")).isEqualTo("");
    }

    @Test
    void aMissingBusinessIsAnErrorNotASilentSkip() {
        NewReview orphan = review(first + second + 1000, "g-orphan", false);

        assertThatThrownBy(() -> store.saveIfAbsent(orphan)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theConflictTargetIsExplicitSoOtherConstraintsStillRaise() {
        // A bare "ON CONFLICT DO NOTHING" would swallow this NOT NULL violation as well.
        NewReview withoutText = new NewReview(first, "g-3", "x", null, 1, "Negative", null, null, false, null);

        assertThatThrownBy(() -> store.saveIfAbsent(withoutText)).isInstanceOf(DataIntegrityViolationException.class);
    }
}
