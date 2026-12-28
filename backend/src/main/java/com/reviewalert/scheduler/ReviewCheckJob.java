package com.reviewalert.scheduler;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.reviewalert.alert.AlertDeliveryException;
import com.reviewalert.business.Business;
import com.reviewalert.business.CheckGate;
import com.reviewalert.business.BusinessCheckService;
import com.reviewalert.business.CheckResult;
import com.reviewalert.business.CheckStatus;
import com.reviewalert.config.SchedulerProperties;
import com.reviewalert.provider.ReviewProviderException;

/**
 * Checks every active business once per cycle. One failing business never stops the others, and
 * two cycles never run at the same time.
 *
 * <p>The log has the business id and a short reason, and one summary line per cycle. For an
 * exception that is not one of our own, only the class name is logged, because a database error
 * can quote row values.
 */
@Component
public class ReviewCheckJob {

    /** Waits between two businesses. A fake in the tests, {@code Thread.sleep} in production. */
    @FunctionalInterface
    interface Pause {
        void sleep(Duration duration) throws InterruptedException;
    }

    private static final Logger log = LoggerFactory.getLogger(ReviewCheckJob.class);

    private final ActiveBusinessSource businesses;
    private final BusinessCheckService checks;
    private final SchedulerProperties properties;
    private final Pause pause;
    private final CheckGate gate;
    private final AtomicBoolean running = new AtomicBoolean(false);

    @Autowired
    public ReviewCheckJob(ActiveBusinessSource businesses, BusinessCheckService checks,
            SchedulerProperties properties, CheckGate gate) {
        this(businesses, checks, properties, duration -> Thread.sleep(duration), gate);
    }

    ReviewCheckJob(ActiveBusinessSource businesses, BusinessCheckService checks, SchedulerProperties properties,
            Pause pause) {
        this(businesses, checks, properties, pause, new CheckGate());
    }

    ReviewCheckJob(ActiveBusinessSource businesses, BusinessCheckService checks, SchedulerProperties properties,
            Pause pause, CheckGate gate) {
        this.businesses = businesses;
        this.checks = checks;
        this.properties = properties;
        this.pause = pause;
        this.gate = gate;
    }

    /**
     * Runs one cycle.
     *
     * @return the summary, or empty when the cycle was skipped because the previous one is still running
     */
    public Optional<CycleSummary> runCycle() {
        if (!running.compareAndSet(false, true)) {
            log.warn("Review check cycle skipped: the previous cycle is still running");
            return Optional.empty();
        }
        try {
            return Optional.of(checkAll());
        } finally {
            running.set(false);
        }
    }

    private CycleSummary checkAll() {
        List<Business> active;
        try {
            active = businesses.active();
        } catch (RuntimeException e) {
            log.error("Review check cycle could not start: the businesses could not be loaded ({})",
                    e.getClass().getSimpleName());
            return new CycleSummary(0, 0, 0, 0, 1);
        }
        Tally tally = new Tally();
        for (int i = 0; i < active.size(); i++) {
            if (i > 0 && !pauseBeforeNext()) {
                break;
            }
            checkOne(active.get(i), tally);
        }
        CycleSummary summary = new CycleSummary(active.size(), tally.checked, tally.alerts, tally.skipped, tally.failed);
        log.info("Review check cycle finished: {}", summary.logText());
        return summary;
    }

    private void checkOne(Business business, Tally tally) {
        // M10: the check right after a business is linked may still be running. Two checks of one
        // business at once could send the same alert twice (deliberate exception to "scheduler untouched").
        if (!gate.tryEnter(business.getId())) {
            tally.skipped++;
            log.info("Business check skipped: businessId={} reason=first check in progress", business.getId());
            return;
        }
        try {
            CheckResult result = checks.check(business);
            if (result.status() == CheckStatus.SKIPPED_NO_CHAT) {
                tally.skipped++;
            } else {
                tally.checked++;
                tally.alerts += result.alerted();
            }
        } catch (RuntimeException e) {
            tally.failed++;
            log.warn("Business check failed: businessId={} reason={}", business.getId(), reasonOf(e));
        } finally {
            gate.leave(business.getId());
        }
    }

    /** @return false when the thread was interrupted and the cycle must stop */
    private boolean pauseBeforeNext() {
        Duration duration = properties.pauseBetweenBusinesses();
        if (duration.isZero() || duration.isNegative()) {
            return true;
        }
        try {
            pause.sleep(duration);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Review check cycle interrupted during the pause: the remaining businesses are not checked");
            return false;
        }
    }

    /** The message only for our own exceptions, which have fixed safe messages. Otherwise the class name. */
    private static String reasonOf(RuntimeException e) {
        String name = e.getClass().getSimpleName();
        boolean ownException = e instanceof ReviewProviderException || e instanceof AlertDeliveryException;
        return ownException ? name + ": " + e.getMessage() : name;
    }

    private static final class Tally {
        int checked;
        int alerts;
        int skipped;
        int failed;
    }
}
