package com.reviewalert.telegram;

/** The business a chat was just linked to. {@code status} is "active" or "paused". */
public record LinkedBusiness(int businessId, String businessName, String status) {

    public boolean isActive() {
        return "active".equals(status);
    }
}
