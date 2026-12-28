package com.reviewalert.business;

import java.time.Instant;

/**
 * A business as the owner API shows it. These six fields are the whole answer: there is no
 * Telegram chat id (only whether one is connected), no owner id and no email, and adding a column
 * to the table never adds a field here.
 */
public record BusinessResponse(int id, String businessName, String placeId, String status,
        boolean telegramConnected, Instant createdAt) {
}
