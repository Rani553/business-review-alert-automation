package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;
import com.reviewalert.scheduler.ActiveBusinessSource;

/**
 * The same API tests as {@link BusinessApiLocalTest}, on the whole application and a real
 * PostgreSQL (V1 to V4 applied). This is where the owner scoping of the real queries is proven.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class BusinessApiDatabaseTest extends OwnerIsolationApiTests {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    private static final AtomicInteger NEXT_REVIEW = new AtomicInteger();

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ActiveBusinessSource activeBusinesses;

    @Override
    int seedBusiness(Integer ownerId, String name, String placeId, String chatId, String status) {
        return jdbc.queryForObject("insert into businesses (business_name, maps_url, telegram_chat_id, status, "
                + "owner_id) values (?, ?, ?, ?, ?) returning id", Integer.class, name, placeId, chatId, status,
                ownerId);
    }

    @Override
    void removeOwner(String email) {
        jdbc.update("delete from owners where email = ?", email);
    }

    @Override
    void assignOwner(int businessId, int ownerId) {
        jdbc.update("update businesses set owner_id = ? where id = ? and owner_id is null", ownerId, businessId);
    }

    @Override
    void seedReview(int businessId, SeededReview review) {
        jdbc.update("insert into reviews (business_id, review_id, reviewer_name, review_text, star_rating, "
                + "sentiment, severity_score, suggested_reply, alerted, reviewed_at, created_at) values "
                + "(?, ?, ?, ?, ?, ?, ?, ?, ?, ?::timestamptz, (?::timestamptz at time zone 'UTC'))",
                businessId, "rev-" + NEXT_REVIEW.incrementAndGet(), review.reviewerName(), review.text(),
                review.rating(), review.sentiment(), review.severity(), review.suggestedReply(), review.alerted(),
                review.reviewedAt() == null ? null : OffsetDateTime.ofInstant(review.reviewedAt(), ZoneOffset.UTC),
                OffsetDateTime.ofInstant(review.createdAt(), ZoneOffset.UTC));
    }

    @Override
    String storedStatus(int id) {
        return jdbc.queryForObject("select status from businesses where id = ?", String.class, id);
    }

    @Override
    void setStoredStatus(int id, String status) {
        jdbc.update("update businesses set status = ? where id = ?", status, id);
    }

    @Test
    void theBusinessIsStoredForTheCallerWithNoChatAndStatusActive() throws Exception {
        String token = api.newOwnerToken();
        int ownerId = ownerIdOf(token);

        int id = createBusiness(token, newPlaceId(), "Stored Cafe");

        assertThat(jdbc.queryForObject("select owner_id from businesses where id = ?", Integer.class, id))
                .isEqualTo(ownerId);
        assertThat(jdbc.queryForObject("select telegram_chat_id from businesses where id = ?", String.class, id))
                .isNull();
        assertThat(storedStatus(id)).isEqualTo("active");
    }

    @Test
    void twoCreatesOfTheSamePlaceAtTheSameMomentGiveOneCreatedAndOneConflict() throws Exception {
        String token = api.newOwnerToken();
        String placeId = newPlaceId();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> attempt = () -> {
                MvcResult result = api.post("/api/businesses", token, createBody(placeId, "Race Cafe"));
                return result.getResponse().getStatus();
            };

            List<Future<Integer>> results = executor.invokeAll(List.of(attempt, attempt), 60, TimeUnit.SECONDS);

            assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(201, 409);
            assertThat(jdbc.queryForObject("select count(*) from businesses where maps_url = ?", Integer.class,
                    placeId)).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void theSchedulerOnlySeesActiveBusinesses() throws Exception {
        String token = api.newOwnerToken();
        int active = createBusiness(token, newPlaceId(), "Active One");
        int paused = createBusiness(token, newPlaceId(), "Paused One");
        int deleted = createBusiness(token, newPlaceId(), "Deleted One");
        api.patch("/api/businesses/" + paused, token, statusBody("paused"));
        api.delete("/api/businesses/" + deleted, token);

        assertThat(activeBusinesses.active()).extracting(business -> business.getId())
                .contains(active).doesNotContain(paused, deleted);

        api.patch("/api/businesses/" + paused, token, statusBody("active"));

        assertThat(activeBusinesses.active()).extracting(business -> business.getId()).contains(active, paused);
    }

    @Test
    void aDeleteKeepsTheRowAndTheOwner() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Soft Delete");

        api.delete("/api/businesses/" + id, token);

        assertThat(jdbc.queryForObject("select count(*) from businesses where id = ?", Integer.class, id))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select owner_id from businesses where id = ?", Integer.class, id))
                .isEqualTo(ownerIdOf(token));
    }

    @Test
    void aDeleteKeepsTheReviewsInTheDatabase() throws Exception {
        String token = api.newOwnerToken();
        int id = createBusiness(token, newPlaceId(), "Keep my reviews");
        seedReview(id, SeededReview.at("stays", day(1), day(1)));

        api.delete("/api/businesses/" + id, token);

        assertThat(jdbc.queryForObject("select count(*) from reviews where business_id = ?", Integer.class, id))
                .isEqualTo(1);
    }
}
