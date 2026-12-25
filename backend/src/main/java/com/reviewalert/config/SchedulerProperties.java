package com.reviewalert.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings of the hourly check job. The cron expression itself is read by the job from
 * {@code app.scheduler.cron}. The switch comes from APP_SCHEDULER_ENABLED: keep it false for local
 * development, true only on the deployed server.
 */
@ConfigurationProperties(prefix = "app.scheduler")
public record SchedulerProperties(
        @DefaultValue("true") Boolean enabled,
        @DefaultValue("2s") Duration pauseBetweenBusinesses) {

    /** An empty APP_SCHEDULER_ENABLED (for example "APP_SCHEDULER_ENABLED=" in .env) means the default: on. */
    public SchedulerProperties {
        if (enabled == null) {
            enabled = true;
        }
    }
}
