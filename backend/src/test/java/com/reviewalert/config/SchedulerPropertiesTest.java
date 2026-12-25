package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class SchedulerPropertiesTest {

    private SchedulerProperties bind(Map<String, String> values) {
        return new Binder(new MapConfigurationPropertySource(values))
                .bindOrCreate("app.scheduler", SchedulerProperties.class);
    }

    @Test
    void usesDefaultsWhenNothingIsSet() {
        SchedulerProperties properties = bind(Map.of());

        assertThat(properties.enabled()).isTrue();
        assertThat(properties.pauseBetweenBusinesses()).isEqualTo(Duration.ofSeconds(2));
    }

    @Test
    void readsConfiguredValues() {
        SchedulerProperties properties = bind(Map.of(
                "app.scheduler.enabled", "false",
                "app.scheduler.pause-between-businesses", "5ms"));

        assertThat(properties.enabled()).isFalse();
        assertThat(properties.pauseBetweenBusinesses()).isEqualTo(Duration.ofMillis(5));
    }

    @Test
    void aSwitchThatIsNullInCodeMeansOnToo() {
        assertThat(new SchedulerProperties(null, Duration.ofSeconds(1)).enabled()).isTrue();
    }

    @Test
    void aBlankSwitchMeansTheDefaultWhichIsOn() {
        // APP_SCHEDULER_ENABLED= in .env gives an empty string, not a missing value
        assertThat(bind(Map.of("app.scheduler.enabled", "")).enabled()).isTrue();
        assertThat(bind(Map.of("app.scheduler.enabled", "  ")).enabled()).isTrue();
    }
}
