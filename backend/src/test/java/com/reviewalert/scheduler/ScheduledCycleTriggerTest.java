package com.reviewalert.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import com.reviewalert.config.SchedulerConfig;
import com.reviewalert.config.SchedulerProperties;

@ExtendWith(OutputCaptureExtension.class)
class ScheduledCycleTriggerTest {

    static final String CRON = "0 0 * * * *";

    final ScriptedChecks checks = new ScriptedChecks();

    ScheduledCycleTrigger trigger(boolean enabled, boolean runOnce) {
        SchedulerProperties properties = new SchedulerProperties(enabled, Duration.ZERO);
        ReviewCheckJob job = new ReviewCheckJob(() -> List.of(ScriptedChecks.business(1)), checks, properties,
                duration -> { });
        return new ScheduledCycleTrigger(job, properties, runOnce, CRON);
    }

    @Test
    void aTickRunsOneCycleWhenTheJobIsOn() {
        trigger(true, false).trigger();

        assertThat(checks.checkedIds()).containsExactly(1);
    }

    @Test
    void aTickDoesNothingWhenTheJobIsOff() {
        trigger(false, false).trigger();

        assertThat(checks.events).isEmpty();
    }

    @Test
    void aTickDoesNothingInRunOnceMode() {
        trigger(true, true).trigger();

        assertThat(checks.events).isEmpty();
    }

    @Test
    void startupSaysWhenTheJobIsOn(CapturedOutput output) {
        trigger(true, false).announce();

        assertThat(output.getAll()).contains("Hourly job is ON").contains(CRON);
    }

    @Test
    void startupSaysWhenTheJobIsOffAndHowToTurnItOn(CapturedOutput output) {
        trigger(false, false).announce();

        assertThat(output.getAll()).contains("Hourly job is OFF").contains("APP_SCHEDULER_ENABLED");
    }

    @Test
    void startupSaysNothingAboutTheHourlyJobInRunOnceMode(CapturedOutput output) {
        trigger(true, true).announce();

        assertThat(output.getAll()).doesNotContain("Hourly job is");
    }

    @Test
    void theTickIsScheduledWithTheConfiguredCronAndTheHourlyDefault() throws Exception {
        Scheduled scheduled = ScheduledCycleTrigger.class.getDeclaredMethod("trigger").getAnnotation(Scheduled.class);

        assertThat(scheduled).isNotNull();
        assertThat(scheduled.cron()).isEqualTo("${app.scheduler.cron:0 0 * * * *}");
    }

    @Test
    void schedulingIsEnabledInTheConfiguration() {
        assertThat(SchedulerConfig.class.isAnnotationPresent(EnableScheduling.class)).isTrue();
    }
}
