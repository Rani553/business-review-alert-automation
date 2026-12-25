package com.reviewalert.scheduler;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.reviewalert.config.SchedulerProperties;

/**
 * The hourly tick. It does nothing when the job is switched off (APP_SCHEDULER_ENABLED=false) and in
 * run-once mode, which runs its own single cycle.
 */
@Component
public class ScheduledCycleTrigger {

    private static final Logger log = LoggerFactory.getLogger(ScheduledCycleTrigger.class);

    private final ReviewCheckJob job;
    private final SchedulerProperties properties;
    private final boolean runOnce;
    private final String cron;

    public ScheduledCycleTrigger(ReviewCheckJob job, SchedulerProperties properties,
            @Value("${app.run-once:false}") boolean runOnce,
            @Value("${app.scheduler.cron:0 0 * * * *}") String cron) {
        this.job = job;
        this.properties = properties;
        this.runOnce = runOnce;
        this.cron = cron;
    }

    @Scheduled(cron = "${app.scheduler.cron:0 0 * * * *}")
    public void trigger() {
        if (properties.enabled() && !runOnce) {
            job.runCycle();
        }
    }

    /** One clear line at startup, so nobody has to guess whether the app will spend SerpApi searches. */
    @EventListener(ApplicationReadyEvent.class)
    public void announce() {
        if (runOnce) {
            return;
        }
        if (properties.enabled()) {
            log.info("Hourly job is ON (cron \"{}\"). Every cycle spends real SerpApi searches and can send real "
                    + "Telegram messages.", cron);
        } else {
            log.info("Hourly job is OFF. Set APP_SCHEDULER_ENABLED=true to turn it on (deployed server only).");
        }
    }
}
