package com.reviewalert.config;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Stops the app with a clear message when a required setting is missing. All missing names are
 * listed at once, and never a value. Runs after the root .env file has been imported.
 *
 * <p>The database settings are always required. The keys of SerpApi, Groq and Telegram are
 * required when the hourly job is enabled or run-once mode is on, because a missing one would
 * otherwise only show up in the middle of a check. When this instance polls the Telegram bot
 * (M10), the bot token and the bot name are required too, and the SerpApi and Groq keys as well
 * while the first check after linking is on. JWT_SECRET is required when the web server
 * starts (so not in run-once mode, which starts without one) and must be at least 32 bytes.
 */
public class RequiredSettingsPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final List<String> DATABASE_SETTINGS = List.of("DB_URL", "DB_USER", "DB_PASSWORD");
    static final List<String> JOB_KEYS = List.of("SERPAPI_KEY", "GROQ_API_KEY", "TELEGRAM_BOT_TOKEN");
    /** Needed when this instance polls the bot (M10): the bot itself and the name for the connect link. */
    static final List<String> POLLING_SETTINGS = List.of("TELEGRAM_BOT_TOKEN", "TELEGRAM_BOT_USERNAME");
    /** Needed when polling and the first check after linking are both on. */
    static final List<String> FIRST_CHECK_KEYS = List.of("SERPAPI_KEY", "GROQ_API_KEY");
    static final String JWT_SECRET = "JWT_SECRET";
    static final int JWT_SECRET_MIN_BYTES = 32;

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        boolean webServer = webServerWillStart(application);
        List<String> required = new ArrayList<>(DATABASE_SETTINGS);
        if (jobWillRun(environment)) {
            required.addAll(JOB_KEYS);
        }
        if (pollingWillRun(environment)) {
            required.addAll(POLLING_SETTINGS);
            if (firstCheckWillRun(environment)) {
                required.addAll(FIRST_CHECK_KEYS);
            }
        }
        required = required.stream().distinct().toList();
        if (webServer) {
            required.add(JWT_SECRET);
        }
        List<String> missing = required.stream().filter(name -> isBlank(environment, name)).toList();
        if (!missing.isEmpty()) {
            throw new MissingConfigurationException(missing);
        }
        if (webServer && byteLength(environment.getProperty(JWT_SECRET)) < JWT_SECRET_MIN_BYTES) {
            throw new InvalidConfigurationException(JWT_SECRET,
                    "must be at least " + JWT_SECRET_MIN_BYTES + " bytes long");
        }
    }

    /** Without the application (some unit tests) nothing is known, so no web server is assumed. */
    private static boolean webServerWillStart(SpringApplication application) {
        return application != null && application.getWebApplicationType() != WebApplicationType.NONE;
    }

    /** A blank switch means the default, which is on. */
    private static boolean jobWillRun(ConfigurableEnvironment environment) {
        boolean runOnce = environment.getProperty("app.run-once", Boolean.class, false);
        boolean enabled = environment.getProperty("app.scheduler.enabled", Boolean.class, true);
        return runOnce || enabled;
    }

    /** Polling is off by default, and never runs in run-once mode. A blank switch means off. */
    private static boolean pollingWillRun(ConfigurableEnvironment environment) {
        boolean runOnce = environment.getProperty("app.run-once", Boolean.class, false);
        boolean polling = environment.getProperty("app.telegram.polling.enabled", Boolean.class, false);
        return polling && !runOnce;
    }

    /** The first check after linking is on by default. A blank switch means on. */
    private static boolean firstCheckWillRun(ConfigurableEnvironment environment) {
        return environment.getProperty("app.telegram.first-check.enabled", Boolean.class, true);
    }

    private static boolean isBlank(ConfigurableEnvironment environment, String name) {
        String value = environment.getProperty(name);
        return value == null || value.isBlank();
    }

    private static int byteLength(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length;
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
