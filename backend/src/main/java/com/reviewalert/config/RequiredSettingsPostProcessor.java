package com.reviewalert.config;

import java.util.List;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Stops the app with a clear message when a required setting is missing.
 * Runs after the root .env file has been imported.
 */
public class RequiredSettingsPostProcessor implements EnvironmentPostProcessor, Ordered {

    static final List<String> REQUIRED = List.of("DB_URL", "DB_USER", "DB_PASSWORD");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        for (String name : REQUIRED) {
            String value = environment.getProperty(name);
            if (value == null || value.isBlank()) {
                throw new MissingConfigurationException(name);
            }
        }
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
