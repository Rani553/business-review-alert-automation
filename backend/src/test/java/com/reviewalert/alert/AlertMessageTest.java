package com.reviewalert.alert;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AlertMessageTest {

    @Test
    void keepsTheGivenValues() {
        AlertMessage message = new AlertMessage("Cafe", "Asha", 2, "Cold food", "Sorry.");

        assertThat(message.businessName()).isEqualTo("Cafe");
        assertThat(message.reviewerName()).isEqualTo("Asha");
        assertThat(message.starRating()).isEqualTo(2);
        assertThat(message.reviewText()).isEqualTo("Cold food");
        assertThat(message.suggestedReply()).isEqualTo("Sorry.");
    }

    @Test
    void theReplyMayBeNull() {
        assertThat(new AlertMessage("Cafe", "Asha", 1, "Bad", null).suggestedReply()).isNull();
    }

    @Test
    void toStringLeavesOutNamesTextAndReply() {
        String text = new AlertMessage("Secret Cafe", "Secret Reviewer", 2, "SECRET-TEXT", "SECRET-REPLY").toString();

        assertThat(text).doesNotContain("Secret Cafe").doesNotContain("Secret Reviewer")
                .doesNotContain("SECRET-TEXT").doesNotContain("SECRET-REPLY")
                .contains("starRating=2");
    }
}
