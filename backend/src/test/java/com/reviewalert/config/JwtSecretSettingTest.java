package com.reviewalert.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.mock.env.MockEnvironment;

/** JWT_SECRET is needed exactly when the web server starts: not in run-once mode, not in tests without a web server. */
class JwtSecretSettingTest {

    private static final String SECRET_32 = "0123456789abcdef0123456789abcdef";

    private final RequiredSettingsPostProcessor processor = new RequiredSettingsPostProcessor();

    private static SpringApplication application(WebApplicationType type) {
        SpringApplication application = new SpringApplication(JwtSecretSettingTest.class);
        application.setWebApplicationType(type);
        return application;
    }

    /** Everything else is present and the hourly job is off, so only JWT_SECRET is in question. */
    private static MockEnvironment environment() {
        return new MockEnvironment()
                .withProperty("DB_URL", "jdbc:postgresql://localhost/db")
                .withProperty("DB_USER", "user")
                .withProperty("DB_PASSWORD", "password-value")
                .withProperty("app.scheduler.enabled", "false");
    }

    private Throwable failure(MockEnvironment env, WebApplicationType type) {
        return catchThrowable(() -> processor.postProcessEnvironment(env, application(type)));
    }

    // --- required when the web server starts ---

    @Test
    void aMissingSecretStopsAnAppWithAWebServerAndNamesTheVariable() {
        Throwable thrown = failure(environment(), WebApplicationType.SERVLET);

        assertThat(thrown).isInstanceOfSatisfying(MissingConfigurationException.class,
                e -> assertThat(e.getNames()).containsExactly("JWT_SECRET"));
    }

    @Test
    void aBlankSecretCountsAsMissing() {
        Throwable thrown = failure(environment().withProperty("JWT_SECRET", "   "), WebApplicationType.SERVLET);

        assertThat(thrown).isInstanceOf(MissingConfigurationException.class);
    }

    @Test
    void aSecretOf32BytesIsAccepted() {
        MockEnvironment env = environment().withProperty("JWT_SECRET", SECRET_32);

        assertThatCode(() -> processor.postProcessEnvironment(env, application(WebApplicationType.SERVLET)))
                .doesNotThrowAnyException();
    }

    @Test
    void aSecretOf31BytesIsRefusedWithoutShowingIt() {
        String secret = SECRET_32.substring(1);

        Throwable thrown = failure(environment().withProperty("JWT_SECRET", secret), WebApplicationType.SERVLET);

        assertThat(thrown).isInstanceOf(InvalidConfigurationException.class);
        assertThat(thrown.getMessage()).isEqualTo("JWT_SECRET must be at least 32 bytes long");
        assertThat(thrown.getMessage()).doesNotContain(secret);
        assertThat(((InvalidConfigurationException) thrown).getName()).isEqualTo("JWT_SECRET");
    }

    @Test
    void theLengthIsCountedInBytesNotCharacters() {
        String sixteenTwoByteCharacters = "é".repeat(16);
        String fifteenTwoByteCharacters = "é".repeat(15);

        MockEnvironment enough = environment().withProperty("JWT_SECRET", sixteenTwoByteCharacters);
        assertThatCode(() -> processor.postProcessEnvironment(enough, application(WebApplicationType.SERVLET)))
                .doesNotThrowAnyException();
        assertThat(failure(environment().withProperty("JWT_SECRET", fifteenTwoByteCharacters),
                WebApplicationType.SERVLET)).isInstanceOf(InvalidConfigurationException.class);
    }

    @Test
    void aMissingNameIsReportedTogetherWithOtherMissingNames() {
        MockEnvironment env = new MockEnvironment().withProperty("DB_URL", "x").withProperty("DB_USER", "x")
                .withProperty("app.scheduler.enabled", "false");

        Throwable thrown = failure(env, WebApplicationType.SERVLET);

        assertThat(thrown).isInstanceOfSatisfying(MissingConfigurationException.class,
                e -> assertThat(e.getNames()).containsExactly("DB_PASSWORD", "JWT_SECRET"));
    }

    // --- not required without a web server ---

    @Test
    void runOnceStartsWithoutAWebServerAndWithoutTheSecret() {
        MockEnvironment env = environment()
                .withProperty("app.run-once", "true")
                .withProperty("SERPAPI_KEY", "k")
                .withProperty("GROQ_API_KEY", "k")
                .withProperty("TELEGRAM_BOT_TOKEN", "k");

        assertThatCode(() -> processor.postProcessEnvironment(env, application(WebApplicationType.NONE)))
                .doesNotThrowAnyException();
    }

    @Test
    void aShortSecretIsNotCheckedWithoutAWebServer() {
        MockEnvironment env = environment().withProperty("JWT_SECRET", "short");

        assertThatCode(() -> processor.postProcessEnvironment(env, application(WebApplicationType.NONE)))
                .doesNotThrowAnyException();
    }

    @Test
    void withoutKnowingTheApplicationTheSecretIsNotRequired() {
        MockEnvironment env = environment();

        assertThatCode(() -> processor.postProcessEnvironment(env, null)).doesNotThrowAnyException();
    }

    // --- the messages ---

    @Test
    void theHintForAMissingSecretSaysHowToMakeOne() {
        var analysis = new MissingConfigurationFailureAnalyzer()
                .analyze(new MissingConfigurationException(List.of("JWT_SECRET")));

        assertThat(analysis.getDescription()).contains("JWT_SECRET");
        assertThat(analysis.getAction()).contains("RandomNumberGenerator").contains("32 bytes");
    }

    @Test
    void theAnalysisOfAShortSecretNamesTheVariableAndTheRuleAndNoValue() {
        var analysis = new InvalidConfigurationFailureAnalyzer()
                .analyze(new InvalidConfigurationException("JWT_SECRET", "must be at least 32 bytes long"));

        assertThat(analysis.getDescription()).contains("JWT_SECRET").contains("at least 32 bytes");
        assertThat(analysis.getAction()).contains("RandomNumberGenerator").contains(".env");
    }
}
