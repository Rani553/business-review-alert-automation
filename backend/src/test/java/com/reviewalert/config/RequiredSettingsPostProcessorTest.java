package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowable;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class RequiredSettingsPostProcessorTest {

    private static final String SECRET = "super-secret-value-123";

    private final RequiredSettingsPostProcessor processor = new RequiredSettingsPostProcessor();

    private static MockEnvironment databaseSettings() {
        return new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost/db")
                .withProperty("DB_USER", "user")
                .withProperty("DB_PASSWORD", SECRET);
    }

    private static MockEnvironment withJobKeys(MockEnvironment env) {
        return env.withProperty("SERPAPI_KEY", SECRET)
                .withProperty("GROQ_API_KEY", SECRET)
                .withProperty("TELEGRAM_BOT_TOKEN", SECRET);
    }

    private MissingConfigurationException failure(MockEnvironment env) {
        Throwable thrown = catchThrowable(() -> processor.postProcessEnvironment(env, null));
        assertThat(thrown).isInstanceOf(MissingConfigurationException.class);
        return (MissingConfigurationException) thrown;
    }

    // --- the database settings, always required ---

    @Test
    void passesWhenAllSettingsArePresent() {
        MockEnvironment env = withJobKeys(databaseSettings());

        assertThatCode(() -> processor.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void failsNamingTheMissingPassword() {
        MockEnvironment env = withJobKeys(new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost/db")
                .withProperty("DB_USER", "user"));

        assertThat(failure(env).getNames()).containsExactly("DB_PASSWORD");
    }

    @Test
    void blankValueCountsAsMissing() {
        MockEnvironment env = withJobKeys(new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost/db")
                .withProperty("DB_USER", "user")
                .withProperty("DB_PASSWORD", "  "));

        assertThat(failure(env).getNames()).containsExactly("DB_PASSWORD");
    }

    @Test
    void theDatabaseSettingsAreRequiredEvenWhenTheJobIsOff() {
        MockEnvironment env = new MockEnvironment().withProperty("app.scheduler.enabled", "false");

        assertThat(failure(env).getNames()).containsExactly("DB_URL", "DB_USER", "DB_PASSWORD");
    }

    // --- the keys of the job ---

    @Test
    void theJobKeysAreRequiredWhenTheSwitchIsNotSet() {
        assertThat(failure(databaseSettings()).getNames())
                .containsExactly("SERPAPI_KEY", "GROQ_API_KEY", "TELEGRAM_BOT_TOKEN");
    }

    @Test
    void theJobKeysAreRequiredWhenTheJobIsEnabled() {
        MockEnvironment env = databaseSettings().withProperty("app.scheduler.enabled", "true");

        assertThat(failure(env).getNames()).containsExactly("SERPAPI_KEY", "GROQ_API_KEY", "TELEGRAM_BOT_TOKEN");
    }

    @Test
    void aBlankSwitchMeansTheDefaultWhichIsOn() {
        MockEnvironment env = databaseSettings().withProperty("app.scheduler.enabled", "");

        assertThat(failure(env).getNames()).containsExactly("SERPAPI_KEY", "GROQ_API_KEY", "TELEGRAM_BOT_TOKEN");
    }

    @Test
    void theJobKeysAreNotRequiredWhenTheJobIsOff() {
        MockEnvironment env = databaseSettings().withProperty("app.scheduler.enabled", "false");

        assertThatCode(() -> processor.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void runOnceNeedsTheJobKeysEvenWhenTheJobIsOff() {
        MockEnvironment env = databaseSettings()
                .withProperty("app.scheduler.enabled", "false")
                .withProperty("app.run-once", "true");

        assertThat(failure(env).getNames()).containsExactly("SERPAPI_KEY", "GROQ_API_KEY", "TELEGRAM_BOT_TOKEN");
    }

    @Test
    void runOnceWithAllKeysPasses() {
        MockEnvironment env = withJobKeys(databaseSettings())
                .withProperty("app.scheduler.enabled", "false")
                .withProperty("app.run-once", "true");

        assertThatCode(() -> processor.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    @Test
    void runOnceSetToFalseDoesNotRequireTheKeysWhenTheJobIsOff() {
        MockEnvironment env = databaseSettings()
                .withProperty("app.scheduler.enabled", "false")
                .withProperty("app.run-once", "false");

        assertThatCode(() -> processor.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    // --- the message ---

    @Test
    void everyMissingNameIsListedInOneMessage() {
        MockEnvironment env = new MockEnvironment().withProperty("DB_USER", "user")
                .withProperty("SERPAPI_KEY", SECRET);

        MissingConfigurationException e = failure(env);

        assertThat(e.getNames()).containsExactly("DB_URL", "DB_PASSWORD", "GROQ_API_KEY", "TELEGRAM_BOT_TOKEN");
        assertThat(e).hasMessage("Missing required settings: DB_URL, DB_PASSWORD, GROQ_API_KEY, TELEGRAM_BOT_TOKEN");
    }

    @Test
    void theMessageNeverContainsAValue() {
        MockEnvironment env = withJobKeys(new MockEnvironment()
                .withProperty("DB_URL", SECRET)
                .withProperty("DB_USER", SECRET));

        MissingConfigurationException e = failure(env);

        assertThat(e.getMessage()).doesNotContain(SECRET);
        assertThat(e.getNames()).containsExactly("DB_PASSWORD");
    }

    @Test
    void theFailureAnalysisNamesTheVariablesAndNoValue() {
        MissingConfigurationException e = new MissingConfigurationException(
                java.util.List.of("SERPAPI_KEY", "TELEGRAM_BOT_TOKEN"));

        var analysis = new MissingConfigurationFailureAnalyzer().analyze(e);

        assertThat(analysis.getDescription()).contains("SERPAPI_KEY").contains("TELEGRAM_BOT_TOKEN");
        assertThat(analysis.getAction()).contains(".env").contains("APP_SCHEDULER_ENABLED=false");
    }

    @Test
    void theActionUsesThePluralForSeveralNamesAndTheSingularForOne() {
        var several = new MissingConfigurationFailureAnalyzer().analyze(
                new MissingConfigurationException(java.util.List.of("SERPAPI_KEY", "GROQ_API_KEY")));
        var one = new MissingConfigurationFailureAnalyzer().analyze(
                new MissingConfigurationException(java.util.List.of("DB_URL")));

        assertThat(several.getAction()).contains("set them as environment variables");
        assertThat(one.getAction()).contains("set it as an environment variable,");
    }

    @Test
    void theHintSaysThatRunOnceNeedsTheKeysToo() {
        var analysis = new MissingConfigurationFailureAnalyzer()
                .analyze(new MissingConfigurationException(java.util.List.of("GROQ_API_KEY")));

        assertThat(analysis.getAction()).contains("run-once mode need").contains("APP_SCHEDULER_ENABLED=false");
    }

    @Test
    void theAnalysisOnlyMentionsTheSwitchWhenAJobKeyIsMissing() {
        var analysis = new MissingConfigurationFailureAnalyzer()
                .analyze(new MissingConfigurationException(java.util.List.of("DB_URL")));

        assertThat(analysis.getDescription()).contains("DB_URL");
        assertThat(analysis.getAction()).doesNotContain("APP_SCHEDULER_ENABLED");
    }
}
