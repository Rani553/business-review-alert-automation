package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class RequiredSettingsPostProcessorTest {

    private final RequiredSettingsPostProcessor processor = new RequiredSettingsPostProcessor();

    @Test
    void passesWhenAllSettingsArePresent() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost/db")
                .withProperty("DB_USER", "user")
                .withProperty("DB_PASSWORD", "secret");

        assertThatCode(() -> processor.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void failsNamingTheMissingPassword() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost/db")
                .withProperty("DB_USER", "user");

        assertThatThrownBy(() -> processor.postProcessEnvironment(env, null))
                .isInstanceOfSatisfying(MissingConfigurationException.class,
                        e -> assertThat(e.getName()).isEqualTo("DB_PASSWORD"));
    }

    @Test
    void blankValueCountsAsMissing() {
        MockEnvironment env = new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost/db")
                .withProperty("DB_USER", "user")
                .withProperty("DB_PASSWORD", "  ");

        assertThatThrownBy(() -> processor.postProcessEnvironment(env, null))
                .isInstanceOf(MissingConfigurationException.class);
    }
}
