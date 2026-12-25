package com.reviewalert.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.reviewalert.alert.AlertDeliveryException;
import com.reviewalert.provider.ReviewProviderException;
import com.reviewalert.review.InMemoryReviewStore;
import com.reviewalert.review.ReviewData;
import com.reviewalert.review.SampleReviews;

@ExtendWith(OutputCaptureExtension.class)
class BusinessCheckServiceSaveAndLogTest {

    static final String SECRET_TEXT = "SECRET-REVIEW-TEXT the biryani was cold";
    static final String SECRET_NAME = "Secret Reviewer";
    static final String SECRET_CHAT = "SECRET-CHAT-ID-999";

    final FakeReviewProvider provider = new FakeReviewProvider();
    final InMemoryReviewStore store = new InMemoryReviewStore();
    final FakeReplySuggester suggester = new FakeReplySuggester();
    final FakeAlertSender sender = new FakeAlertSender();
    final BusinessCheckService service = new BusinessCheckService(provider, store, suggester, sender);
    final Business business = Businesses.withChat(1, SECRET_CHAT);

    static ReviewData secret(String id, int stars, String isoDate) {
        return new ReviewData(id, SECRET_NAME, SECRET_TEXT, stars, Instant.parse(isoDate));
    }

    static List<String> checkLines(String logs) {
        return logs.lines().filter(line -> line.contains("Business check:")).toList();
    }

    // --- the save after a successful alert is retried once ---

    @Test
    void aFailedSaveAfterTheAlertIsRetriedOnceAndThenWorks(CapturedOutput output) {
        provider.returning(List.of(secret("neg", 1, "2026-09-10T10:00:00Z")));
        store.failNextSaves(1);

        CheckResult result = service.check(business);

        assertThat(sender.attempts()).isEqualTo(1);
        assertThat(store.saveAttempts()).isEqualTo(2);
        assertThat(store.row(1, "neg").alerted()).isTrue();
        assertThat(result).isEqualTo(CheckResult.done(1, 1, 0));
        assertThat(output.getAll()).doesNotContain("ERROR");
    }

    @Test
    void ifTheRetryFailsToo_theErrorIsLoggedAndTheCheckContinues(CapturedOutput output) {
        List<ReviewData> fetched = new ArrayList<>(SampleReviews.mashi());
        provider.returning(fetched);
        service.check(business);
        fetched.addAll(0, List.of(
                secret("newer", 1, "2026-09-20T10:00:00Z"),
                secret("older", 2, "2026-09-19T10:00:00Z"),
                secret("positive", 5, "2026-09-21T10:00:00Z")));
        store.failSavesWhen(review -> review.reviewId().equals("newer"));

        CheckResult result = service.check(business);

        assertThat(sender.sent()).extracting(sent -> sent.message().reviewerName())
                .containsExactly("aniket thakur", SECRET_NAME, SECRET_NAME);
        assertThat(store.row(1, "newer")).isNull();
        assertThat(store.row(1, "older").alerted()).isTrue();
        assertThat(store.row(1, "positive")).isNotNull();
        assertThat(result).isEqualTo(CheckResult.done(8, 2, 1));
        String errors = output.getAll().lines().filter(line -> line.contains("ERROR")).findFirst().orElseThrow();
        assertThat(errors).contains("newer").contains("business 1");
    }

    @Test
    void aReviewWhoseSaveFailedTwiceIsAlertedAgainOnTheNextRun() {
        List<ReviewData> fetched = new ArrayList<>(SampleReviews.mashi());
        provider.returning(fetched);
        service.check(business);
        fetched.add(0, secret("newer", 1, "2026-09-20T10:00:00Z"));
        store.failSavesWhen(review -> review.reviewId().equals("newer"));
        service.check(business);
        sender.sent().clear();
        store.failSavesWhen(review -> false);

        service.check(business);

        assertThat(sender.sent()).extracting(sent -> sent.message().reviewerName()).containsExactly(SECRET_NAME);
        assertThat(store.row(1, "newer").alerted()).isTrue();
    }

    @Test
    void theRetryDoesNotSendTheTelegramMessageAgain() {
        provider.returning(List.of(secret("neg", 1, "2026-09-10T10:00:00Z")));
        store.failNextSaves(2);

        service.check(business);

        assertThat(sender.attempts()).isEqualTo(1);
        assertThat(store.saveAttempts()).isEqualTo(2);
    }

    @Test
    void aDatabaseErrorWhileSavingTheBaselineGoesUpToTheCaller() {
        provider.returning(List.of(secret("pos", 5, "2026-09-10T10:00:00Z")));
        store.failSavesWhen(review -> true);

        assertThatThrownBy(() -> service.check(business)).isInstanceOf(IllegalStateException.class);
    }

    // --- one log line per check ---

    @Test
    void aFinishedCheckLogsOneLineWithTheBusinessIdTheStatusAndTheCounts(CapturedOutput output) {
        provider.returning(SampleReviews.mashi());

        service.check(business);

        assertThat(checkLines(output.getAll())).hasSize(1).first().asString()
                .contains("businessId=1").contains("status=DONE")
                .contains("fetched=5").contains("alerted=1").contains("baselineSaved=4");
    }

    @Test
    void aSkippedBusinessLogsItsStatus(CapturedOutput output) {
        service.check(Businesses.withChat(4, null));

        assertThat(checkLines(output.getAll())).hasSize(1).first().asString()
                .contains("businessId=4").contains("status=SKIPPED_NO_CHAT");
    }

    @Test
    void aBusinessWithoutReviewsLogsItsStatus(CapturedOutput output) {
        provider.returning(List.of());

        service.check(business);

        assertThat(checkLines(output.getAll())).hasSize(1).first().asString()
                .contains("businessId=1").contains("status=NO_REVIEWS");
    }

    @Test
    void aFailedAlertLogsOneLineBeforeItThrows(CapturedOutput output) {
        provider.returning(SampleReviews.mashi());
        FakeAlertSender failing = new FakeAlertSender().failingFromSend(1);

        assertThatThrownBy(() -> new BusinessCheckService(provider, store, suggester, failing).check(business))
                .isInstanceOf(AlertDeliveryException.class);

        assertThat(checkLines(output.getAll())).hasSize(1).first().asString()
                .contains("businessId=1").contains("status=ALERT_FAILED")
                .contains("fetched=5").contains("alerted=0").contains("baselineSaved=0");
    }

    @Test
    void aProviderFailureIsLeftToTheCallerAndNotLoggedHere(CapturedOutput output) {
        provider.throwing(new ReviewProviderException("SerpApi returned HTTP 500"));

        assertThatThrownBy(() -> service.check(business)).isInstanceOf(ReviewProviderException.class);

        assertThat(checkLines(output.getAll())).isEmpty();
    }

    // --- nothing private in the logs ---

    @Test
    void noReviewTextNameReplyChatIdOrDatabaseErrorTextIsEverLogged(CapturedOutput output) {
        List<ReviewData> reviews = List.of(
                secret("neg", 1, "2026-09-10T10:00:00Z"),
                secret("pos", 5, "2026-09-09T10:00:00Z"));
        Business secretChat = Businesses.withChat(1, SECRET_CHAT);

        // a normal run
        new BusinessCheckService(new FakeReviewProvider().returning(reviews), new InMemoryReviewStore(),
                suggester, sender).check(secretChat);
        // a skipped business and a business without reviews
        service.check(Businesses.withChat(2, " "));
        new BusinessCheckService(new FakeReviewProvider().returning(List.of()), new InMemoryReviewStore(),
                suggester, sender).check(secretChat);
        // a failed alert
        assertThatThrownBy(() -> new BusinessCheckService(new FakeReviewProvider().returning(reviews),
                new InMemoryReviewStore(), suggester, new FakeAlertSender().failingFromSend(1)).check(secretChat))
                .isInstanceOf(AlertDeliveryException.class);
        // a save that fails twice (the fake quotes the review text in its error, like a real database can)
        InMemoryReviewStore failingStore = new InMemoryReviewStore();
        failingStore.failSavesWhen(review -> review.reviewId().equals("neg"));
        new BusinessCheckService(new FakeReviewProvider().returning(reviews), failingStore, suggester, sender)
                .check(secretChat);
        // a baseline save that fails, so the error goes up to the caller
        InMemoryReviewStore brokenStore = new InMemoryReviewStore();
        brokenStore.failSavesWhen(review -> !review.alerted());
        assertThatThrownBy(() -> new BusinessCheckService(new FakeReviewProvider().returning(reviews), brokenStore,
                suggester, sender).check(secretChat)).isInstanceOf(IllegalStateException.class);

        String logs = output.getAll();
        assertThat(logs).contains("Business check:");
        assertThat(logs).doesNotContain("SECRET-REVIEW-TEXT").doesNotContain(SECRET_NAME)
                .doesNotContain(SECRET_CHAT).doesNotContain("simulated database failure")
                .doesNotContain("Sorry,");
    }
}
