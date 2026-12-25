package com.reviewalert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessRepository;
import com.reviewalert.review.Review;
import com.reviewalert.review.ReviewRepository;

/** What the V2 migration changes. V1 and V2 both run on an empty throwaway database. */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
class SchemaV2Test {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    BusinessRepository businesses;

    @Autowired
    ReviewRepository reviews;

    @Autowired
    TestEntityManager entityManager;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void aBusinessWithoutAChatIdCanBeSaved() {
        Business saved = businesses.saveAndFlush(new Business("No Chat Cafe", "place-nochat", null));
        entityManager.clear();

        Business loaded = businesses.findById(saved.getId()).orElseThrow();

        assertThat(loaded.getTelegramChatId()).isNull();
        assertThat(loaded.getStatus()).isEqualTo("active");
    }

    @Test
    void theSameReviewIdWorksForTwoDifferentBusinesses() {
        Business first = businesses.saveAndFlush(new Business("Twin One", "place-t1", "1"));
        Business second = businesses.saveAndFlush(new Business("Twin Two", "place-t2", "2"));

        reviews.saveAndFlush(new Review(first.getId(), "shared-review-id", "a", "text", 1));
        reviews.saveAndFlush(new Review(second.getId(), "shared-review-id", "b", "text", 2));

        assertThat(reviews.findReviewIdsByBusinessId(first.getId())).containsExactly("shared-review-id");
        assertThat(reviews.findReviewIdsByBusinessId(second.getId())).containsExactly("shared-review-id");
    }

    @Test
    void theSameReviewIdTwiceForOneBusinessIsStillRejected() {
        Business business = businesses.saveAndFlush(new Business("Dup Cafe", "place-dup", "1"));
        reviews.saveAndFlush(new Review(business.getId(), "dup-id", "a", "text", 1));

        assertThatThrownBy(() -> reviews.saveAndFlush(new Review(business.getId(), "dup-id", "b", "text", 2)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theGlobalUniqueIndexOnReviewIdIsGone() {
        List<String> indexes = jdbc.queryForList(
                "select indexname from pg_indexes where tablename = 'reviews'", String.class);

        assertThat(indexes).doesNotContain("reviews_review_id_idx");
        assertThat(indexes).contains("unique_business_review");
    }

    @Test
    void reviewedAtIsAnOptionalTimestampWithTimeZone() {
        String type = jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_name = 'reviews' and column_name = 'reviewed_at'""", String.class);

        assertThat(type).isEqualTo("timestamp with time zone");
    }

    @Test
    void reviewedAtIsNullForAReviewSavedWithoutIt() {
        Business business = businesses.saveAndFlush(new Business("Dateless Cafe", "place-dl", "1"));
        Review saved = reviews.saveAndFlush(new Review(business.getId(), "dl-1", "a", "text", 1));
        entityManager.clear();

        assertThat(reviews.findById(saved.getId()).orElseThrow().getReviewedAt()).isNull();
    }

    @Test
    void reviewedAtIsReadBackAsTheSameInstant() {
        Business business = businesses.saveAndFlush(new Business("Dated Cafe", "place-dt", "1"));
        jdbc.update("""
                insert into reviews (business_id, review_id, review_text, reviewed_at)
                values (?, 'dt-1', 'text', '2026-09-08T13:32:25Z'::timestamptz)""", business.getId());
        entityManager.clear();

        Review loaded = reviews.findAll().stream()
                .filter(review -> "dt-1".equals(review.getReviewId())).findFirst().orElseThrow();

        assertThat(loaded.getReviewedAt()).isEqualTo(Instant.parse("2026-09-08T13:32:25Z"));
    }
}
