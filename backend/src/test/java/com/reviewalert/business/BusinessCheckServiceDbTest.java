package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.reviewalert.PostgresTestSupport;
import com.reviewalert.ai.ReplySuggester;
import com.reviewalert.ai.ReviewAnalysis;
import com.reviewalert.alert.AlertDeliveryException;
import com.reviewalert.alert.AlertMessage;
import com.reviewalert.alert.AlertSender;
import com.reviewalert.provider.ReviewProvider;
import com.reviewalert.review.JdbcReviewStore;
import com.reviewalert.review.ReviewData;
import com.reviewalert.review.SampleReviews;
import com.zaxxer.hikari.HikariDataSource;

/**
 * The business check on the real store and a real PostgreSQL, with fake provider, suggester and
 * sender. No test transaction: in production every save is its own transaction, and while the fakes
 * run (where Groq and Telegram would be) no transaction is active and the pool has no connection in use.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
@Import(JdbcReviewStore.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class BusinessCheckServiceDbTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = PostgresTestSupport.newContainer();

    @Autowired
    JdbcReviewStore store;

    @Autowired
    BusinessRepository businesses;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DataSource dataSource;

    final List<Integer> businessIds = new ArrayList<>();
    final List<AlertMessage> sent = new ArrayList<>();
    final AtomicInteger providerCalls = new AtomicInteger();
    final AtomicInteger sendCalls = new AtomicInteger();
    final AtomicInteger externalCalls = new AtomicInteger();
    final Set<Integer> failingSends = new java.util.HashSet<>();
    List<ReviewData> reviews = List.of();

    @AfterEach
    void deleteTheRows() {
        for (Integer id : businessIds) {
            jdbc.update("delete from reviews where business_id = ?", id);
            jdbc.update("delete from businesses where id = ?", id);
        }
    }

    // --- fakes that check, at the moment Groq and Telegram would be called, that nothing is held open ---

    private void assertNoTransactionAndNoConnectionInUse() throws Exception {
        assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
        HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
        externalCalls.incrementAndGet();
    }

    private final ReviewProvider provider = placeId -> {
        providerCalls.incrementAndGet();
        assertNoTransactionAndNoConnectionInUseUnchecked();
        return reviews;
    };

    private final ReplySuggester suggester = (businessName, review) -> {
        assertNoTransactionAndNoConnectionInUseUnchecked();
        return new ReviewAnalysis(8, "Sorry, " + review.reviewerName() + ".", false);
    };

    private final AlertSender sender = (chatId, message) -> {
        assertNoTransactionAndNoConnectionInUseUnchecked();
        if (failingSends.contains(sendCalls.incrementAndGet())) {
            throw new AlertDeliveryException("Telegram returned HTTP 403");
        }
        sent.add(message);
    };

    private void assertNoTransactionAndNoConnectionInUseUnchecked() {
        try {
            assertNoTransactionAndNoConnectionInUse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private BusinessCheckService service() {
        return new BusinessCheckService(provider, store, suggester, sender);
    }

    private Business newBusiness(String chatId) {
        Business saved = businesses.saveAndFlush(new Business("DB Cafe", "place-" + System.nanoTime(), chatId));
        businessIds.add(saved.getId());
        jdbc.update("update businesses set created_at = '2026-01-01 00:00:00' where id = ?", saved.getId());
        return businesses.findById(saved.getId()).orElseThrow();
    }

    private List<Map<String, Object>> rowsOf(Business business) {
        return jdbc.queryForList("select * from reviews where business_id = ? order by id", business.getId());
    }

    // --- tests ---

    @Test
    void mashiFirstRunSendsOneMessageAndSavesFiveRowsWithOnlyAniketAlerted() {
        Business business = newBusiness("chat-1");
        reviews = SampleReviews.mashi();

        CheckResult result = service().check(business);

        assertThat(result).isEqualTo(CheckResult.done(5, 1, 4));
        assertThat(sent).extracting(AlertMessage::reviewerName).containsExactly("aniket thakur");
        List<Map<String, Object>> rows = rowsOf(business);
        assertThat(rows).hasSize(5);
        assertThat(rows.stream().filter(row -> Boolean.TRUE.equals(row.get("alerted"))))
                .extracting(row -> row.get("reviewer_name")).containsExactly("aniket thakur");
        assertThat(rows).allSatisfy(row -> {
            assertThat(row.get("reviewed_at")).isNotNull();
            assertThat(row.get("sentiment")).isIn("Positive", "Neutral", "Negative");
        });
        assertThat(externalCalls.get()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void tundayFirstRunSendsRajeevRanjanMisra() {
        Business business = newBusiness("chat-1");
        reviews = SampleReviews.tunday();

        service().check(business);

        assertThat(sent).extracting(AlertMessage::reviewerName).containsExactly("rajeev ranjan misra");
        assertThat(sent.get(0).starRating()).isEqualTo(3);
        assertThat(rowsOf(business)).hasSize(reviews.size());
    }

    @Test
    void aSecondRunWithTheSameDataSendsNothingAndAddsNoRows() {
        Business business = newBusiness("chat-1");
        reviews = SampleReviews.mashi();
        service().check(business);
        int externalBefore = externalCalls.get();

        CheckResult second = service().check(business);

        assertThat(second).isEqualTo(CheckResult.done(5, 0, 0));
        assertThat(sent).hasSize(1);
        assertThat(rowsOf(business)).hasSize(5);
        assertThat(externalCalls.get()).isEqualTo(externalBefore + 1);
    }

    @Test
    void firstRunTelegramFailsSavesNothingAndTheNextRunAlertsTheSameReview() {
        Business business = newBusiness("chat-1");
        reviews = SampleReviews.mashi();
        failingSends.add(1);

        assertThatThrownBy(() -> service().check(business)).isInstanceOf(AlertDeliveryException.class);
        assertThat(rowsOf(business)).isEmpty();

        service().check(business);

        assertThat(sent).extracting(AlertMessage::reviewerName).containsExactly("aniket thakur");
        assertThat(rowsOf(business)).hasSize(5);
    }

    @Test
    void repeatRunWithTwoNewNegativesWhereTheSecondSendFailsRetriesOnlyTheSecond() {
        Business business = newBusiness("chat-1");
        reviews = SampleReviews.mashi();
        service().check(business);
        sent.clear();
        List<ReviewData> fetched = new ArrayList<>(SampleReviews.mashi());
        fetched.addAll(0, List.of(
                new ReviewData("db-positive", "Happy", "great", 5, Instant.parse("2026-09-21T10:00:00Z")),
                new ReviewData("db-newer", "Newer", "bad", 1, Instant.parse("2026-09-20T10:00:00Z")),
                new ReviewData("db-older", "Older", "bad", 2, Instant.parse("2026-09-19T10:00:00Z"))));
        reviews = fetched;
        failingSends.add(sendCalls.get() + 2);

        assertThatThrownBy(() -> service().check(business)).isInstanceOf(AlertDeliveryException.class);

        assertThat(sent).extracting(AlertMessage::reviewerName).containsExactly("Newer");
        assertThat(rowsOf(business)).hasSize(6);

        service().check(business);

        assertThat(sent).extracting(AlertMessage::reviewerName).containsExactly("Newer", "Older");
        assertThat(rowsOf(business)).hasSize(8);
    }

    @Test
    void aBusinessWithoutAChatIdIsSavedAndSkippedAndTheProviderIsNeverCalled() {
        Business business = newBusiness(null);
        reviews = SampleReviews.mashi();

        CheckResult result = service().check(business);

        assertThat(business.getTelegramChatId()).isNull();
        assertThat(result).isEqualTo(CheckResult.skippedNoChat());
        assertThat(providerCalls.get()).isZero();
        assertThat(rowsOf(business)).isEmpty();
    }

    @Test
    void theSameReviewIdsForTwoBusinessesGiveRowsForBoth() {
        Business first = newBusiness("chat-1");
        Business second = newBusiness("chat-2");
        reviews = SampleReviews.mashi();

        service().check(first);
        service().check(second);

        assertThat(rowsOf(first)).hasSize(5);
        assertThat(rowsOf(second)).hasSize(5);
    }
}
