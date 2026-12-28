package com.reviewalert.business;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import com.reviewalert.auth.AuthController;
import com.reviewalert.auth.AuthService;
import com.reviewalert.auth.CurrentOwner;
import com.reviewalert.auth.InMemoryOwnerAccounts;
import com.reviewalert.auth.JwtService;
import com.reviewalert.auth.LoginAttemptLimiter;
import com.reviewalert.auth.MeController;
import com.reviewalert.auth.MutableClock;
import com.reviewalert.config.ApiErrors;
import com.reviewalert.config.ApiExceptionHandler;
import com.reviewalert.config.JwtConfig;
import com.reviewalert.config.SecurityConfig;
import com.reviewalert.review.ReviewController;
import com.reviewalert.review.ReviewService;

/** The API tests on in-memory stores: the real filters, controllers and logic, no database, no Docker. */
@WebMvcTest(controllers = {BusinessController.class, ReviewController.class, AuthController.class, MeController.class})
@Import({SecurityConfig.class, JwtConfig.class, JwtService.class, ApiErrors.class, ApiExceptionHandler.class,
    AuthService.class, LoginAttemptLimiter.class, CurrentOwner.class, BusinessService.class,
    ReviewService.class, BusinessApiLocalTest.LocalBeans.class})
class BusinessApiLocalTest extends OwnerIsolationApiTests {

    @TestConfiguration
    static class LocalBeans {
        @Bean
        @Primary
        MutableClock testClock() {
            return MutableClock.startingAt("2026-12-28T10:00:00Z");
        }

        @Bean
        InMemoryOwnerAccounts ownerAccounts() {
            return new InMemoryOwnerAccounts();
        }

        @Bean
        InMemoryOwnerBusinesses ownerBusinesses() {
            return new InMemoryOwnerBusinesses();
        }

        @Bean
        InMemoryBusinessReviews businessReviews(InMemoryOwnerBusinesses businesses) {
            return new InMemoryBusinessReviews(businesses);
        }
    }

    @Autowired
    InMemoryOwnerBusinesses businesses;

    @Autowired
    InMemoryBusinessReviews reviews;

    @Autowired
    InMemoryOwnerAccounts accounts;

    @Override
    void removeOwner(String email) {
        accounts.remove(email);
    }

    @Override
    void assignOwner(int businessId, int ownerId) {
        businesses.setOwner(businessId, ownerId);
    }

    @Override
    void seedReview(int businessId, SeededReview review) {
        reviews.seed(businessId, review);
    }

    @Override
    int seedBusiness(Integer ownerId, String name, String placeId, String chatId, String status) {
        return businesses.seed(ownerId, name, placeId, chatId, status);
    }

    @Override
    String storedStatus(int id) {
        return businesses.status(id);
    }

    @Override
    void setStoredStatus(int id, String status) {
        businesses.setStatus(id, status);
    }
}
