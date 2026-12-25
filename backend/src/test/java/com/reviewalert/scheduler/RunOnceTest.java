package com.reviewalert.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessResourceFailureException;

import com.reviewalert.business.CheckResult;
import com.reviewalert.config.SchedulerProperties;

class RunOnceTest {

    final ScriptedChecks checks = new ScriptedChecks();
    final List<Integer> exitCodes = new ArrayList<>();

    RunOnceRunner runner(ActiveBusinessSource source) {
        ReviewCheckJob job = new ReviewCheckJob(source, checks, new SchedulerProperties(false, Duration.ZERO),
                duration -> { });
        return new RunOnceRunner(job, exitCodes::add);
    }

    ActiveBusinessSource twoBusinesses() {
        return () -> List.of(ScriptedChecks.business(1), ScriptedChecks.business(2));
    }

    // --- the runner ---

    @Test
    void runsExactlyOneCycleAndThenExitsWithZero() {
        runner(twoBusinesses()).run(null);

        assertThat(checks.checkedIds()).containsExactly(1, 2);
        assertThat(exitCodes).containsExactly(0);
    }

    @Test
    void exitsWithOneWhenABusinessFailed() {
        checks.throwing(2, new IllegalStateException("boom"));

        runner(twoBusinesses()).run(null);

        assertThat(checks.checkedIds()).containsExactly(1, 2);
        assertThat(exitCodes).containsExactly(1);
    }

    @Test
    void exitsWithOneWhenTheBusinessesCannotBeLoaded() {
        runner(() -> {
            throw new DataAccessResourceFailureException("down");
        }).run(null);

        assertThat(exitCodes).containsExactly(1);
        assertThat(checks.events).isEmpty();
    }

    @Test
    void skippedBusinessesAreNotFailures() {
        checks.returning(1, CheckResult.skippedNoChat()).returning(2, CheckResult.noReviews());

        runner(twoBusinesses()).run(null);

        assertThat(exitCodes).containsExactly(0);
    }

    @Test
    void theRunnerExistsOnlyWhenRunOnceIsTrue() {
        ConditionalOnProperty condition = RunOnceRunner.class.getAnnotation(ConditionalOnProperty.class);

        assertThat(condition).isNotNull();
        assertThat(condition.name()).containsExactly("app.run-once");
        assertThat(condition.havingValue()).isEqualTo("true");
        assertThat(condition.matchIfMissing()).isFalse();
    }

    // --- the command line switch ---

    @Test
    void runOnceIsOnOnlyForTheTrueArgument() {
        assertThat(RunMode.isRunOnce(new String[] {"--app.run-once=true"})).isTrue();
        assertThat(RunMode.isRunOnce(new String[] {"--other=1", "--app.run-once=TRUE"})).isTrue();
        assertThat(RunMode.isRunOnce(new String[] {"--app.run-once=false"})).isFalse();
        assertThat(RunMode.isRunOnce(new String[] {"--app.run-once"})).isFalse();
        assertThat(RunMode.isRunOnce(new String[] {"app.run-once=true"})).isFalse();
        assertThat(RunMode.isRunOnce(new String[] {})).isFalse();
        assertThat(RunMode.isRunOnce(null)).isFalse();
    }
}
