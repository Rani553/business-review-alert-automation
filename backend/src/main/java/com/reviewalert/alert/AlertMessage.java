package com.reviewalert.alert;

/** What one Telegram alert says. {@code suggestedReply} is null when no suggestion could be generated. */
public record AlertMessage(
        String businessName,
        String reviewerName,
        int starRating,
        String reviewText,
        String suggestedReply) {

    /** Leaves out names, review text and reply, so a log line or a test failure never shows them. */
    @Override
    public String toString() {
        return "AlertMessage[starRating=" + starRating + "]";
    }
}
