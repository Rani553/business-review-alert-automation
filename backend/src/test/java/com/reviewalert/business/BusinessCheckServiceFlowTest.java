package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.reviewalert.alert.AlertDeliveryException;
import com.reviewalert.alert.AlertMessage;
import com.reviewalert.review.InMemoryReviewStore;
import com.reviewalert.review.NewReview;
import com.reviewalert.review.ReviewData;
import com.reviewalert.review.ReviewStore;
import com.reviewalert.review.SampleReviews;

/** The check flow with fake provider, suggester and sender, and an in-memory store with the database's rules. */
class BusinessCheckServiceFlowTest {

    static final String CHAT = "chat-1";

    final FakeReviewProvider provider = new FakeReviewProvider();
    final InMemoryReviewStore store = new InMemoryReviewStore();
    final FakeReplySuggester suggester = new FakeReplySuggester();
    final FakeAlertSender sender = new FakeAlertSender();
    final BusinessCheckService service = new BusinessCheckService(provider, store, suggester, sender);
    final Business business = Businesses.withChat(1, CHAT);

    static ReviewData review(String id, String name, int stars, String isoDate) {
        return new ReviewData(id, name, "text of " + id, stars, Instant.parse(isoDate));
    }

    // --- first run, real samples ---

    @Test
    void mashiFirstRunSendsOneMessageAndSavesFiveRows() {
        List<ReviewData> mashi = SampleReviews.mashi();
        provider.returning(mashi);

        CheckResult result = service.check(business);

        assertThat(result).isEqualTo(CheckResult.done(5, 1, 4));
        assertThat(sender.sent()).hasSize(1);
        FakeAlertSender.Sent sent = sender.sent().get(0);
        ReviewData aniket = SampleReviews.byName(mashi, "aniket thakur");
        assertThat(sent.chatId()).isEqualTo(CHAT);
        assertThat(sent.message()).isEqualTo(new AlertMessage(
                business.getBusinessName(), "aniket thakur", 1, aniket.reviewText(), "Sorry, aniket thakur."));
        assertThat(store.rows()).hasSize(5);
        assertThat(store.rows().stream().filter(NewReview::alerted))
                .extracting(NewReview::reviewId).containsExactly(aniket.reviewId());
    }

    @Test
    void theAlertedRowHasTheAnalysisAndTheReviewDate() {
        List<ReviewData> mashi = SampleReviews.mashi();
        provider.returning(mashi);
        ReviewData aniket = SampleReviews.byName(mashi, "aniket thakur");

        service.check(business);

        NewReview row = store.row(1, aniket.reviewId());
        assertThat(row.reviewerName()).isEqualTo("aniket thakur");
        assertThat(row.reviewText()).isEqualTo(aniket.reviewText());
        assertThat(row.starRating()).isEqualTo(1);
        assertThat(row.sentiment()).isEqualTo("Negative");
        assertThat(row.severityScore()).isEqualTo(8);
        assertThat(row.suggestedReply()).isEqualTo("Sorry, aniket thakur.");
        assertThat(row.alerted()).isTrue();
        assertThat(row.reviewedAt()).isEqualTo(aniket.isoDate());
    }

    @Test
    void baselineRowsAreNotAlertedAndHaveNoAnalysis() {
        List<ReviewData> mashi = SampleReviews.mashi();
        provider.returning(mashi);

        service.check(business);

        List<NewReview> baseline = store.rows().stream().filter(row -> !row.alerted()).toList();
        assertThat(baseline).hasSize(4);
        assertThat(baseline).allSatisfy(row -> {
            assertThat(row.severityScore()).isNull();
            assertThat(row.suggestedReply()).isNull();
            assertThat(row.reviewedAt()).isNotNull();
        });
        assertThat(baseline).extracting(NewReview::sentiment).containsOnly("Positive", "Negative");
        assertThat(suggester.reviewIdsAnalysed()).hasSize(1);
    }

    @Test
    void tundayFirstRunSendsRajeevRanjanMisraWithThreeStarsAndNoText() {
        List<ReviewData> tunday = SampleReviews.tunday();
        provider.returning(tunday);

        CheckResult result = service.check(business);

        assertThat(result.status()).isEqualTo(CheckStatus.DONE);
        assertThat(result.alerted()).isEqualTo(1);
        assertThat(sender.sent()).hasSize(1);
        AlertMessage message = sender.sent().get(0).message();
        assertThat(message.reviewerName()).isEqualTo("rajeev ranjan misra");
        assertThat(message.starRating()).isEqualTo(3);
        assertThat(message.reviewText() == null || message.reviewText().isBlank()).isTrue();
        ReviewData rajeev = SampleReviews.byName(tunday, "rajeev ranjan misra");
        NewReview row = store.row(1, rajeev.reviewId());
        assertThat(row.sentiment()).isEqualTo("Neutral");
        assertThat(row.reviewText()).isBlank();
        assertThat(row.alerted()).isTrue();
        assertThat(store.rows()).hasSize(tunday.size());
    }

    // --- second run ---

    @Test
    void aSecondRunWithTheSameDataCallsNeitherGroqNorTelegramAndSavesNothing() {
        provider.returning(SampleReviews.mashi());
        service.check(business);
        int analysed = suggester.reviewIdsAnalysed().size();
        int sentBefore = sender.attempts();
        int savesBefore = store.saveAttempts();

        CheckResult second = service.check(business);

        assertThat(second).isEqualTo(CheckResult.done(5, 0, 0));
        assertThat(suggester.reviewIdsAnalysed()).hasSize(analysed);
        assertThat(sender.attempts()).isEqualTo(sentBefore);
        assertThat(store.saveAttempts()).isEqualTo(savesBefore);
        assertThat(store.rows()).hasSize(5);
    }

    // --- Telegram fails ---

    @Test
    void firstRunTelegramFailsSavesNothingAndThrowsAndTheNextRunAlertsTheSameReview() {
        List<ReviewData> mashi = SampleReviews.mashi();
        provider.returning(mashi);
        sender.failingFirst(1);

        assertThatThrownBy(() -> service.check(business)).isInstanceOf(AlertDeliveryException.class);

        assertThat(store.rows()).isEmpty();
        assertThat(store.saveAttempts()).isZero();

        CheckResult next = service.check(business);

        assertThat(next).isEqualTo(CheckResult.done(5, 1, 4));
        assertThat(sender.sent()).hasSize(1);
        assertThat(sender.sent().get(0).message().reviewerName()).isEqualTo("aniket thakur");
        assertThat(store.rows()).hasSize(5);
    }

    @Test
    void repeatRunWithTwoNewNegativesWhereTheSecondSendFailsKeepsTheFirstAndRetriesOnlyTheSecond() {
        List<ReviewData> mashi = SampleReviews.mashi();
        provider.returning(mashi);
        service.check(business);
        sender.sent().clear();
        ReviewData newer = review("new-newer", "Newer Person", 1, "2026-09-20T10:00:00Z");
        ReviewData older = review("new-older", "Older Person", 2, "2026-09-19T10:00:00Z");
        ReviewData positive = review("new-positive", "Happy Person", 5, "2026-09-21T10:00:00Z");
        List<ReviewData> fetched = new ArrayList<>(mashi);
        fetched.addAll(0, List.of(positive, newer, older));
        provider.returning(fetched);
        int attemptsBefore = sender.attempts();
        sender.failingFromSend(attemptsBefore + 2);

        assertThatThrownBy(() -> service.check(business)).isInstanceOf(AlertDeliveryException.class);

        assertThat(sender.sent()).extracting(sent -> sent.message().reviewerName()).containsExactly("Newer Person");
        assertThat(store.row(1, "new-newer").alerted()).isTrue();
        assertThat(store.row(1, "new-older")).isNull();
        assertThat(store.row(1, "new-positive")).isNull();
        assertThat(store.rows()).hasSize(6);

        FakeAlertSender workingSender = new FakeAlertSender();
        BusinessCheckService retry = new BusinessCheckService(provider, store, suggester, workingSender);

        CheckResult next = retry.check(business);

        assertThat(workingSender.sent()).extracting(sent -> sent.message().reviewerName())
                .containsExactly("Older Person");
        assertThat(next).isEqualTo(CheckResult.done(8, 1, 1));
        assertThat(store.row(1, "new-older").alerted()).isTrue();
        assertThat(store.row(1, "new-positive").alerted()).isFalse();
    }

    @Test
    void whenTheFirstOfTwoSendsFailsNothingIsSavedAndTheSecondIsNotTried() {
        provider.returning(SampleReviews.mashi());
        service.check(business);
        ReviewData newer = review("n1", "Newer", 1, "2026-09-20T10:00:00Z");
        ReviewData older = review("n2", "Older", 1, "2026-09-19T10:00:00Z");
        List<ReviewData> fetched = new ArrayList<>(SampleReviews.mashi());
        fetched.addAll(0, List.of(newer, older));
        provider.returning(fetched);
        int rowsBefore = store.rows().size();
        FakeAlertSender failing = new FakeAlertSender().failingFromSend(1);

        assertThatThrownBy(() -> new BusinessCheckService(provider, store, suggester, failing).check(business))
                .isInstanceOf(AlertDeliveryException.class);

        assertThat(failing.attempts()).isEqualTo(1);
        assertThat(store.rows()).hasSize(rowsBefore);
    }

    // --- Groq fails ---

    @Test
    void whenGroqFailsTheAlertIsStillSentWithTheFallbackAndTheSavedSeverityIsFromTheStars() {
        FakeReplySuggester groqDown = new FakeReplySuggester().failing();
        BusinessCheckService withGroqDown = new BusinessCheckService(provider, store, groqDown, sender);
        List<ReviewData> mashi = SampleReviews.mashi();
        provider.returning(mashi);

        CheckResult result = withGroqDown.check(business);

        assertThat(result.alerted()).isEqualTo(1);
        assertThat(sender.sent().get(0).message().suggestedReply()).isNull();
        NewReview row = store.row(1, SampleReviews.byName(mashi, "aniket thakur").reviewId());
        assertThat(row.severityScore()).isEqualTo(9);
        assertThat(row.suggestedReply()).isNull();
        assertThat(row.alerted()).isTrue();
    }

    // --- order ---

    @Test
    void theAlertIsSentBeforeTheReviewIsSavedAndNewestFirst() {
        provider.returning(SampleReviews.mashi());
        service.check(business);
        List<ReviewData> fetched = new ArrayList<>(SampleReviews.mashi());
        fetched.addAll(0, List.of(
                review("older", "Older", 1, "2026-09-19T10:00:00Z"),
                review("newer", "Newer", 1, "2026-09-20T10:00:00Z")));
        provider.returning(fetched);
        List<String> orderSeen = new ArrayList<>();
        int rowsBefore = store.rows().size();
        BusinessCheckService checking = new BusinessCheckService(provider, store, suggester, (chatId, message) -> {
            orderSeen.add(message.reviewerName() + " sent with " + (store.rows().size() - rowsBefore) + " new rows");
        });

        checking.check(business);

        assertThat(orderSeen).containsExactly("Newer sent with 0 new rows", "Older sent with 1 new rows");
    }

    // --- two businesses, odd data ---

    @Test
    void theSameReviewIdsForTwoBusinessesGiveRowsForBoth() {
        provider.returning(SampleReviews.mashi());
        Business other = Businesses.withChat(2, "chat-2");

        service.check(business);
        service.check(other);

        assertThat(store.rowsOf(1)).hasSize(5);
        assertThat(store.rowsOf(2)).hasSize(5);
        assertThat(sender.sent()).extracting(FakeAlertSender.Sent::chatId).containsExactly("chat-1", "chat-2");
    }

    @Test
    void anOddRatingNeverThrowsAndIsSavedWithTheClosestSentiment() {
        provider.returning(List.of(
                review("zero", "Zero", 0, "2026-09-10T10:00:00Z"),
                review("six", "Six", 6, "2026-09-09T10:00:00Z")));

        CheckResult result = service.check(business);

        assertThat(result).isEqualTo(CheckResult.done(2, 1, 1));
        assertThat(store.row(1, "zero").sentiment()).isEqualTo("Negative");
        assertThat(store.row(1, "zero").starRating()).isZero();
        assertThat(store.row(1, "six").sentiment()).isEqualTo("Positive");
        assertThat(store.row(1, "six").starRating()).isEqualTo(6);
    }

    @Test
    void aMissingReviewTextIsSavedAsAnEmptyString() {
        provider.returning(List.of(new ReviewData("no-text", "Quiet", null, 1, Instant.parse("2026-09-10T10:00:00Z"))));

        service.check(business);

        assertThat(store.row(1, "no-text").reviewText()).isEmpty();
        assertThat(sender.sent()).hasSize(1);
    }

    @Test
    void theBusinessSignupTimeDecidesWhichNewNegativesAlert() {
        provider.returning(SampleReviews.mashi());
        service.check(business);
        sender.sent().clear();
        List<ReviewData> fetched = new ArrayList<>(SampleReviews.mashi());
        fetched.addAll(0, List.of(
                review("after-signup", "After", 1, "2026-09-20T10:00:00Z"),
                review("on-signup", "On", 1, "2026-01-01T00:00:00Z"),
                review("before-signup", "Before", 1, "2025-12-31T23:59:59Z")));
        provider.returning(fetched);

        CheckResult result = service.check(business);

        assertThat(sender.sent()).extracting(sent -> sent.message().reviewerName()).containsExactly("After", "On");
        assertThat(store.row(1, "before-signup").alerted()).isFalse();
        assertThat(result).isEqualTo(CheckResult.done(8, 2, 1));
    }

    @Test
    void baselineSavedCountsOnlyTheRowsThatWereReallyInserted() {
        InMemoryReviewStore shared = new InMemoryReviewStore();
        shared.saveIfAbsent(new NewReview(1, "p1", "A", "text", 5, "Positive", null, null, false, null));
        ReviewStore losingTrackOfSavedIds = new ReviewStore() {
            @Override
            public java.util.Set<String> savedReviewIds(int businessId) {
                return java.util.Set.of();
            }

            @Override
            public boolean saveIfAbsent(NewReview review) {
                return shared.saveIfAbsent(review);
            }
        };
        provider.returning(List.of(
                review("p1", "A", 5, "2026-09-10T10:00:00Z"),
                review("p2", "B", 4, "2026-09-09T10:00:00Z")));

        CheckResult result = new BusinessCheckService(provider, losingTrackOfSavedIds, suggester, sender)
                .check(business);

        assertThat(result).isEqualTo(CheckResult.done(2, 0, 1));
        assertThat(shared.rows()).hasSize(2);
    }

    @Test
    void firstRunWithOnlyPositiveReviewsAlertsNothingAndSavesAllAsBaseline() {
        provider.returning(List.of(
                review("p1", "A", 5, "2026-09-10T10:00:00Z"),
                review("p2", "B", 4, "2026-09-09T10:00:00Z")));

        CheckResult result = service.check(business);

        assertThat(result).isEqualTo(CheckResult.done(2, 0, 2));
        assertThat(sender.attempts()).isZero();
        assertThat(suggester.reviewIdsAnalysed()).isEmpty();
    }
}
