package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.reviewalert.ApiTestClient;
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
import com.reviewalert.business.InMemoryOwnerBusinesses;
import com.reviewalert.config.ApiErrors;
import com.reviewalert.config.ApiExceptionHandler;
import com.reviewalert.config.JwtConfig;
import com.reviewalert.config.SecurityConfig;
import com.reviewalert.config.TelegramBotProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/** Without TELEGRAM_BOT_USERNAME no link can be shown, so none is made, and the app still runs. */
@WebMvcTest(controllers = {TelegramLinkController.class, BusinessController.class, AuthController.class,
    MeController.class})
@Import({SecurityConfig.class, JwtConfig.class, JwtService.class, ApiErrors.class, ApiExceptionHandler.class,
    AuthService.class, LoginAttemptLimiter.class, CurrentOwner.class, BusinessService.class,
    TelegramLinkService.class, TelegramLinkApiNoUsernameTest.Beans.class})
@TestPropertySource(properties = {"app.jwt.secret=" + TelegramLinkApiTests.SECRET, "app.telegram.bot-username="})
class TelegramLinkApiNoUsernameTest {

    @TestConfiguration
    @EnableConfigurationProperties(TelegramBotProperties.class)
    static class Beans {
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
        InMemoryTelegramLinks telegramLinks(InMemoryOwnerBusinesses businesses) {
            return new InMemoryTelegramLinks(businesses);
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    InMemoryOwnerBusinesses businesses;

    @Autowired
    InMemoryTelegramLinks links;

    @Test
    void theAnswerIs503AndNoTokenIsStored() throws Exception {
        ApiTestClient api = new ApiTestClient(mvc);
        String owner = api.newOwnerToken();
        int ownerId = ApiTestClient.json(api.get("/api/me", owner)).get("id").asInt();
        int id = businesses.seed(ownerId, "No bot name", "place-x", null, "active");

        MvcResult result = api.post("/api/businesses/" + id + "/telegram-link", owner, null);

        assertThat(result.getResponse().getStatus()).isEqualTo(503);
        assertThat(ApiTestClient.body(result))
                .isEqualTo("{\"status\":503,\"message\":\"Telegram linking is not available\"}");
        assertThat(links.openCount(id)).isZero();
    }

    @Test
    void aForeignBusinessIsStill404BeforeTheMissingNameIsMentioned() throws Exception {
        ApiTestClient api = new ApiTestClient(mvc);
        String owner = api.newOwnerToken();

        MvcResult result = api.post("/api/businesses/999999/telegram-link", owner, null);

        assertThat(result.getResponse().getStatus()).isEqualTo(404);
    }
}
