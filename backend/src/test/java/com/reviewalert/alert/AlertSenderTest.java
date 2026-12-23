package com.reviewalert.alert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class AlertSenderTest {

    @Test
    void aTestFakeCanStandInForTheRealSender() {
        List<String> sent = new ArrayList<>();
        AlertSender fake = (chatId, message) -> sent.add(chatId + ":" + message.businessName());

        fake.send("123", new AlertMessage("Cafe", "Asha", 1, "Bad", null));

        assertThat(sent).containsExactly("123:Cafe");
    }

    @Test
    void aFakeCanSignalAFailureWithTheDeliveryException() {
        AlertSender failing = (chatId, message) -> {
            throw new AlertDeliveryException("Telegram returned HTTP 403");
        };

        assertThatThrownBy(() -> failing.send("123", new AlertMessage("Cafe", "Asha", 1, "Bad", null)))
                .isInstanceOf(AlertDeliveryException.class)
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Telegram returned HTTP 403")
                .hasNoCause();
    }
}
