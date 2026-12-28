package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.reviewalert.auth.MutableClock;
import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessCheckService;
import com.reviewalert.business.CheckGate;
import com.reviewalert.business.CheckResult;
import com.reviewalert.config.TelegramBotProperties;
import com.reviewalert.provider.ReviewProviderException;

@ExtendWith(OutputCaptureExtension.class)
class BackgroundFirstCheckTest {

    /** A check service that only records what it is asked, or fails on demand. */
    static final class RecordingChecks extends BusinessCheckService {
        final List<Integer> checked = new ArrayList<>();
        RuntimeException failure;
        Runnable during = () -> { };

        RecordingChecks() {
            super(null, null, null, null);
        }

        @Override
        public CheckResult check(Business business) {
            checked.add(business.getId());
            during.run();
            if (failure != null) {
                throw failure;
            }
            return CheckResult.done(5, 1, 4);
        }
    }

    private final MutableClock clock = MutableClock.startingAt("2026-12-29T10:00:00Z");
    private final RecordingChecks checks = new RecordingChecks();
    private final CheckGate gate = new CheckGate();
    private final List<Business> stored = new ArrayList<>();
    private final Executor direct = Runnable::run;

    private static Business business(int id, String status) {
        Business business = new Business("First Check Cafe " + id, "place-" + id, "5001777");
        ReflectionTestUtils.setField(business, "id", id);
        ReflectionTestUtils.setField(business, "status", status);
        return business;
    }

    private BackgroundFirstCheck check(boolean enabled, Executor executor) {
        TelegramBotProperties properties = new TelegramBotProperties(null, null,
                new TelegramBotProperties.FirstCheck(enabled, Duration.ofMinutes(10)));
        return new BackgroundFirstCheck(id -> stored.stream().filter(b -> b.getId() == id).findFirst(), checks, gate,
                properties, clock, executor);
    }

    @BeforeEach
    void setUp() {
        stored.add(business(1, "active"));
        stored.add(business(2, "paused"));
        stored.add(business(3, "deleted"));
    }

    @Test
    void anActiveBusinessIsCheckedOnceInTheBackground() {
        check(true, direct).trigger(1);

        assertThat(checks.checked).containsExactly(1);
    }

    @Test
    void thePausedDeletedAndMissingBusinessesAreNotChecked() {
        BackgroundFirstCheck first = check(true, direct);

        first.trigger(2);
        first.trigger(3);
        first.trigger(999);

        assertThat(checks.checked).isEmpty();
    }

    @Test
    void whenTheFirstCheckIsSwitchedOffNothingRuns() {
        check(false, direct).trigger(1);

        assertThat(checks.checked).isEmpty();
    }

    @Test
    void aSecondTriggerWithinTheCooldownIsSkippedAndAfterItAllowed() {
        BackgroundFirstCheck first = check(true, direct);

        first.trigger(1);
        clock.advance(Duration.ofMinutes(9));
        first.trigger(1);
        assertThat(checks.checked).containsExactly(1);

        clock.advance(Duration.ofMinutes(1));
        first.trigger(1);
        assertThat(checks.checked).containsExactly(1, 1);
    }

    @Test
    void theCooldownIsPerBusiness() {
        stored.add(business(4, "active"));
        BackgroundFirstCheck first = check(true, direct);

        first.trigger(1);
        first.trigger(4);

        assertThat(checks.checked).containsExactly(1, 4);
    }

    @Test
    void aBusinessWhoseCheckIsAlreadyRunningIsSkipped(CapturedOutput output) {
        gate.tryEnter(1);

        check(true, direct).trigger(1);

        assertThat(checks.checked).isEmpty();
        assertThat(output.getAll()).contains("First check skipped: businessId=1");
    }

    @Test
    void twoTriggersBeforeTheFirstRunsStartOnlyOneCheck() {
        List<Runnable> queued = new ArrayList<>();
        BackgroundFirstCheck first = check(true, queued::add);

        first.trigger(1);
        first.trigger(1);
        queued.forEach(Runnable::run);

        assertThat(queued).hasSize(1);
        assertThat(checks.checked).containsExactly(1);
    }

    @Test
    void theGateIsHeldWhileTheCheckRunsAndFreedAfterwards() {
        boolean[] heldDuring = new boolean[1];
        checks.during = () -> heldDuring[0] = !gate.tryEnter(1);

        check(true, direct).trigger(1);

        assertThat(heldDuring[0]).isTrue();
        assertThat(gate.tryEnter(1)).isTrue();
    }

    @Test
    void aFailingCheckIsOnlyLoggedByClassAndNeverEscapes(CapturedOutput output) {
        checks.failure = new IllegalStateException("row value SECRET-ROW");

        check(true, direct).trigger(1);

        assertThat(output.getAll()).contains("First check failed: businessId=1 reason=IllegalStateException")
                .doesNotContain("SECRET-ROW");
        assertThat(gate.tryEnter(1)).isTrue();
    }

    @Test
    void ourOwnExceptionsShowTheirFixedMessage(CapturedOutput output) {
        checks.failure = new ReviewProviderException("SerpApi returned HTTP 503");

        check(true, direct).trigger(1);

        assertThat(output.getAll()).contains("reason=ReviewProviderException: SerpApi returned HTTP 503");
    }

    @Test
    void aFailedCheckLeavesNothingBlockedAfterTheCooldown() {
        checks.failure = new IllegalStateException("boom");
        BackgroundFirstCheck first = check(true, direct);
        first.trigger(1);
        checks.failure = null;
        clock.advance(Duration.ofMinutes(10));

        first.trigger(1);

        assertThat(checks.checked).containsExactly(1, 1);
    }

    @Test
    void aRejectedTaskFreesTheGateAndNeverThrows(CapturedOutput output) {
        Executor rejecting = task -> {
            throw new RejectedExecutionException("full");
        };

        check(true, rejecting).trigger(1);

        assertThat(gate.tryEnter(1)).isTrue();
        assertThat(output.getAll()).contains("First check not started: businessId=1");
    }

    @Test
    void theCheckRunsOnAnotherThreadThanTheCaller() throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        CountDownLatch done = new CountDownLatch(1);
        String[] thread = new String[1];
        checks.during = () -> {
            thread[0] = Thread.currentThread().getName();
            done.countDown();
        };
        try {
            check(true, executor).trigger(1);

            assertThat(done.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(thread[0]).isNotEqualTo(Thread.currentThread().getName());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void theLogNeverHasTheChatIdOrTheBusinessName(CapturedOutput output) {
        check(true, direct).trigger(1);
        checks.failure = new IllegalStateException("x");
        clock.advance(Duration.ofMinutes(11));
        check(true, direct).trigger(1);

        assertThat(output.getAll()).doesNotContain("5001777").doesNotContain("First Check Cafe");
        Optional<Business> unused = Optional.empty();
        assertThat(unused).isEmpty();
    }
}
