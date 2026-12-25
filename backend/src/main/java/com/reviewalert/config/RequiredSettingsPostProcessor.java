package com.reviewalert.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Stops the app with a clear message when a required setting is missing. All missing names are
 * listed at once, and never a value. Runs after the root .env file has been imported.
 *
 * <p>The database settings are always required. The keys of SerpApi, Groq and Telegram are
 * required when the hourly job is enabled or run-once mode is on, because a missing one would
 * otherwise only show up in the middle of a check.
 */
public class RequiredSettingsPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final List<String> DATABASE_SETTINGS = List.of("DB_URL", "DB_USER", "DB_PASSWORD");
    static final List<String> JOB_KEYS = List.of("SERPAPI_KEY", "GROQ_API_KEY", "TELEGRAM_BOT_TOKEN");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        List<String> required = new ArrayList<>(DATABASE_SETTINGS);
        if (jobWillRun(environment)) {
            required.addAll(JOB_KEYS);
        }
        List<String> missing = required.stream().filter(name -> isBlank(environment, name)).toList();
        if (!missing.isEmpty()) {
            throw new MissingConfigurationException(missing);
        }
    }

    /** A blank switch means the default, which is on. */
    private static boolean jobWillRun(ConfigurableEnvironment environment) {
        boolean runOnce = environment.getProperty("app.run-once", Boolean.class, false);
        boolean enabled = environment.getProperty("app.scheduler.enabled", Boolean.class, true);
        return runOnce || enabled;
    }

    private static boolean isBlank(ConfigurableEnvironment environment, String name) {
        String value = environment.getProperty(name);
        return value == null || value.isBlank();
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
