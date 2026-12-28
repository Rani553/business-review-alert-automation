package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowable;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** What polling adds to the required settings (M10). The job keys are covered by RequiredSettingsPostProcessorTest. */
class RequiredSettingsPollingTest {

    private static final String SECRET = "super-secret-value-123";

    private final RequiredSettingsPostProcessor processor = new RequiredSettingsPostProcessor();

    /** The database settings, with the hourly job off, the way a local run has them. */
    private static MockEnvironment local() {
        return new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost/db")
                .withProperty("DB_USER", "user")
                .withProperty("DB_PASSWORD", SECRET)
                .withProperty("app.scheduler.enabled", "false");
    }

    private MissingConfigurationException failure(MockEnvironment env) {
        Throwable thrown = catchThrowable(() -> processor.postProcessEnvironment(env, null));
        assertThat(thrown).isInstanceOf(MissingConfigurationException.class);
        return (MissingConfigurationException) thrown;
    }

    @Test
    void withPollingOffNothingTelegramIsRequired() {
        assertThatCode(() -> processor.postProcessEnvironment(local(), null)).doesNotThrowAnyException();
    }

    @Test
    void withPollingOnTheBotAndTheFirstCheckKeysAreRequired() {
        MockEnvironment env = local().withProperty("app.telegram.polling.enabled", "true");

        assertThat(failure(env).getNames()).containsExactlyInAnyOrder("TELEGRAM_BOT_TOKEN",
                "TELEGRAM_BOT_USERNAME", "SERPAPI_KEY", "GROQ_API_KEY");
    }

    @Test
    void withTheFirstCheckOffOnlyTheBotSettingsAreRequired() {
        MockEnvironment env = local().withProperty("app.telegram.polling.enabled", "true")
                .withProperty("app.telegram.first-check.enabled", "false");

        assertThat(failure(env).getNames()).containsExactlyInAnyOrder("TELEGRAM_BOT_TOKEN", "TELEGRAM_BOT_USERNAME");
    }

    @Test
    void whenEverythingIsThereItPasses() {
        MockEnvironment env = local().withProperty("app.telegram.polling.enabled", "true")
                .withProperty("TELEGRAM_BOT_TOKEN", SECRET).withProperty("TELEGRAM_BOT_USERNAME", "MyDevBot")
                .withProperty("SERPAPI_KEY", SECRET).withProperty("GROQ_API_KEY", SECRET);

        assertThatCode(() -> processor.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void aBlankSwitchMeansPollingIsOffAndTheFirstCheckIsOn() {
        MockEnvironment off = local().withProperty("app.telegram.polling.enabled", "");
        assertThatCode(() -> processor.postProcessEnvironment(off, null)).doesNotThrowAnyException();

        MockEnvironment on = local().withProperty("app.telegram.polling.enabled", "true")
                .withProperty("app.telegram.first-check.enabled", "")
                .withProperty("TELEGRAM_BOT_TOKEN", SECRET).withProperty("TELEGRAM_BOT_USERNAME", "MyDevBot");
        assertThat(failure(on).getNames()).containsExactlyInAnyOrder("SERPAPI_KEY", "GROQ_API_KEY");
    }

    @Test
    void aNameIsNeverListedTwiceWhenTheHourlyJobIsOnToo() {
        MockEnvironment env = local().withProperty("app.scheduler.enabled", "true")
                .withProperty("app.telegram.polling.enabled", "true");

        assertThat(failure(env).getNames()).containsExactlyInAnyOrder("SERPAPI_KEY", "GROQ_API_KEY",
                "TELEGRAM_BOT_TOKEN", "TELEGRAM_BOT_USERNAME");
    }

    @Test
    void runOnceNeverPollsSoTheBotNameIsNotRequiredThere() {
        MockEnvironment env = local().withProperty("app.run-once", "true")
                .withProperty("app.telegram.polling.enabled", "true")
                .withProperty("SERPAPI_KEY", SECRET).withProperty("GROQ_API_KEY", SECRET)
                .withProperty("TELEGRAM_BOT_TOKEN", SECRET);

        assertThatCode(() -> processor.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void theMessageNamesTheSettingsAndNeverAValue() {
        MockEnvironment env = local().withProperty("app.telegram.polling.enabled", "true")
                .withProperty("SERPAPI_KEY", SECRET);

        assertThat(failure(env).getMessage()).contains("TELEGRAM_BOT_USERNAME").doesNotContain(SECRET);
    }

    // --- with a web server, as every normal run has ---

    private static org.springframework.boot.SpringApplication webApplication() {
        org.springframework.boot.SpringApplication application = new org.springframework.boot.SpringApplication();
        application.setWebApplicationType(org.springframework.boot.WebApplicationType.SERVLET);
        return application;
    }

    @Test
    void withAWebServerAndPollingTheJwtSecretIsAskedForTooAndNothingBreaks() {
        MockEnvironment env = local().withProperty("app.telegram.polling.enabled", "true");

        Throwable thrown = catchThrowable(() -> processor.postProcessEnvironment(env, webApplication()));

        assertThat(thrown).isInstanceOf(MissingConfigurationException.class);
        assertThat(((MissingConfigurationException) thrown).getNames()).containsExactlyInAnyOrder("JWT_SECRET",
                "TELEGRAM_BOT_TOKEN", "TELEGRAM_BOT_USERNAME", "SERPAPI_KEY", "GROQ_API_KEY");
    }

    @Test
    void withAWebServerAndEverythingSetItPasses() {
        MockEnvironment env = local().withProperty("app.telegram.polling.enabled", "true")
                .withProperty("TELEGRAM_BOT_TOKEN", SECRET).withProperty("TELEGRAM_BOT_USERNAME", "MyDevBot")
                .withProperty("SERPAPI_KEY", SECRET).withProperty("GROQ_API_KEY", SECRET)
                .withProperty("JWT_SECRET", "x".repeat(40));

        assertThatCode(() -> processor.postProcessEnvironment(env, webApplication())).doesNotThrowAnyException();
    }
}
