package com.reviewalert.telegram;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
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
import com.reviewalert.business.BusinessController;
import com.reviewalert.business.BusinessService;
import com.reviewalert.business.InMemoryBusinessReviews;
import com.reviewalert.business.InMemoryOwnerBusinesses;
import com.reviewalert.config.ApiErrors;
import com.reviewalert.config.ApiExceptionHandler;
import com.reviewalert.config.JwtConfig;
import com.reviewalert.config.SecurityConfig;
import com.reviewalert.config.TelegramBotProperties;
import com.reviewalert.review.ReviewController;
import com.reviewalert.review.ReviewService;

/** The Telegram link API tests on in-memory stores: the real filters, controllers and logic, no Docker. */
@WebMvcTest(controllers = {TelegramLinkController.class, BusinessController.class, ReviewController.class,
    AuthController.class, MeController.class})
@Import({SecurityConfig.class, JwtConfig.class, JwtService.class, ApiErrors.class, ApiExceptionHandler.class,
    AuthService.class, LoginAttemptLimiter.class, CurrentOwner.class, BusinessService.class, ReviewService.class,
    TelegramLinkService.class, TelegramLinkApiLocalTest.LocalBeans.class})
class TelegramLinkApiLocalTest extends TelegramLinkApiTests {

    @TestConfiguration
    @EnableConfigurationProperties(TelegramBotProperties.class)
    static class LocalBeans {
        @Bean
        @Primary
        MutableClock testClock() {
            return MutableClock.startingAt("2026-12-29T10:00:00Z");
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

        @Bean
        InMemoryTelegramLinks telegramLinks(InMemoryOwnerBusinesses businesses) {
            return new InMemoryTelegramLinks(businesses);
        }
    }

    @Autowired
    InMemoryOwnerBusinesses businesses;

    @Autowired
    InMemoryTelegramLinks links;

    @Override
    int seedBusiness(Integer ownerId, String name, String placeId, String chatId, String status) {
        return businesses.seed(ownerId, name, placeId, chatId, status);
    }

    @Override
    String chatOf(int businessId) {
        return businesses.chatOf(businessId);
    }

    @Override
    List<String> openHashes(int businessId) {
        return links.openHashes(businessId);
    }
}
