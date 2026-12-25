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
 * otherwise only show up in the middle of a check. JWT_SECRET is required when the web server
 * starts (so not in run-once mode, which starts without one) and must be at least 32 bytes.
 */
public class RequiredSettingsPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final List<String> DATABASE_SETTINGS = List.of("DB_URL", "DB_USER", "DB_PASSWORD");
    static final List<String> JOB_KEYS = List.of("SERPAPI_KEY", "GROQ_API_KEY", "TELEGRAM_BOT_TOKEN");
    static final String JWT_SECRET = "JWT_SECRET";
    static final int JWT_SECRET_MIN_BYTES = 32;

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        boolean webServer = webServerWillStart(application);
        List<String> required = new ArrayList<>(DATABASE_SETTINGS);
        if (jobWillRun(environment)) {
            required.addAll(JOB_KEYS);
        }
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
