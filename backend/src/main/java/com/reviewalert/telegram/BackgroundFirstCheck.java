package com.reviewalert.telegram;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.reviewalert.alert.AlertDeliveryException;
import com.reviewalert.business.Business;
import com.reviewalert.business.BusinessCheckService;
import com.reviewalert.business.CheckGate;
import com.reviewalert.config.TelegramBotProperties;
import com.reviewalert.provider.ReviewProviderException;

import jakarta.annotation.PreDestroy;

/**
 * Runs one check of a business right after its owner connected Telegram, so the first alert (the
 * newest negative review) comes at once. It spends real SerpApi searches, so it is guarded:
 * <ul>
 * <li>it never runs for a business that is not active (any more),</li>
 * <li>never while another check of the same business is running ({@link CheckGate}, which the hourly
 * job uses too),</li>
 * <li>and at most once per cooldown (default 10 minutes) per business, so linking and unlinking
 * again and again cannot burn searches.</li>
 * </ul>
 * The check runs on its own thread, never on the polling thread. A failure is only logged, by class
 * name: the owner has been told "Connected" already, and the next hourly run starts from a clean
 * first run because nothing was saved.
 */
@Component
public class BackgroundFirstCheck implements FirstCheckTrigger {

    private static final Logger log = LoggerFactory.getLogger(BackgroundFirstCheck.class);

    private final BusinessLookup businesses;
    private final BusinessCheckService checks;
    private final CheckGate gate;
    private final TelegramBotProperties properties;
    private final Clock clock;
    private final Executor executor;
    private final ExecutorService ownExecutor;
    private final Map<Integer, Instant> lastStarted = new ConcurrentHashMap<>();

    @Autowired
    public BackgroundFirstCheck(BusinessLookup businesses, BusinessCheckService checks, CheckGate gate,
            TelegramBotProperties properties, Clock clock) {
        this(businesses, checks, gate, properties, clock, Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "first-check");
            thread.setDaemon(true);
            return thread;
        }), true);
    }

    BackgroundFirstCheck(BusinessLookup businesses, BusinessCheckService checks, CheckGate gate,
            TelegramBotProperties properties, Clock clock, Executor executor) {
        this(businesses, checks, gate, properties, clock, executor, false);
    }

    private BackgroundFirstCheck(BusinessLookup businesses, BusinessCheckService checks, CheckGate gate,
            TelegramBotProperties properties, Clock clock, Executor executor, boolean owned) {
        this.businesses = businesses;
        this.checks = checks;
        this.gate = gate;
        this.properties = properties;
        this.clock = clock;
        this.executor = executor;
        this.ownExecutor = owned ? (ExecutorService) executor : null;
    }

    @Override
    public void trigger(int businessId) {
        if (!properties.firstCheckEnabled()) {
            return;
        }
        Instant now = clock.instant();
        if (inCooldown(businessId, now)) {
            log.info("First check skipped: businessId={} reason=cooldown", businessId);
            return;
        }
        if (!gate.tryEnter(businessId)) {
            log.info("First check skipped: businessId={} reason=a check of this business is running", businessId);
            return;
        }
        lastStarted.put(businessId, now);
        try {
            executor.execute(() -> run(businessId));
        } catch (RuntimeException e) {
            gate.leave(businessId);
            log.warn("First check not started: businessId={} reason={}", businessId,
                    e instanceof RejectedExecutionException ? "busy" : e.getClass().getSimpleName());
        }
    }

    private boolean inCooldown(int businessId, Instant now) {
        Instant last = lastStarted.get(businessId);
        return last != null && now.isBefore(last.plus(properties.firstCheckCooldown()));
    }

    private void run(int businessId) {
        try {
            Business business = businesses.find(businessId).orElse(null);
            if (business == null || !"active".equals(business.getStatus())) {
                return;
            }
            checks.check(business);
        } catch (RuntimeException e) {
            log.warn("First check failed: businessId={} reason={}", businessId, reasonOf(e));
        } finally {
            gate.leave(businessId);
        }
    }

    /** The message only for our own exceptions, which have fixed safe messages. Otherwise the class name. */
    private static String reasonOf(RuntimeException e) {
        String name = e.getClass().getSimpleName();
        boolean ownException = e instanceof ReviewProviderException || e instanceof AlertDeliveryException;
        return ownException ? name + ": " + e.getMessage() : name;
    }

    @PreDestroy
    void shutdown() {
        if (ownExecutor != null) {
            ownExecutor.shutdownNow();
        }
    }
}
