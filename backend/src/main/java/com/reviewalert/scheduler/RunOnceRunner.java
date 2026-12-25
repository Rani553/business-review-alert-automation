package com.reviewalert.scheduler;

import java.util.function.IntConsumer;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

/**
 * Run-once mode ({@code --app.run-once=true}): runs a single cycle at startup and then exits, with
 * code 0, or 1 when a business failed. This is how the app is tested with real keys without waiting
 * for the hour.
 */
@Component
@ConditionalOnProperty(name = "app.run-once", havingValue = "true")
public class RunOnceRunner implements ApplicationRunner {

    private final ReviewCheckJob job;
    private final IntConsumer exit;

    @Autowired
    public RunOnceRunner(ReviewCheckJob job, ConfigurableApplicationContext context) {
        this(job, code -> System.exit(SpringApplication.exit(context, () -> code)));
    }

    RunOnceRunner(ReviewCheckJob job, IntConsumer exit) {
        this.job = job;
        this.exit = exit;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean failed = job.runCycle().map(CycleSummary::hadFailures).orElse(true);
        exit.accept(failed ? 1 : 0);
    }
}
