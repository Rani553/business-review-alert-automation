package com.reviewalert.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import com.reviewalert.config.ApiErrors;
import com.reviewalert.config.ApiExceptionHandler;
import com.reviewalert.config.ClockConfig;
import com.reviewalert.config.JwtConfig;
import com.reviewalert.config.SecurityConfig;

/**
 * Run-once mode starts without a web server and without JWT_SECRET. So none of the web beans may
 * exist without a web application, and with one the secret is checked again as a second safety.
 */
class WebBeansConditionTest {

    private static final Class<?>[] WEB_CLASSES = {
        JwtConfig.class, SecurityConfig.class, ApiErrors.class, ApiExceptionHandler.class, JwtService.class,
        AuthService.class, AuthController.class, MeController.class, AuthExceptionHandler.class};

    @Test
    void withoutAWebApplicationNoWebBeanIsCreatedAndNoSecretIsNeeded() {
        new ApplicationContextRunner().withUserConfiguration(WEB_CLASSES).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(JwtService.class);
            assertThat(context).doesNotHaveBean(JwtEncoder.class);
            assertThat(context).doesNotHaveBean(JwtDecoder.class);
            assertThat(context).doesNotHaveBean(AuthService.class);
            assertThat(context).doesNotHaveBean(AuthController.class);
            assertThat(context).doesNotHaveBean(MeController.class);
            assertThat(context).doesNotHaveBean(SecurityConfig.class);
            assertThat(context).doesNotHaveBean(ApiExceptionHandler.class);
        });
    }

    @Test
    void withAWebApplicationButNoSecretTheContextRefusesToStartWithoutShowingAnything() {
        new WebApplicationContextRunner().withUserConfiguration(ClockConfig.class, JwtConfig.class)
                .withPropertyValues("app.jwt.secret=short-value-SECRET")
                .run(context -> {
                    assertThat(context).hasFailed();
                    Throwable root = rootCause(context.getStartupFailure());
                    assertThat(root).isInstanceOf(IllegalArgumentException.class)
                            .hasMessage("JWT_SECRET must be at least 32 bytes long");
                    assertThat(root.getMessage()).doesNotContain("short-value-SECRET");
                });
    }

    @Test
    void withAWebApplicationAndALongSecretTheJwtBeansExist() {
        new WebApplicationContextRunner().withUserConfiguration(ClockConfig.class, JwtConfig.class)
                .withPropertyValues("app.jwt.secret=0123456789abcdef0123456789abcdef")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(JwtEncoder.class).hasSingleBean(JwtDecoder.class);
                });
    }

    private static Throwable rootCause(Throwable failure) {
        Throwable cause = failure;
        while (cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }
}
