package com.reviewalert.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class ReviewFilterTest {

    private static final Set<String> NOTHING_SAVED = Set.of();
    private static final Instant SIGNUP = Instant.parse("2026-09-01T00:00:00Z");

    private final ReviewFilter filter = new ReviewFilter();

    private static ReviewData review(String id, int rating, String isoDate) {
        return new ReviewData(id, "name-" + id, "text-" + id, rating, Instant.parse(isoDate));
    }

    private static List<String> ids(List<ReviewData> reviews) {
        return reviews.stream().map(ReviewData::reviewId).toList();
    }

    private static Set<String> idsOf(List<ReviewData> reviews, String... names) {
        Set<String> wanted = Set.of(names);
        return reviews.stream()
                .filter(review -> wanted.contains(review.reviewerName()))
                .map(ReviewData::reviewId)
                .collect(Collectors.toSet());
    }

    // ---- 1 to 3: first run on the real samples ----

    @Test
    void mashiFirstRunAlertsOnlyAniketAndSavesTheOtherFourAsBaseline() {
        List<ReviewData> mashi = SampleReviews.mashi();

        // The signup time is later than every review: the first run does not use it.
        FilterResult result = filter.apply(mashi, NOTHING_SAVED, Instant.parse("2026-12-01T00:00:00Z"));

        assertThat(result.firstRun()).isTrue();
        assertThat(result.toAlert()).hasSize(1);
        ReviewData alert = result.toAlert().get(0);
        assertThat(alert.reviewerName()).isEqualTo("aniket thakur");
        assertThat(alert.starRating()).isEqualTo(1);
        assertThat(alert.isoDate()).isEqualTo(Instant.parse("2026-09-08T13:32:25Z"));
        assertThat(result.toBaseline()).hasSize(4)
                .extracting(ReviewData::reviewerName)
                .containsExactly("Shakti Singh Karmacharya", "Asjad Zafar", "Rehan Jafar", "ALOK DWIVEDI");
        ReviewData alok = SampleReviews.byName(result.toBaseline(), "ALOK DWIVEDI");
        assertThat(alok.starRating()).isEqualTo(1);
        assertThat(alok.isoDate()).isBefore(alert.isoDate());
    }

    @Test
    void tundayFirstRunAlertsRajeevWithEmptyText() {
        FilterResult result = filter.apply(SampleReviews.tunday(), NOTHING_SAVED, SIGNUP);

        assertThat(result.toAlert()).hasSize(1);
        ReviewData alert = result.toAlert().get(0);
        assertThat(alert.reviewerName()).isEqualTo("rajeev ranjan misra");
        assertThat(alert.starRating()).isEqualTo(3);
        assertThat(alert.reviewText()).isEmpty();
        assertThat(result.toBaseline()).hasSize(7);
    }

    @Test
    void firstRunWithOnlyPositiveReviewsAlertsNothing() {
        List<ReviewData> positive = SampleReviews.tunday().stream()
                .filter(review -> review.starRating() >= 4)
                .toList();
        assertThat(positive).hasSize(7);

        FilterResult result = filter.apply(positive, NOTHING_SAVED, SIGNUP);

        assertThat(result.firstRun()).isTrue();
        assertThat(result.toAlert()).isEmpty();
        assertThat(ids(result.toBaseline())).isEqualTo(ids(positive));
    }

    // ---- 4 to 8: repeat runs ----

    @Test
    void repeatRunWhereEveryFetchedIdIsAlreadySavedGivesNothing() {
        List<ReviewData> mashi = SampleReviews.mashi();
        Set<String> saved = new HashSet<>(ids(mashi));

        FilterResult result = filter.apply(mashi, saved, SIGNUP);

        assertThat(result.firstRun()).isFalse();
        assertThat(result.toAlert()).isEmpty();
        assertThat(result.toBaseline()).isEmpty();
    }

    @Test
    void repeatRunAlertsTheNewNegativeAfterSignupAndSendsOlderBacklogToBaseline() {
        List<ReviewData> mashi = SampleReviews.mashi();
        Set<String> saved = idsOf(mashi, "Asjad Zafar");
        Instant signup = Instant.parse("2026-09-05T00:00:00Z");

        FilterResult result = filter.apply(mashi, saved, signup);

        assertThat(result.firstRun()).isFalse();
        assertThat(result.toAlert()).extracting(ReviewData::reviewerName).containsExactly("aniket thakur");
        // ALOK is a 1-star review, but older than the signup: backlog, not an alert.
        assertThat(result.toBaseline()).extracting(ReviewData::reviewerName)
                .containsExactly("Shakti Singh Karmacharya", "Rehan Jafar", "ALOK DWIVEDI");
    }

    @Test
    void newFiveStarReviewAfterSignupDoesNotAlertButIsSavedAsBaseline() {
        ReviewData oldSaved = review("saved", 1, "2026-09-02T00:00:00Z");
        ReviewData fiveStar = review("new5", 5, "2026-09-10T00:00:00Z");

        FilterResult result = filter.apply(List.of(fiveStar, oldSaved), Set.of("saved"), SIGNUP);

        assertThat(result.toAlert()).isEmpty();
        assertThat(ids(result.toBaseline())).containsExactly("new5");
    }

    @Test
    void reviewDatedExactlyAtSignupTimeAlerts() {
        Instant signup = SampleReviews.mashi().get(1).isoDate();
        List<ReviewData> mashi = SampleReviews.mashi();
        ReviewData aniket = SampleReviews.byName(mashi, "aniket thakur");
        assertThat(aniket.isoDate()).isEqualTo(signup);

        FilterResult result = filter.apply(mashi, idsOf(mashi, "Asjad Zafar"), signup);

        assertThat(result.toAlert()).extracting(ReviewData::reviewerName).containsExactly("aniket thakur");
    }

    @Test
    void reviewOneSecondBeforeSignupDoesNotAlert() {
        ReviewData justBefore = review("before", 1, "2026-08-31T23:59:59Z");
        ReviewData atSignup = review("at", 1, "2026-09-01T00:00:00Z");

        FilterResult result = filter.apply(List.of(justBefore, atSignup), Set.of("other"), SIGNUP);

        assertThat(ids(result.toAlert())).containsExactly("at");
        assertThat(ids(result.toBaseline())).containsExactly("before");
    }

    @Test
    void twoNewNegativesAfterSignupBothAlertNewestFirst() {
        List<ReviewData> mashi = SampleReviews.mashi();
        Instant signup = Instant.parse("2026-08-01T00:00:00Z");

        FilterResult result = filter.apply(mashi, idsOf(mashi, "Shakti Singh Karmacharya"), signup);

        assertThat(result.toAlert()).extracting(ReviewData::reviewerName)
                .containsExactly("aniket thakur", "ALOK DWIVEDI");
        assertThat(result.toBaseline()).extracting(ReviewData::reviewerName)
                .containsExactly("Asjad Zafar", "Rehan Jafar");
    }

    @Test
    void alertsAreNewestFirstEvenWhenFetchedOrderIsMixed() {
        ReviewData oldest = review("oldest", 2, "2026-09-02T00:00:00Z");
        ReviewData newest = review("newest", 1, "2026-09-09T00:00:00Z");
        ReviewData middle = review("middle", 3, "2026-09-05T00:00:00Z");

        FilterResult result = filter.apply(List.of(oldest, newest, middle), Set.of("x"), SIGNUP);

        assertThat(ids(result.toAlert())).containsExactly("newest", "middle", "oldest");
    }

    @Test
    void repeatRunKeepsFetchedOrderForSameDateAlertsAndForBaseline() {
        ReviewData a = review("a", 1, "2026-09-05T00:00:00Z");
        ReviewData b = review("b", 2, "2026-09-05T00:00:00Z");
        ReviewData c = review("c", 5, "2026-09-06T00:00:00Z");
        ReviewData d = review("d", 4, "2026-09-07T00:00:00Z");

        FilterResult result = filter.apply(List.of(a, c, b, d), Set.of("x"), SIGNUP);

        assertThat(ids(result.toAlert())).containsExactly("a", "b");
        assertThat(ids(result.toBaseline())).containsExactly("c", "d");
    }

    // ---- 9 and 10: duplicates and empty input ----

    @Test
    void duplicateIdInFetchedIsHandledOnceOnAFirstRun() {
        List<ReviewData> fetched = new ArrayList<>(SampleReviews.mashi());
        ReviewData aniket = SampleReviews.byName(fetched, "aniket thakur");
        fetched.add(aniket);
        fetched.add(0, aniket);

        FilterResult result = filter.apply(fetched, NOTHING_SAVED, SIGNUP);

        assertThat(result.toAlert()).containsExactly(aniket);
        assertThat(result.toBaseline()).hasSize(4);
        assertThat(ids(result.toBaseline())).doesNotHaveDuplicates();
    }

    @Test
    void duplicateIdInFetchedIsHandledOnceOnARepeatRun() {
        ReviewData newNegative = review("neg", 1, "2026-09-05T00:00:00Z");
        ReviewData newPositive = review("pos", 5, "2026-09-05T00:00:00Z");
        ReviewData alreadySaved = review("saved", 1, "2026-09-05T00:00:00Z");

        FilterResult result = filter.apply(
                List.of(newNegative, alreadySaved, newNegative, newPositive, newPositive, alreadySaved),
                Set.of("saved"), SIGNUP);

        assertThat(ids(result.toAlert())).containsExactly("neg");
        assertThat(ids(result.toBaseline())).containsExactly("pos");
    }

    @Test
    void firstDuplicateWinsWhenTheCopiesDiffer() {
        ReviewData first = review("same", 1, "2026-09-05T00:00:00Z");
        ReviewData second = new ReviewData("same", "other", "other text", 5, Instant.parse("2026-09-09T00:00:00Z"));

        FilterResult result = filter.apply(List.of(first, second), NOTHING_SAVED, SIGNUP);

        assertThat(result.toAlert()).containsExactly(first);
        assertThat(result.toBaseline()).isEmpty();
    }

    @Test
    void emptyFetchedListGivesEmptyListsOnAFirstRun() {
        FilterResult result = filter.apply(List.of(), NOTHING_SAVED, SIGNUP);

        assertThat(result.firstRun()).isTrue();
        assertThat(result.toAlert()).isEmpty();
        assertThat(result.toBaseline()).isEmpty();
    }

    @Test
    void emptyFetchedListGivesEmptyListsOnARepeatRun() {
        FilterResult result = filter.apply(List.of(), Set.of("saved"), SIGNUP);

        assertThat(result.firstRun()).isFalse();
        assertThat(result.toAlert()).isEmpty();
        assertThat(result.toBaseline()).isEmpty();
    }

    // ---- first run details ----

    @Test
    void firstRunPicksTheNewestNegativeEvenWhenItIsNotFirstInFetched() {
        ReviewData olderNegative = review("older", 1, "2026-09-01T00:00:00Z");
        ReviewData newerNegative = review("newer", 2, "2026-09-09T00:00:00Z");
        ReviewData positive = review("pos", 5, "2026-09-20T00:00:00Z");

        FilterResult result = filter.apply(List.of(olderNegative, positive, newerNegative), NOTHING_SAVED, SIGNUP);

        assertThat(ids(result.toAlert())).containsExactly("newer");
        assertThat(ids(result.toBaseline())).containsExactly("older", "pos");
    }

    @Test
    void firstRunTieOnDateAlertsTheFirstInFetchedOrder() {
        ReviewData first = review("first", 1, "2026-09-05T00:00:00Z");
        ReviewData second = review("second", 1, "2026-09-05T00:00:00Z");

        FilterResult result = filter.apply(List.of(first, second), NOTHING_SAVED, SIGNUP);

        assertThat(ids(result.toAlert())).containsExactly("first");
        assertThat(ids(result.toBaseline())).containsExactly("second");
    }

    @Test
    void threeStarsIsNegativeAndFourStarsIsNot() {
        FilterResult threeStars = filter.apply(
                List.of(review("p", 5, "2026-09-09T00:00:00Z"), review("n", 3, "2026-09-02T00:00:00Z")),
                NOTHING_SAVED, SIGNUP);
        FilterResult fourStars = filter.apply(
                List.of(review("four", 4, "2026-09-09T00:00:00Z")), NOTHING_SAVED, SIGNUP);

        assertThat(ids(threeStars.toAlert())).containsExactly("n");
        assertThat(fourStars.toAlert()).isEmpty();
    }

    @Test
    void firstRunWorksWithoutASignupTime() {
        FilterResult result = filter.apply(
                List.of(review("n", 1, "2026-09-02T00:00:00Z")), NOTHING_SAVED, null);

        assertThat(ids(result.toAlert())).containsExactly("n");
    }

    @Test
    void repeatRunNeedsASignupTime() {
        assertThatThrownBy(() -> filter.apply(
                List.of(review("n", 1, "2026-09-02T00:00:00Z")), Set.of("x"), null))
                .isInstanceOf(NullPointerException.class);
    }

    // ---- odd ratings must never throw: the filter compares the number, not Sentiment ----

    @Test
    void ratingZeroDoesNotThrowAndCountsAsNegative() {
        ReviewData zero = review("zero", 0, "2026-09-05T00:00:00Z");

        FilterResult firstRun = filter.apply(List.of(zero), NOTHING_SAVED, SIGNUP);
        FilterResult repeatRun = filter.apply(List.of(zero), Set.of("x"), SIGNUP);

        assertThat(ids(firstRun.toAlert())).containsExactly("zero");
        assertThat(ids(repeatRun.toAlert())).containsExactly("zero");
    }

    @Test
    void ratingSixDoesNotThrowAndIsNotNegative() {
        ReviewData six = review("six", 6, "2026-09-05T00:00:00Z");

        FilterResult firstRun = filter.apply(List.of(six), NOTHING_SAVED, SIGNUP);
        FilterResult repeatRun = filter.apply(List.of(six), Set.of("x"), SIGNUP);

        assertThat(firstRun.toAlert()).isEmpty();
        assertThat(ids(firstRun.toBaseline())).containsExactly("six");
        assertThat(repeatRun.toAlert()).isEmpty();
        assertThat(ids(repeatRun.toBaseline())).containsExactly("six");
    }

    // ---- inputs are not changed ----

    @Test
    void doesNotChangeItsInputs() {
        List<ReviewData> fetched = new ArrayList<>(SampleReviews.mashi());
        List<ReviewData> fetchedBefore = List.copyOf(fetched);
        Set<String> saved = new HashSet<>(idsOf(fetched, "Asjad Zafar"));
        Set<String> savedBefore = Set.copyOf(saved);

        filter.apply(fetched, saved, SIGNUP);

        assertThat(fetched).isEqualTo(fetchedBefore);
        assertThat(saved).isEqualTo(savedBefore);
    }
}
