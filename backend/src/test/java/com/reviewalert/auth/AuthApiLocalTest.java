package com.reviewalert.auth;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import com.reviewalert.config.ApiErrors;
import com.reviewalert.config.ApiExceptionHandler;
import com.reviewalert.config.JwtConfig;
import com.reviewalert.config.SecurityConfig;

/** The API tests on the in-memory owner store: the real filters, controllers and logic, no database, no Docker. */
@WebMvcTest(controllers = {AuthController.class, MeController.class})
@Import({SecurityConfig.class, JwtConfig.class, JwtService.class, ApiErrors.class, ApiExceptionHandler.class,
    AuthService.class, LoginAttemptLimiter.class, AuthApiTests.CommonBeans.class, AuthApiLocalTest.LocalBeans.class})
class AuthApiLocalTest extends AuthApiTests {

    @TestConfiguration
    static class LocalBeans {
        @Bean
        InMemoryOwnerAccounts ownerAccounts() {
            return new InMemoryOwnerAccounts();
        }
    }

    @Autowired
    InMemoryOwnerAccounts accounts;

    @Override
    void removeOwner(String email) {
        accounts.remove(email);
    }
}
