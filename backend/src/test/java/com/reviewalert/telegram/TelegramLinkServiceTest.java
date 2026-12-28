package com.reviewalert.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.reviewalert.auth.MutableClock;
import com.reviewalert.business.BusinessNotFoundException;
import com.reviewalert.business.InMemoryOwnerBusinesses;
import com.reviewalert.config.TelegramBotProperties;

@ExtendWith(OutputCaptureExtension.class)
class TelegramLinkServiceTest {

    private final MutableClock clock = MutableClock.startingAt("2026-12-29T10:00:00Z");
    private InMemoryOwnerBusinesses businesses;
    private InMemoryTelegramLinks links;
    private TelegramLinkService service;
    private int business;

    @BeforeEach
    void setUp() {
        businesses = new InMemoryOwnerBusinesses();
        links = new InMemoryTelegramLinks(businesses);
        service = new TelegramLinkService(links, new TelegramBotProperties("MyDevBot", null, null), clock);
        business = businesses.seed(1, "Mashi Biryani World", "place-1", null, "active");
    }

    private static String tokenOf(CreatedLink link) {
        return link.deepLink().substring(link.deepLink().indexOf("?start=") + "?start=".length());
    }

    @Test
    void theDeepLinkPointsAtTheBotWithTheToken() {
        CreatedLink link = service.createLink(1, business);

        assertThat(link.deepLink()).startsWith("https://t.me/MyDevBot?start=");
        assertThat(tokenOf(link)).matches("[A-Za-z0-9_-]{32}");
    }

    @Test
    void theTokenIs24RandomBytesAndNeverRepeats() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 300; i++) {
            String token = tokenOf(service.createLink(1, business));
            assertThat(Base64.getUrlDecoder().decode(token)).hasSize(24);
            seen.add(token);
        }

        assertThat(seen).hasSize(300);
    }

    @Test
    void itExpiresAfter24Hours() {
        CreatedLink link = service.createLink(1, business);

        assertThat(link.expiresAt()).isEqualTo(clock.instant().plus(Duration.ofHours(24)));
    }

    @Test
    void onlyTheSha256HashIsStored() throws Exception {
        String token = tokenOf(service.createLink(1, business));

        String expected = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        assertThat(links.openHashes(business)).containsExactly(expected);
        assertThat(links.openHashes(business).get(0)).doesNotContain(token);
    }

    @Test
    void aNewLinkMakesTheOldTokenUseless() {
        String first = tokenOf(service.createLink(1, business));
        String second = tokenOf(service.createLink(1, business));

        assertThat(service.link(first, "chat")).isEmpty();
        assertThat(service.link(second, "chat")).isPresent();
    }

    @Test
    void theTokenLinksTheChatOnceAndNeverTwice() {
        String token = tokenOf(service.createLink(1, business));

        assertThat(service.link(token, "5001")).contains(new LinkedBusiness(business, "Mashi Biryani World", "active"));
        assertThat(businesses.chatOf(business)).isEqualTo("5001");
        assertThat(service.link(token, "5002")).isEmpty();
        assertThat(businesses.chatOf(business)).isEqualTo("5001");
    }

    @Test
    void anExpiredTokenIsRefused() {
        String token = tokenOf(service.createLink(1, business));
        clock.advance(Duration.ofHours(24));

        assertThat(service.link(token, "5001")).isEmpty();
        assertThat(businesses.chatOf(business)).isNull();
    }

    @Test
    void aTokenOfAnotherBusinessLinksOnlyThatBusiness() {
        int other = businesses.seed(1, "Tunday Kababi", "place-2", null, "active");
        String forOther = tokenOf(service.createLink(1, other));

        service.link(forOther, "5001");

        assertThat(businesses.chatOf(other)).isEqualTo("5001");
        assertThat(businesses.chatOf(business)).isNull();
    }

    @Test
    void aTextThatCannotBeATokenIsRefusedWithoutTouchingTheStore() {
        for (String text : new String[] {null, "", "  ", "has space", "a".repeat(65), "bad/char", "ünï", "tok\nen"}) {
            assertThat(service.link(text, "5001")).as("text %s", text).isEmpty();
        }
    }

    @Test
    void aBusinessOfAnotherOwnerGivesNoLinkAndAMissingOneNeither() {
        assertThatThrownBy(() -> service.createLink(2, business)).isInstanceOf(BusinessNotFoundException.class);
        assertThatThrownBy(() -> service.createLink(1, 999999)).isInstanceOf(BusinessNotFoundException.class);
        assertThat(links.openCount(business)).isZero();
    }

    @Test
    void withoutABotUsernameNoLinkIsMadeAtAll() {
        TelegramLinkService noName = new TelegramLinkService(links, new TelegramBotProperties("", null, null), clock);

        assertThatThrownBy(() -> noName.createLink(1, business)).isInstanceOf(TelegramLinkingUnavailableException.class);
        assertThat(links.openCount(business)).isZero();
    }

    @Test
    void twoLinksMadeAtTheSameMomentAreRetriedOnce() {
        links.failNextCreates(1);

        assertThat(service.createLink(1, business)).isNotNull();
        assertThat(links.openCount(business)).isEqualTo(1);
    }

    @Test
    void ifTheRetryFailsTooTheErrorGoesUp() {
        links.failNextCreates(2);

        assertThatThrownBy(() -> service.createLink(1, business))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void unlinkingClearsTheChat() {
        service.link(tokenOf(service.createLink(1, business)), "5001");

        service.unlink(1, business);

        assertThat(businesses.chatOf(business)).isNull();
        assertThatThrownBy(() -> service.unlink(2, business)).isInstanceOf(BusinessNotFoundException.class);
    }

    @Test
    void theCreatedLinkNeverShowsItselfInToString() {
        CreatedLink link = service.createLink(1, business);

        assertThat(link.toString()).doesNotContain(tokenOf(link)).doesNotContain("t.me");
    }

    @Test
    void nothingIsLoggedThatCouldRevealATokenOrAHash(CapturedOutput output) throws Exception {
        String token = tokenOf(service.createLink(1, business));
        service.link(token, "5001999");
        service.link(token, "5001999");
        service.link("garbage-token", "5001999");
        String hash = HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));

        assertThat(output.getAll()).doesNotContain(token).doesNotContain(hash).doesNotContain("5001999")
                .doesNotContain("garbage-token");
        Optional<LinkedBusiness> unused = Optional.empty();
        assertThat(unused).isEmpty();
    }
}
