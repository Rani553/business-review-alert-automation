package com.reviewalert.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataAccessResourceFailureException;

import com.reviewalert.alert.AlertDeliveryException;
import com.reviewalert.business.Business;
import com.reviewalert.business.CheckGate;
import com.reviewalert.business.CheckResult;
import com.reviewalert.config.SchedulerProperties;
import com.reviewalert.provider.ReviewProviderException;

@ExtendWith(OutputCaptureExtension.class)
class ReviewCheckJobTest {

    static final Duration PAUSE = Duration.ofMillis(7);
    static final String SECRET = "SECRET-ROW-VALUE-xyz";

    final ScriptedChecks checks = new ScriptedChecks();
    List<Business> businesses = List.of(ScriptedChecks.business(1), ScriptedChecks.business(2), ScriptedChecks.business(3));

    ReviewCheckJob job() {
        return job(PAUSE);
    }

    ReviewCheckJob job(Duration pause) {
        return new ReviewCheckJob(() -> businesses, checks, new SchedulerProperties(true, pause),
                duration -> checks.events.add("pause " + duration.toMillis()));
    }

    static List<String> lines(CapturedOutput output, String text) {
        return output.getAll().lines().filter(line -> line.contains(text)).toList();
    }

    // --- one failing business never stops the others ---

    @Test
    void whenTheSecondBusinessThrowsTheFirstAndThirdAreStillChecked() {
        checks.throwing(2, new IllegalStateException("boom"));

        CycleSummary summary = job().runCycle().orElseThrow();

        assertThat(checks.checkedIds()).containsExactly(1, 2, 3);
        assertThat(summary).isEqualTo(new CycleSummary(3, 2, 2, 0, 1));
    }

    @Test
    void aProviderFailureIsLoggedForThatBusinessAndTheCycleGoesOn(CapturedOutput output) {
        checks.throwing(2, new ReviewProviderException("SerpApi returned HTTP 500"));

        CycleSummary summary = job().runCycle().orElseThrow();

        assertThat(summary.failed()).isEqualTo(1);
        assertThat(checks.checkedIds()).containsExactly(1, 2, 3);
        assertThat(lines(output, "Business check failed")).hasSize(1).first().asString()
                .contains("businessId=2").contains("ReviewProviderException").contains("SerpApi returned HTTP 500")
                .contains("WARN");
    }

    @Test
    void aFailedAlertIsCaughtForThatBusinessAndTheCycleGoesOn(CapturedOutput output) {
        checks.throwing(1, new AlertDeliveryException("Telegram returned HTTP 403: Forbidden: bot was blocked by the user"));

        CycleSummary summary = job().runCycle().orElseThrow();

        assertThat(summary).isEqualTo(new CycleSummary(3, 2, 2, 0, 1));
        assertThat(checks.checkedIds()).containsExactly(1, 2, 3);
        assertThat(lines(output, "Business check failed")).hasSize(1).first().asString()
                .contains("businessId=1").contains("AlertDeliveryException").contains("Forbidden");
    }

    @Test
    void anUnknownExceptionIsLoggedWithItsClassNameButNotItsMessage(CapturedOutput output) {
        checks.throwing(3, new DataAccessResourceFailureException("could not insert [" + SECRET + "]"));

        CycleSummary summary = job().runCycle().orElseThrow();

        assertThat(summary.failed()).isEqualTo(1);
        assertThat(lines(output, "Business check failed")).hasSize(1).first().asString()
                .contains("businessId=3").contains("DataAccessResourceFailureException");
        assertThat(output.getAll()).doesNotContain(SECRET);
    }

    @Test
    void everyBusinessFailingStillChecksEveryBusiness() {
        checks.throwing(1, new IllegalStateException("a"))
                .throwing(2, new IllegalStateException("b"))
                .throwing(3, new IllegalStateException("c"));

        CycleSummary summary = job().runCycle().orElseThrow();

        assertThat(checks.checkedIds()).containsExactly(1, 2, 3);
        assertThat(summary).isEqualTo(new CycleSummary(3, 0, 0, 0, 3));
    }

    // --- counting ---

    @Test
    void theSummaryCountsCheckedAlertsAndSkipped() {
        checks.returning(1, CheckResult.done(5, 1, 4))
                .returning(2, CheckResult.skippedNoChat())
                .returning(3, CheckResult.noReviews());

        CycleSummary summary = job().runCycle().orElseThrow();

        assertThat(summary).isEqualTo(new CycleSummary(3, 2, 1, 1, 0));
    }

    @Test
    void oneSummaryLineIsLoggedPerCycle(CapturedOutput output) {
        checks.throwing(2, new IllegalStateException("boom"));

        job().runCycle();

        assertThat(lines(output, "Review check cycle finished")).hasSize(1).first().asString()
                .contains("businesses=3 checked=2 alerts=2 skipped=0 failed=1");
    }

    @Test
    void withoutBusinessesTheCycleDoesNothing(CapturedOutput output) {
        businesses = List.of();

        CycleSummary summary = job().runCycle().orElseThrow();

        assertThat(summary).isEqualTo(CycleSummary.empty());
        assertThat(checks.events).isEmpty();
        assertThat(lines(output, "Review check cycle finished")).hasSize(1);
    }

    @Test
    void theBusinessesAreCheckedInTheOrderTheSourceGivesThem() {
        businesses = List.of(ScriptedChecks.business(9), ScriptedChecks.business(4), ScriptedChecks.business(6));

        job().runCycle();

        assertThat(checks.checkedIds()).containsExactly(9, 4, 6);
    }

    // --- pause ---

    @Test
    void thePauseIsAppliedBetweenBusinessesAndNotBeforeTheFirstOrAfterTheLast() {
        checks.throwing(2, new IllegalStateException("boom"));

        job().runCycle();

        assertThat(checks.events).containsExactly(
                "check 1", "pause 7", "check 2", "pause 7", "check 3");
    }

    @Test
    void oneBusinessMeansNoPause() {
        businesses = List.of(ScriptedChecks.business(1));

        job().runCycle();

        assertThat(checks.events).containsExactly("check 1");
    }

    @Test
    void aZeroPauseIsNotApplied() {
        job(Duration.ZERO).runCycle();

        assertThat(checks.events).containsExactly("check 1", "check 2", "check 3");
    }

    @Test
    void anInterruptDuringThePauseStopsTheCycleButStillLogsTheSummary(CapturedOutput output) {
        ReviewCheckJob interrupted = new ReviewCheckJob(() -> businesses, checks, new SchedulerProperties(true, PAUSE),
                duration -> {
                    throw new InterruptedException("stop");
                });

        CycleSummary summary = interrupted.runCycle().orElseThrow();

        assertThat(Thread.interrupted()).as("the interrupt flag is restored").isTrue();
        assertThat(checks.checkedIds()).containsExactly(1);
        assertThat(summary).isEqualTo(new CycleSummary(3, 1, 1, 0, 0));
        assertThat(lines(output, "Review check cycle finished")).hasSize(1);
        assertThat(lines(output, "interrupted")).hasSize(1);
    }

    // --- loading the businesses fails ---

    @Test
    void ifTheBusinessesCannotBeLoadedTheCycleEndsAndCountsAsFailed(CapturedOutput output) {
        ReviewCheckJob broken = new ReviewCheckJob(
                () -> {
                    throw new DataAccessResourceFailureException("connection to " + SECRET + " refused");
                },
                checks, new SchedulerProperties(true, PAUSE), duration -> { });

        CycleSummary summary = broken.runCycle().orElseThrow();

        assertThat(summary).isEqualTo(new CycleSummary(0, 0, 0, 0, 1));
        assertThat(lines(output, "ERROR")).hasSize(1).first().asString().contains("DataAccessResourceFailureException");
        assertThat(output.getAll()).doesNotContain(SECRET);
        assertThat(checks.events).isEmpty();
    }

    // --- overlap ---

    @Test
    void aSecondTriggerDuringARunningCycleIsSkippedAndLogged(CapturedOutput output) throws Exception {
        CountDownLatch insideCheck = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        checks.beforeEachCheck(business -> {
            insideCheck.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        ReviewCheckJob job = job();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Optional<CycleSummary>> first = executor.submit(job::runCycle);
            assertThat(insideCheck.await(10, TimeUnit.SECONDS)).isTrue();

            Optional<CycleSummary> second = job.runCycle();

            assertThat(second).isEmpty();
            assertThat(lines(output, "skipped")).hasSize(1).first().asString().contains("previous cycle is still running");
            release.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isPresent();
            assertThat(checks.checkedIds()).containsExactly(1, 2, 3);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void afterACycleHasFinishedTheNextOneRuns() {
        ReviewCheckJob job = job();

        assertThat(job.runCycle()).isPresent();
        assertThat(job.runCycle()).isPresent();
        assertThat(checks.checkedIds()).hasSize(6);
    }

    // --- a business whose first check (right after linking) is still running ---

    @Test
    void aBusinessWhoseFirstCheckIsRunningIsSkippedAndTheOthersAreChecked(CapturedOutput output) {
        CheckGate gate = new CheckGate();
        gate.tryEnter(2);
        ReviewCheckJob gated = new ReviewCheckJob(() -> businesses, checks, new SchedulerProperties(true, PAUSE),
                duration -> checks.events.add("pause " + duration.toMillis()), gate);

        CycleSummary summary = gated.runCycle().orElseThrow();

        assertThat(checks.checkedIds()).containsExactly(1, 3);
        assertThat(summary).isEqualTo(new CycleSummary(3, 2, 2, 1, 0));
        assertThat(lines(output, "businessId=2")).anyMatch(line -> line.contains("first check in progress"));
    }

    @Test
    void theJobHoldsTheGateWhileItChecksAndFreesItAfterwardsEvenOnAFailure() {
        CheckGate gate = new CheckGate();
        boolean[] heldDuring = new boolean[1];
        checks.beforeEachCheck(business -> {
            if (business.getId() == 1) {
                heldDuring[0] = !gate.tryEnter(1);
            }
        });
        checks.throwing(1, new IllegalStateException("boom"));
        ReviewCheckJob gated = new ReviewCheckJob(() -> businesses, checks, new SchedulerProperties(true, PAUSE),
                duration -> { }, gate);

        gated.runCycle();

        assertThat(heldDuring[0]).isTrue();
        assertThat(gate.tryEnter(1)).isTrue();
        assertThat(gate.tryEnter(2)).isTrue();
    }
}
